"""Train RIKSDO's temporal video diffusion model from random initialization.

Dataset:
  data/videos/clip_001.mp4
  data/captions/clip_001.txt

Use videos and captions you own or have permission to train on. The first
frame conditions motion generation; the model learns to denoise the full clip.
"""
import argparse
from pathlib import Path
import imageio.v3 as iio
import numpy as np
from PIL import Image
import torch
import torch.nn.functional as F
from torch.utils.data import Dataset, DataLoader
from riksdo_model import encode_prompt, cosine_schedule
from video_model import RiksdoVideoDiffusion

class CaptionedClips(Dataset):
    def __init__(self, root, size=64, frames=8):
        self.root = Path(root)
        self.videos = sorted(p for p in (self.root / "videos").glob("*") if p.suffix.lower() in {".mp4", ".mov", ".webm"})
        self.size, self.frames = size, frames
        if not self.videos:
            raise RuntimeError(f"No videos found in {self.root}/videos")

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
        video = torch.stack(processed, dim=1)  # [C,T,H,W]
        caption_path = self.root / "captions" / (path.stem + ".txt")
        caption = caption_path.read_text(encoding="utf-8").strip() if caption_path.exists() else path.stem.replace("_", " ")
        return video, encode_prompt(caption)

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", default="data")
    parser.add_argument("--out", default="checkpoints/riksdo-video.pt")
    parser.add_argument("--epochs", type=int, default=10)
    parser.add_argument("--batch-size", type=int, default=1)
    parser.add_argument("--size", type=int, default=64)
    parser.add_argument("--frames", type=int, default=8)
    parser.add_argument("--lr", type=float, default=1e-4)
    args = parser.parse_args()
    if args.size < 32 or args.size % 2 or args.frames < 2:
        raise ValueError("size must be even and >=32; frames must be >=2")
    device = "cuda" if torch.cuda.is_available() else "cpu"
    dataset = CaptionedClips(args.data, args.size, args.frames)
    loader = DataLoader(dataset, batch_size=args.batch_size, shuffle=True, num_workers=0)
    model = RiksdoVideoDiffusion().to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr)
    betas = cosine_schedule(model.max_steps, device)
    alpha_bar = torch.cumprod(1 - betas, dim=0)
    print(f"Training RIKSDO temporal model from random initialization: {len(dataset)} clips on {device}")
    for epoch in range(args.epochs):
        model.train()
        total = 0.0
        for clips, tokens in loader:
            clips, tokens = clips.to(device), tokens.to(device)
            batch = clips.shape[0]
            timestep = torch.randint(0, model.max_steps, (batch,), device=device)
            noise = torch.randn_like(clips)
            a = alpha_bar[timestep].view(batch, 1, 1, 1, 1)
            noisy = a.sqrt() * clips + (1 - a).sqrt() * noise
            prediction = model(noisy, timestep, tokens, clips[:, :, :1])
            loss = F.mse_loss(prediction, noise)
            optimizer.zero_grad(set_to_none=True)
            loss.backward()
            torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            optimizer.step()
            total += loss.item()
        average = total / max(1, len(loader))
        Path(args.out).parent.mkdir(parents=True, exist_ok=True)
        torch.save({"model": model.state_dict(), "size": args.size, "frames": args.frames,
                    "epoch": epoch + 1, "loss": average}, args.out)
        print(f"epoch {epoch+1}/{args.epochs} loss={average:.5f}")
    print(f"Saved temporal checkpoint: {args.out}")

if __name__ == "__main__":
    main()
