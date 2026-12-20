"""Generate a reproducible image-conditioned clip from a trained RIKSDO video checkpoint.

This evaluator does not train or fabricate checkpoints. It writes an MP4 and a
JSON sidecar recording the checkpoint, prompt, seed, and sampling settings.
"""
import argparse
import json
from pathlib import Path

import imageio.v3 as iio
import numpy as np
from PIL import Image
import torch

from riksdo_model import encode_prompt, cosine_schedule
from video_model import RiksdoVideoDiffusion


@torch.inference_mode()
def sample(model, alpha_bar, prompt, source_image, size, frames, steps, seed, device):
    source = source_image.convert("RGB")
    width, height = source.size
    side = min(width, height)
    source = source.crop(
        ((width - side) // 2, (height - side) // 2,
         (width + side) // 2, (height + side) // 2)
    ).resize((size, size), Image.Resampling.BICUBIC)
    source_array = np.asarray(source, dtype=np.float32) / 127.5 - 1.0
    source_tensor = (
        torch.from_numpy(source_array).permute(2, 0, 1)
        .unsqueeze(0).unsqueeze(2).to(device)
    )

    generator = torch.Generator(device=device).manual_seed(seed)
    clip = torch.randn(
        (1, 3, frames, size, size), generator=generator, device=device
    )
    tokens = encode_prompt(prompt).unsqueeze(0).to(device)
    schedule = torch.linspace(model.max_steps - 1, 0, steps, device=device).long()

    for index, value in enumerate(schedule):
        timestep = int(value.item())
        t = torch.tensor([timestep], device=device)
        predicted_noise = model(clip, t, tokens, source_tensor)
        alpha = alpha_bar[timestep]
        clean = (
            (clip - torch.sqrt(1 - alpha) * predicted_noise) / torch.sqrt(alpha)
        ).clamp(-1, 1)
        if index + 1 < len(schedule):
            previous = int(schedule[index + 1].item())
            previous_alpha = alpha_bar[previous]
            clip = (
                torch.sqrt(previous_alpha) * clean
                + torch.sqrt(1 - previous_alpha) * predicted_noise
            )
        else:
            clip = clean

    pixels = (
        (clip[0].permute(1, 2, 3, 0).cpu().numpy() + 1) * 127.5
    ).clip(0, 255).astype(np.uint8)
    return pixels


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--checkpoint", default="checkpoints/riksdo-video.pt")
    parser.add_argument("--image", required=True, help="Path to the conditioning image")
    parser.add_argument("--prompt", required=True, help="Describe the intended motion")
    parser.add_argument("--out", default="evaluation/riksdo-video.mp4")
    parser.add_argument("--steps", type=int, default=50)
    parser.add_argument("--frames", type=int, default=None)
    parser.add_argument("--fps", type=int, default=8)
    parser.add_argument("--seed", type=int, default=1234)
    args = parser.parse_args()

    if not 5 <= args.steps <= 250:
        raise ValueError("steps must be between 5 and 250")
    if not 2 <= args.fps <= 24:
        raise ValueError("fps must be between 2 and 24")
    if len(args.prompt.strip()) < 3:
        raise ValueError("prompt must contain at least 3 characters")

    checkpoint_path = Path(args.checkpoint)
    image_path = Path(args.image)
    if not checkpoint_path.is_file():
        raise SystemExit(
            f"Checkpoint not found: {checkpoint_path}. Train the video model first."
        )
    if not image_path.is_file():
        raise SystemExit(f"Conditioning image not found: {image_path}")

    device = "cuda" if torch.cuda.is_available() else "cpu"
    checkpoint = torch.load(checkpoint_path, map_location=device, weights_only=True)
    model = RiksdoVideoDiffusion().to(device)
    try:
        model.load_state_dict(checkpoint["model"])
    except (KeyError, RuntimeError) as exc:
        raise SystemExit(f"Checkpoint is incompatible with this model version: {exc}") from exc
    model.eval()

    size = int(checkpoint.get("size", 64))
    frames = args.frames if args.frames is not None else int(checkpoint.get("frames", 8))
    if frames < 2:
        raise ValueError("frames must be at least 2")

    beta = cosine_schedule(model.max_steps, device)
    alpha_bar = torch.cumprod(1 - beta, dim=0)
    with Image.open(image_path) as source:
        pixels = sample(
            model, alpha_bar, args.prompt, source, size, frames,
            args.steps, args.seed, device,
        )

    output = Path(args.out)
    output.parent.mkdir(parents=True, exist_ok=True)
    try:
        iio.imwrite(output, pixels, fps=args.fps, codec="libx264")
    except Exception as exc:
        raise SystemExit(
            "MP4 encoding failed. Install the imageio[ffmpeg] dependency and retry."
        ) from exc

    metadata = {
        "checkpoint": str(checkpoint_path),
        "checkpoint_epoch": checkpoint.get("epoch"),
        "checkpoint_val_loss": checkpoint.get("val_loss"),
        "conditioning_image": str(image_path),
        "prompt": args.prompt,
        "size": size,
        "frames": frames,
        "fps": args.fps,
        "duration_seconds": round(frames / args.fps, 3),
        "steps": args.steps,
        "seed": args.seed,
        "device": device,
        "output": str(output),
        "note": "Inspect motion continuity, subject identity, and flicker manually.",
    }
    output.with_suffix(".json").write_text(
        json.dumps(metadata, indent=2), encoding="utf-8"
    )
    print(f"Saved video evaluation: {output}")
    print(f"Saved evaluation metadata: {output.with_suffix('.json')}")


if __name__ == "__main__":
    main()
