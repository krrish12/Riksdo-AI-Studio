"""Create clearly-labelled synthetic pan/zoom clips from owned still images.

These clips are useful only for testing the video data pipeline. They are not
real captured motion and are not a substitute for diverse licensed video data.
"""
import argparse
from pathlib import Path

import imageio.v3 as iio
import numpy as np
from PIL import Image

IMAGE_EXTS = {".jpg", ".jpeg", ".png", ".webp"}


def render_motion(image: Image.Image, frames: int, size: int, motion: str):
    image = image.convert("RGB")
    width, height = image.size
    # Use a square source region so all frames have a consistent aspect ratio.
    side = min(width, height)
    output = []
    for index in range(frames):
        progress = index / max(1, frames - 1)
        zoom = 1.0 + 0.10 * progress if motion == "push-in" else 1.10 - 0.10 * progress
        crop_side = max(2, int(side / zoom))
        travel = (side - crop_side) * 0.5
        if motion == "pan-left":
            left = int((side - crop_side) * progress)
            top = int(travel)
        elif motion == "pan-right":
            left = int((side - crop_side) * (1.0 - progress))
            top = int(travel)
        else:
            left = int(travel)
            top = int(travel)
        # Center the square crop within the original image.
        origin_x = (width - side) // 2
        origin_y = (height - side) // 2
        frame = image.crop((
            origin_x + left, origin_y + top,
            origin_x + left + crop_side, origin_y + top + crop_side,
        )).resize((size, size), Image.Resampling.LANCZOS)
        output.append(np.asarray(frame, dtype=np.uint8))
    return np.stack(output)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data", default="data")
    parser.add_argument("--frames", type=int, default=8)
    parser.add_argument("--size", type=int, default=64)
    parser.add_argument("--fps", type=int, default=8)
    parser.add_argument("--motion", choices=["push-in", "pull-out", "pan-left", "pan-right"], default="push-in")
    parser.add_argument("--limit", type=int, default=0, help="Maximum images; 0 means all")
    args = parser.parse_args()
    if args.frames < 2 or args.size < 32 or args.fps < 1 or args.limit < 0:
        raise ValueError("frames >= 2, size >= 32, fps >= 1, and limit >= 0 are required")

    root = Path(args.data)
    image_dir = root / "images"
    caption_dir = root / "captions"
    video_dir = root / "videos"
    video_dir.mkdir(parents=True, exist_ok=True)
    images = sorted(p for p in image_dir.glob("*") if p.suffix.lower() in IMAGE_EXTS)
    if args.limit:
        images = images[:args.limit]
    if not images:
        raise SystemExit(f"No supported images found in {image_dir}")

    created = 0
    for path in images:
        caption_path = caption_dir / f"{path.stem}.txt"
        if not caption_path.is_file() or not caption_path.read_text(encoding="utf-8").strip():
            print(f"SKIP {path.name}: missing non-empty caption {caption_path}")
            continue
        with Image.open(path) as image:
            clip = render_motion(image, args.frames, args.size, args.motion)
        output = video_dir / f"{path.stem}_{args.motion}.mp4"
        iio.imwrite(output, clip, fps=args.fps, codec="libx264")
        motion_caption = (
            f"{caption_path.read_text(encoding='utf-8').strip()}. "
            f"Synthetic camera motion: {args.motion}; generated from a still image."
        )
        (caption_dir / f"{path.stem}_{args.motion}.txt").write_text(
            motion_caption, encoding="utf-8"
        )
        print(f"Created {output}")
        created += 1

    if created == 0:
        raise SystemExit("No clips created; add images with matching caption files.")
    print(
        f"Created {created} synthetic clips. Pipeline-test data only; "
        "do not treat it as real-world motion training data."
    )


if __name__ == "__main__":
    main()
