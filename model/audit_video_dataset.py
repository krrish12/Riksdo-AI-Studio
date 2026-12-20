"""Audit captioned video data for duplicates, readability, and visible motion.

This is a dataset quality report, not a model-quality score. It never uploads
media. Motion is estimated from sampled, resized frames using pixel differences.
"""
import argparse
import hashlib
from pathlib import Path

import imageio.v3 as iio
import numpy as np

VIDEO_EXTS = {".mp4", ".mov", ".webm"}


def file_sha256(path):
    digest = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def frame_signature(frame, side=32):
    array = np.asarray(frame)
    if array.ndim == 2:
        array = np.repeat(array[..., None], 3, axis=2)
    if array.ndim != 3 or array.shape[2] < 3:
        raise ValueError("Expected a grayscale or RGB video frame")
    array = array[..., :3].astype(np.float32)
    ys = np.linspace(0, array.shape[0] - 1, side).astype(int)
    xs = np.linspace(0, array.shape[1] - 1, side).astype(int)
    return array[ys][:, xs].mean(axis=2)


def motion_score(frames):
    """Return mean absolute adjacent-frame pixel difference, 0..255."""
    if len(frames) < 2:
        return 0.0
    signatures = [frame_signature(frame) for frame in frames]
    differences = [
        float(np.abs(b - a).mean())
        for a, b in zip(signatures, signatures[1:])
    ]
    return float(np.mean(differences))


def inspect_video(path, max_samples=12):
    metadata = iio.immeta(path)
    frames = []
    frame_count = 0
    for frame in iio.imiter(path):
        frame_count += 1
        if len(frames) < max_samples:
            frames.append(np.asarray(frame))
    if frame_count < 2:
        raise ValueError("Video must contain at least two readable frames")
    height, width = frames[0].shape[:2]
    return {
        "frames": frame_count,
        "width": width,
        "height": height,
        "fps": metadata.get("fps"),
        "duration": metadata.get("duration"),
        "motion_score": motion_score(frames),
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", default="data")
    parser.add_argument("--max-samples", type=int, default=12)
    parser.add_argument("--min-videos", type=int, default=5)
    parser.add_argument("--min-motion", type=float, default=0.5)
    args = parser.parse_args()
    if args.max_samples < 2 or args.min_videos < 1 or args.min_motion < 0:
        raise ValueError("max-samples >=2, min-videos >=1, min-motion >=0 required")

    root = Path(args.data)
    video_dir, captions = root / "videos", root / "captions"
    videos = sorted(
        p for p in video_dir.glob("*")
        if p.is_file() and p.suffix.lower() in VIDEO_EXTS
    ) if video_dir.exists() else []
    errors, warnings = [], []
    hashes = {}
    reports = []

    if len(videos) < args.min_videos:
        warnings.append(
            f"Only {len(videos)} videos found; target is at least {args.min_videos} "
            "distinct, representative clips for an initial experiment."
        )

    for path in videos:
        caption_path = captions / (path.stem + ".txt")
        if not caption_path.is_file() or not caption_path.read_text(encoding="utf-8").strip():
            errors.append(f"Missing/empty caption: {caption_path}")
        digest = file_sha256(path)
        if digest in hashes:
            warnings.append(f"Exact duplicate video: {path.name} matches {hashes[digest]}")
        else:
            hashes[digest] = path.name
        try:
            report = inspect_video(path, args.max_samples)
            report["name"] = path.name
            reports.append(report)
            if report["motion_score"] < args.min_motion:
                warnings.append(
                    f"Very low sampled motion in {path.name} "
                    f"(score={report['motion_score']:.3f}); check for still-image clips."
                )
            if report["width"] < 128 or report["height"] < 128:
                warnings.append(
                    f"Low resolution in {path.name}: {report['width']}x{report['height']}"
                )
        except Exception as exc:
            errors.append(f"Unreadable video {path.name}: {exc}")

    print(f"Video clips: {len(videos)} | readable: {len(reports)}")
    for item in reports:
        print(
            "CLIP:",
            f"{item['name']} frames={item['frames']} size={item['width']}x{item['height']}",
            f"fps={item['fps']} duration={item['duration']}",
            f"sampled_motion={item['motion_score']:.3f}",
        )
    for item in warnings:
        print("WARNING:", item)
    for item in errors:
        print("ERROR:", item)
    if errors:
        raise SystemExit(1)
    print("Video dataset audit completed. Review warnings and captions manually.")
    print("Pixel motion scores are rough screening signals, not proof of realistic motion.")
    print("Use only video you own or are licensed to use for model training.")


if __name__ == "__main__":
    main()
