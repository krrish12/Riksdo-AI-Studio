"""Generate a reproducible prompt grid from a trained RIKSDO image checkpoint.

This is an evaluation utility, not a training shortcut. It refuses to run when
there is no checkpoint and records the exact prompts/seeds used for comparison.
"""
import argparse
import json
from pathlib import Path

import torch
from PIL import Image, ImageDraw, ImageFont

from riksdo_model import RiksdoDiffusion, encode_prompt, cosine_schedule


DEFAULT_PROMPTS = [
    "Cinematic wide shot of a Kerala backwater at sunrise, coconut palms reflected in calm water",
    "A bustling Indian monsoon market street, colorful umbrellas, cinematic natural light",
    "A mountain train crossing a misty Himalayan valley, atmospheric film composition",
    "A quiet tea estate in the Western Ghats after rain, soft golden-hour light",
]


@torch.inference_mode()
def sample(model, alpha_bar, prompt, size, steps, seed, device):
    generator = torch.Generator(device=device).manual_seed(seed)
    image = torch.randn((1, 3, size, size), generator=generator, device=device)
    tokens = encode_prompt(prompt).unsqueeze(0).to(device)
    schedule = torch.linspace(model.max_steps - 1, 0, steps, device=device).long()

    for index, value in enumerate(schedule):
        timestep = int(value.item())
        t = torch.tensor([timestep], device=device)
        predicted_noise = model(image, t, tokens)
        alpha = alpha_bar[timestep]
        clean = ((image - torch.sqrt(1 - alpha) * predicted_noise) / torch.sqrt(alpha)).clamp(-1, 1)
        if index + 1 < len(schedule):
            previous = int(schedule[index + 1].item())
            previous_alpha = alpha_bar[previous]
            image = torch.sqrt(previous_alpha) * clean + torch.sqrt(1 - previous_alpha) * predicted_noise
        else:
            image = clean

    pixels = ((image[0].permute(1, 2, 0).cpu() + 1) * 127.5).clamp(0, 255).byte().numpy()
    return Image.fromarray(pixels)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--checkpoint", default="checkpoints/riksdo-image.pt")
    parser.add_argument("--out", default="evaluation/riksdo-prompt-grid.png")
    parser.add_argument("--steps", type=int, default=50)
    parser.add_argument("--seed", type=int, default=1234)
    parser.add_argument("--prompts", nargs="*", default=DEFAULT_PROMPTS)
    args = parser.parse_args()

    if not 5 <= args.steps <= 250:
        raise ValueError("steps must be between 5 and 250")
    checkpoint_path = Path(args.checkpoint)
    if not checkpoint_path.is_file():
        raise SystemExit(
            f"Checkpoint not found: {checkpoint_path}. Train the image model first; "
            "evaluation will not create or invent a checkpoint."
        )

    device = "cuda" if torch.cuda.is_available() else "cpu"
    checkpoint = torch.load(checkpoint_path, map_location=device, weights_only=True)
    model = RiksdoDiffusion().to(device)
    try:
        model.load_state_dict(checkpoint["model"])
    except (KeyError, RuntimeError) as exc:
        raise SystemExit(f"Checkpoint is incompatible with this model version: {exc}") from exc
    model.eval()
    size = int(checkpoint.get("size", 64))
    beta = cosine_schedule(model.max_steps, device)
    alpha_bar = torch.cumprod(1 - beta, dim=0)

    tile_w, tile_h, label_h = 320, 320, 58
    columns = 2
    rows = (len(args.prompts) + columns - 1) // columns
    grid = Image.new("RGB", (columns * tile_w, rows * (tile_h + label_h)), "white")
    draw = ImageDraw.Draw(grid)
    font = ImageFont.load_default()

    for index, prompt in enumerate(args.prompts):
        seed = args.seed + index
        generated = sample(model, alpha_bar, prompt, size, args.steps, seed, device)
        generated = generated.resize((tile_w, tile_h), Image.Resampling.LANCZOS)
        x = (index % columns) * tile_w
        y = (index // columns) * (tile_h + label_h)
        grid.paste(generated, (x, y))
        draw.multiline_text((x + 6, y + tile_h + 5), f"seed={seed} | {prompt[:90]}", fill="black", font=font)

    output = Path(args.out)
    output.parent.mkdir(parents=True, exist_ok=True)
    grid.save(output)
    metadata = {
        "checkpoint": str(checkpoint_path),
        "checkpoint_epoch": checkpoint.get("epoch"),
        "checkpoint_val_loss": checkpoint.get("val_loss"),
        "size": size,
        "steps": args.steps,
        "base_seed": args.seed,
        "prompts": args.prompts,
        "device": device,
        "output": str(output),
        "note": "Visual inspection is required; a low loss alone does not establish image quality.",
    }
    output.with_suffix(".json").write_text(json.dumps(metadata, indent=2), encoding="utf-8")
    print(f"Saved prompt grid: {output}")
    print(f"Saved evaluation metadata: {output.with_suffix('.json')}")


if __name__ == "__main__":
    main()
