"""Validate RIKSDO's locally supplied training dataset without uploading files."""
import argparse
from pathlib import Path
from PIL import Image
import imageio.v3 as iio

IMAGE_EXTS = {".jpg", ".jpeg", ".png", ".webp"}
VIDEO_EXTS = {".mp4", ".mov", ".webm"}

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", default="data")
    parser.add_argument("--min-images", type=int, default=1)
    parser.add_argument("--min-videos", type=int, default=0)
    args = parser.parse_args()
    root = Path(args.data)
    image_dir, video_dir, captions = root / "images", root / "videos", root / "captions"
    images = sorted(p for p in image_dir.glob("*") if p.suffix.lower() in IMAGE_EXTS) if image_dir.exists() else []
    videos = sorted(p for p in video_dir.glob("*") if p.suffix.lower() in VIDEO_EXTS) if video_dir.exists() else []
    errors, warnings = [], []
    if len(images) < args.min_images:
        errors.append(f"Need at least {args.min_images} images; found {len(images)}")
    if len(videos) < args.min_videos:
        errors.append(f"Need at least {args.min_videos} videos; found {len(videos)}")
    for path in images:
        try:
            with Image.open(path) as image:
                image.verify()
        except Exception as exc:
            errors.append(f"Unreadable image {path}: {exc}")
        cap = captions / (path.stem + ".txt")
        if not cap.exists() or not cap.read_text(encoding="utf-8").strip():
            warnings.append(f"Missing/empty caption: {cap}")
    for path in videos:
        try:
            metadata = iio.immeta(path)
            if not metadata.get("nframes") and not metadata.get("duration"):
                warnings.append(f"Could not determine video length: {path}")
        except Exception as exc:
            errors.append(f"Unreadable video {path}: {exc}")
        cap = captions / (path.stem + ".txt")
        if not cap.exists() or not cap.read_text(encoding="utf-8").strip():
            warnings.append(f"Missing/empty caption: {cap}")
    print(f"Images: {len(images)} | Videos: {len(videos)}")
    for item in warnings:
        print("WARNING:", item)
    for item in errors:
        print("ERROR:", item)
    if errors:
        raise SystemExit(1)
    print("Dataset structure validation passed.")
    if warnings:
        print("Add accurate captions before meaningful training.")
    print("Confirm all media is owned by you or licensed for model training.")

if __name__ == "__main__":
    main()
