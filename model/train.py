"""Train RIKSDO's image diffusion model from random initialization.

Expected data layout:
  data/images/example.jpg
  data/captions/example.txt

No pretrained weights or hosted generation APIs are used.
"""
import argparse
import random
import warnings
from pathlib import Path

from PIL import Image
import torch
import torch.nn.functional as F
from torch.utils.data import Dataset, DataLoader, random_split
from torchvision import transforms

from riksdo_model import RiksdoDiffusion, encode_prompt, cosine_schedule


class CaptionImages(Dataset):
    def __init__(self, root, size):
        self.root = Path(root)
        self.images = sorted(
            p for p in (self.root / "images").glob("*")
            if p.suffix.lower() in {".jpg", ".jpeg", ".png", ".webp"}
        )
        self.transform = transforms.Compose([
            transforms.Resize(size),
            transforms.CenterCrop(size),
            transforms.ToTensor(),
            transforms.Normalize([0.5] * 3, [0.5] * 3),
        ])
        if not self.images:
            raise RuntimeError(f"No images found in {self.root}/images")

        missing = [
            p for p in self.images
            if not (self.root / "captions" / (p.stem + ".txt")).is_file()
            or not (self.root / "captions" / (p.stem + ".txt")).read_text(encoding="utf-8").strip()
        ]
        if missing:
            examples = ", ".join(p.name for p in missing[:5])
            raise RuntimeError(
                f"{len(missing)} images have missing/empty captions (e.g. {examples}). "
                "Create matching data/captions/<image-stem>.txt files before training."
            )

    def __len__(self):
        return len(self.images)

    def __getitem__(self, index):
        path = self.images[index]
        caption_path = self.root / "captions" / (path.stem + ".txt")
        with Image.open(path) as image:
            pixels = self.transform(image.convert("RGB"))
        caption = caption_path.read_text(encoding="utf-8").strip()
        return pixels, encode_prompt(caption)


def diffusion_loss(model, batch, device, alpha_bar):
    images, tokens = batch
    images, tokens = images.to(device), tokens.to(device)
    batch_size = images.size(0)
    timestep = torch.randint(0, model.max_steps, (batch_size,), device=device)
    noise = torch.randn_like(images)
    alpha = alpha_bar[timestep].view(batch_size, 1, 1, 1)
    noisy = alpha.sqrt() * images + (1 - alpha).sqrt() * noise
    prediction = model(noisy, timestep, tokens)
    return F.mse_loss(prediction, noise)


def evaluate(model, loader, device, alpha_bar):
    model.eval()
    losses = []
    with torch.inference_mode():
        for batch in loader:
            losses.append(diffusion_loss(model, batch, device, alpha_bar).item())
    return sum(losses) / max(1, len(losses))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", default="data")
    parser.add_argument("--out", default="checkpoints/riksdo-image.pt")
    parser.add_argument("--epochs", type=int, default=10)
    parser.add_argument("--batch-size", type=int, default=8)
    parser.add_argument("--size", type=int, default=64)
    parser.add_argument("--lr", type=float, default=2e-4)
    parser.add_argument("--val-fraction", type=float, default=0.1)
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    if args.epochs < 1 or args.batch_size < 1 or args.size < 32 or args.size % 2:
        raise ValueError("epochs/batch-size must be positive; size must be even and >=32")
    if not 0 <= args.val_fraction < 0.5:
        raise ValueError("val-fraction must be in [0, 0.5)")

    random.seed(args.seed)
    torch.manual_seed(args.seed)
    device = "cuda" if torch.cuda.is_available() else "cpu"
    dataset = CaptionImages(args.data, args.size)

    if len(dataset) >= 5 and args.val_fraction > 0:
        val_count = max(1, round(len(dataset) * args.val_fraction))
        train_count = len(dataset) - val_count
        train_set, val_set = random_split(
            dataset, [train_count, val_count],
            generator=torch.Generator().manual_seed(args.seed),
        )
        val_loader = DataLoader(val_set, batch_size=args.batch_size, shuffle=False, num_workers=0)
    else:
        train_set = dataset
        val_loader = None
        warnings.warn(
            "Fewer than five images: validation split disabled. Add more diverse images "
            "before treating training loss as evidence of model quality."
        )

    train_loader = DataLoader(
        train_set, batch_size=args.batch_size, shuffle=True, num_workers=0
    )
    model = RiksdoDiffusion().to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr)
    beta = cosine_schedule(model.max_steps, device)
    alpha_bar = torch.cumprod(1 - beta, dim=0)

    print(
        f"Training from random initialization: {len(train_set)} train images, "
        f"{len(val_loader.dataset) if val_loader else 0} validation images, device={device}"
    )
    best_val = float("inf")

    for epoch in range(args.epochs):
        model.train()
        train_losses = []
        for batch in train_loader:
            loss = diffusion_loss(model, batch, device, alpha_bar)
            optimizer.zero_grad(set_to_none=True)
            loss.backward()
            torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            optimizer.step()
            train_losses.append(loss.item())

        train_loss = sum(train_losses) / max(1, len(train_losses))
        val_loss = evaluate(model, val_loader, device, alpha_bar) if val_loader else None
        print(
            f"epoch {epoch + 1}/{args.epochs} "
            f"train_loss={train_loss:.5f} "
            f"val_loss={val_loss:.5f}" if val_loss is not None
            else f"epoch {epoch + 1}/{args.epochs} train_loss={train_loss:.5f} val_loss=not-available"
        )

        output = Path(args.out)
        output.parent.mkdir(parents=True, exist_ok=True)
        score = val_loss if val_loss is not None else train_loss
        checkpoint = {
            "model": model.state_dict(),
            "size": args.size,
            "epoch": epoch + 1,
            "train_loss": train_loss,
            "val_loss": val_loss,
            "seed": args.seed,
            "architecture": "RiksdoDiffusion",
        }
        if score <= best_val:
            best_val = score
            torch.save(checkpoint, output)
            print(f"Saved best checkpoint: {output}")

    print("Training finished. Evaluate generated samples on prompts not used in training.")


if __name__ == "__main__":
    main()
