"""Train RIKSDO's temporal video diffusion model from random initialization.

Dataset:
  data/videos/clip_001.mp4
  data/captions/clip_001.txt

Use videos and captions you own or have permission to train on. The first
frame conditions motion generation; the model learns to denoise the full clip.
"""
import argparse
import random
import warnings
from pathlib import Path

import imageio.v3 as iio
import numpy as np
from PIL import Image
import torch
import torch.nn.functional as F
from torch.utils.data import Dataset, DataLoader, random_split

from riksdo_model import encode_prompt, cosine_schedule
from video_model import RiksdoVideoDiffusion


class CaptionedClips(Dataset):
    def __init__(self, root, size=64, frames=8):
        self.root = Path(root)
        self.videos = sorted(
            p for p in (self.root / "videos").glob("*")
            if p.suffix.lower() in {".mp4", ".mov", ".webm"}
        )
        self.size, self.frames = size, frames
        if not self.videos:
            raise RuntimeError(f"No videos found in {self.root}/videos")

        missing = [
            p for p in self.videos
            if not (self.root / "captions" / (p.stem + ".txt")).is_file()
            or not (self.root / "captions" / (p.stem + ".txt")).read_text(encoding="utf-8").strip()
        ]
        if missing:
            examples = ", ".join(p.name for p in missing[:5])
            raise RuntimeError(
                f"{len(missing)} videos have missing/empty captions (e.g. {examples}). "
                "Create matching data/captions/<video-stem>.txt files before training."
            )

    def __len__(self):
        return len(self.videos)

    def __getitem__(self, index):
        path = self.videos[index]
        clip = iio.imread(path, index=None)
        if clip.ndim != 4 or len(clip) < 2:
            raise RuntimeError(f"Video must contain at least 2 frames: {path}")
        ids = np.linspace(0, len(clip) - 1, self.frames).round().astype(int)
        processed = []
        for frame_id in ids:
            frame = Image.fromarray(clip[frame_id]).convert("RGB")
            w, h = frame.size
            side = min(w, h)
            frame = frame.crop(((w-side)//2, (h-side)//2, (w+side)//2, (h+side)//2))
            frame = frame.resize((self.size, self.size), Image.Resampling.BICUBIC)
            arr = np.asarray(frame, dtype=np.float32) / 127.5 - 1.0
            processed.append(torch.from_numpy(arr).permute(2, 0, 1))
        video = torch.stack(processed, dim=1)
        caption = (self.root / "captions" / (path.stem + ".txt")).read_text(encoding="utf-8").strip()
        return video, encode_prompt(caption)


def diffusion_loss(model, clips, tokens, device, alpha_bar):
    clips, tokens = clips.to(device), tokens.to(device)
    batch = clips.shape[0]
    timestep = torch.randint(0, model.max_steps, (batch,), device=device)
    noise = torch.randn_like(clips)
    alpha = alpha_bar[timestep].view(batch, 1, 1, 1, 1)
    noisy = alpha.sqrt() * clips + (1 - alpha).sqrt() * noise
    # Frame zero is known conditioning, never a denoising target.
    noisy[:, :, :1] = clips[:, :, :1]
    prediction = model(noisy, timestep, tokens, clips[:, :, :1])
    return F.mse_loss(prediction[:, :, 1:], noise[:, :, 1:])


def evaluate(model, loader, device, alpha_bar):
    model.eval()
    losses = []
    with torch.inference_mode():
        for clips, tokens in loader:
            losses.append(diffusion_loss(model, clips, tokens, device, alpha_bar).item())
    return sum(losses) / max(1, len(losses))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", default="data")
    parser.add_argument("--out", default="checkpoints/riksdo-video.pt")
    parser.add_argument("--epochs", type=int, default=10)
    parser.add_argument("--batch-size", type=int, default=1)
    parser.add_argument("--size", type=int, default=64)
    parser.add_argument("--frames", type=int, default=8)
    parser.add_argument("--lr", type=float, default=1e-4)
    parser.add_argument("--val-fraction", type=float, default=0.1)
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    if args.epochs < 1 or args.batch_size < 1 or args.size < 32 or args.size % 2 or args.frames < 2:
        raise ValueError("epochs/batch-size must be positive; size even and >=32; frames >=2")
    if not 0 <= args.val_fraction < 0.5:
        raise ValueError("val-fraction must be in [0, 0.5)")

    random.seed(args.seed)
    torch.manual_seed(args.seed)
    device = "cuda" if torch.cuda.is_available() else "cpu"
    dataset = CaptionedClips(args.data, args.size, args.frames)

    if len(dataset) >= 5 and args.val_fraction > 0:
        val_count = max(1, round(len(dataset) * args.val_fraction))
        train_count = len(dataset) - val_count
        train_set, val_set = random_split(
            dataset, [train_count, val_count],
            generator=torch.Generator().manual_seed(args.seed),
        )
        val_loader = DataLoader(val_set, batch_size=args.batch_size, shuffle=False, num_workers=0)
    else:
        train_set, val_loader = dataset, None
        warnings.warn(
            "Fewer than five clips: validation split disabled. Add more diverse clips "
            "before treating training loss as evidence of temporal quality."
        )

    train_loader = DataLoader(
        train_set, batch_size=args.batch_size, shuffle=True, num_workers=0
    )
    model = RiksdoVideoDiffusion().to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr)
    beta = cosine_schedule(model.max_steps, device)
    alpha_bar = torch.cumprod(1 - beta, dim=0)
    print(
        f"Training temporal model from random initialization: {len(train_set)} train clips, "
        f"{len(val_loader.dataset) if val_loader else 0} validation clips, device={device}"
    )
    best_score = float("inf")

    for epoch in range(args.epochs):
        model.train()
        losses = []
        for clips, tokens in train_loader:
            loss = diffusion_loss(model, clips, tokens, device, alpha_bar)
            optimizer.zero_grad(set_to_none=True)
            loss.backward()
            torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            optimizer.step()
            losses.append(loss.item())

        train_loss = sum(losses) / max(1, len(losses))
        val_loss = evaluate(model, val_loader, device, alpha_bar) if val_loader else None
        print(
            f"epoch {epoch+1}/{args.epochs} train_loss={train_loss:.5f} "
            f"val_loss={val_loss:.5f}" if val_loss is not None
            else f"epoch {epoch+1}/{args.epochs} train_loss={train_loss:.5f} val_loss=not-available"
        )

        score = val_loss if val_loss is not None else train_loss
        if score <= best_score:
            best_score = score
            output = Path(args.out)
            output.parent.mkdir(parents=True, exist_ok=True)
            torch.save({
                "model": model.state_dict(),
                "size": args.size,
                "frames": args.frames,
                "epoch": epoch + 1,
                "train_loss": train_loss,
                "val_loss": val_loss,
                "seed": args.seed,
                "architecture": "RiksdoVideoDiffusion",
            }, output)
            print(f"Saved best temporal checkpoint: {output}")

    print("Training finished. Inspect generated clips for motion consistency and flicker.")


if __name__ == "__main__":
    main()
