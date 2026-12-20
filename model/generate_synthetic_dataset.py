"""Generate an original, deterministic synthetic starter dataset without pretrained models.

The renderer draws stylized scenes and animates simple scene elements and camera
motion. This is pipeline-bootstrap data, not photorealistic footage or a substitute
for licensed real-world motion data.
"""
import argparse
import json
import math
import random
from pathlib import Path

import imageio.v3 as iio
import numpy as np
from PIL import Image, ImageDraw

SCENES = [
    ("kerala_backwaters", "Kerala backwaters", "A small boat glides across calm water beneath coconut palms."),
    ("coastal_sunrise", "Indian coastline at sunrise", "Gentle waves roll toward a warm sunrise over the sea."),
    ("hill_station", "Green Indian hill station", "Clouds drift over layered green hills and a winding road."),
    ("city_evening", "Indian city at evening", "A compact car travels along a city street beneath glowing windows."),
    ("village_fields", "Rural Indian fields", "A farmer walks along a field path as crops sway in the breeze."),
    ("desert_caravan", "Rajasthan desert", "A camel silhouette moves slowly across golden dunes."),
    ("forest_waterfall", "Forest waterfall", "Water falls between green hills as mist drifts through the trees."),
    ("mountain_lake", "Himalayan mountain lake", "Clouds drift above distant peaks reflected in a quiet lake."),
]


def lerp(a, b, t):
    return a + (b - a) * t


def draw_scene(scene_index, variant, frame_index, frames, size, seed):
    rng = random.Random(seed)
    t = frame_index / max(1, frames - 1)
    w = h = size
    image = Image.new("RGB", (w, h), (125, 177, 211))
    d = ImageDraw.Draw(image)

    # Sky and sun
    sky = (int(lerp(102, 235, t * 0.25)), int(lerp(157, 190, t * 0.25)), int(lerp(205, 125, t * 0.25)))
    d.rectangle((0, 0, w, int(h * .64)), fill=sky)
    sun_x = int(w * (.78 - .12 * t))
    d.ellipse((sun_x - size//14, h//8, sun_x + size//14, h//8 + size//7), fill=(255, 218, 145))

    # Distant layered terrain
    palettes = [
        ((48, 117, 102), (30, 91, 82)),
        ((61, 126, 96), (31, 87, 76)),
        ((86, 139, 122), (47, 103, 91)),
        ((100, 111, 113), (61, 78, 88)),
        ((87, 139, 76), (47, 103, 58)),
        ((197, 150, 83), (159, 108, 55)),
        ((59, 118, 72), (34, 86, 54)),
        ((135, 168, 184), (83, 129, 147)),
    ]
    far, near = palettes[scene_index]
    ridge1 = [(x, int(h*.49 + math.sin(x/size*8 + variant)*h*.045)) for x in range(0, w+1, max(2, size//16))]
    d.polygon([(0, h*.68)] + ridge1 + [(w, h*.68)], fill=far)
    ridge2 = [(x, int(h*.57 + math.sin(x/size*9 + variant*.7)*h*.04)) for x in range(0, w+1, max(2, size//16))]
    d.polygon([(0, h*.75)] + ridge2 + [(w, h*.75)], fill=near)

    # Foreground scene-specific surfaces
    if scene_index in (0, 1, 6, 7):
        water_top = int(h*.64)
        water = (51, 130, 147) if scene_index != 7 else (63, 137, 158)
        d.rectangle((0, water_top, w, h), fill=water)
        for k in range(12):
            y = int(water_top + (k+1)*(h-water_top)/14)
            shift = int((t * 12 + k*9) % w)
            d.line((shift, y, min(w, shift + w//5), y), fill=(130, 190, 187), width=max(1, size//180))
    elif scene_index in (2, 4):
        d.rectangle((0, int(h*.68), w, h), fill=(57, 112, 63))
        for k in range(7):
            x = int((k+.5)*w/7)
            d.line((x, h, int(w*.5 + (x-w*.5)*.5), int(h*.66)), fill=(119, 151, 73), width=max(1, size//90))
    elif scene_index == 5:
        d.rectangle((0, int(h*.68), w, h), fill=(184, 131, 69))
        for k in range(5):
            y = int(h*(.72+k*.06))
            d.arc((-w//3, y-h//4, w+w//3, y+h//4), 0, 180, fill=(222, 178, 111), width=max(1, size//100))
    else:
        d.rectangle((0, int(h*.68), w, h), fill=(65, 75, 77))
        for k in range(5):
            x = int((k+.5)*w/5)
            bh = int(h*(.14 + .08*((k+variant)%3)))
            d.rectangle((x-w//14, int(h*.68)-bh, x+w//14, int(h*.68)), fill=(57, 68, 78))
            for wy in range(int(h*.68)-bh+4, int(h*.68)-4, max(4, size//18)):
                for wx in range(x-w//14+3, x+w//14-2, max(4, size//16)):
                    d.rectangle((wx, wy, wx+1, wy+1), fill=(245, 193, 107))

    # Repeated palms / trees for the coastal and forest scenes
    if scene_index in (0, 1, 2, 6):
        for k in range(3):
            x = int((.08 + k*.38)*w)
            base_y = int(h*.70)
            top_y = int(h*(.27 + .03*k))
            sway = int(math.sin(t*math.pi*2 + k)*w*.018)
            d.line((x, base_y, x+sway, top_y), fill=(91, 67, 45), width=max(2, size//32))
            for a in range(5):
                end_x = x+sway + int(math.cos(a*math.pi/2.5)*w*.12)
                end_y = top_y + int(math.sin(a*math.pi/2.5)*h*.09)
                d.line((x+sway, top_y, end_x, end_y), fill=(37, 100, 61), width=max(2, size//24))

    # Moving subject, deliberately stylized and clearly synthetic.
    move = int((t-.5)*w*.25)
    if scene_index == 0:
        bx = int(w*.5 + move)
        by = int(h*.72)
        d.polygon([(bx-w//9, by), (bx+w//9, by), (bx+w//13, by+h//18), (bx-w//13, by+h//18)], fill=(104, 57, 37))
        d.line((bx, by, bx, by-h//5), fill=(235, 224, 194), width=max(1, size//100))
        d.polygon([(bx, by-h//5), (bx+w//10, by-h//16), (bx, by-h//16)], fill=(238, 227, 197))
    elif scene_index == 3:
        cx = int(w*.5 + move)
        cy = int(h*.69)
        d.rounded_rectangle((cx-w//9, cy-h//14, cx+w//9, cy+h//22), radius=size//30, fill=(179, 74, 55))
        d.rectangle((cx-w//14, cy-h//16, cx+w//14, cy-h//35), fill=(70, 112, 133))
        for xx in (cx-w//12, cx+w//12):
            d.ellipse((xx-size//24, cy+h//35, xx+size//24, cy+h//12), fill=(27, 31, 36))
    elif scene_index in (4, 5):
        px = int(w*.48 + move)
        py = int(h*.68)
        d.ellipse((px-size//28, py-h//7-size//28, px+size//28, py-h//7+size//28), fill=(80, 54, 43))
        d.line((px, py-h//7, px, py-h//24), fill=(52, 59, 70), width=max(3, size//24))
        leg = int(math.sin(t*math.pi*4)*size*.035)
        d.line((px, py-h//24, px-size//22+leg, py), fill=(47, 48, 57), width=max(2, size//28))
        d.line((px, py-h//24, px+size//22-leg, py), fill=(47, 48, 57), width=max(2, size//28))
    elif scene_index == 6:
        for k in range(18):
            x = int((k*37 + variant*13) % w)
            y = int(h*.55 + (k*19 % int(h*.4)))
            d.line((x, y, x+int(math.sin(t*5+k)*3), y+size//12), fill=(190, 222, 216), width=max(1, size//100))
    elif scene_index == 7:
        for k in range(7):
            x = int((k+.5)*w/7)
            y = int(h*.69 + math.sin(t*3+k)*2)
            d.ellipse((x-size//18, y-size//90, x+size//18, y+size//90), fill=(174, 204, 205))

    # Soft vignette-like frame edges and mild per-variant grain-free color variation.
    if variant % 2:
        overlay = Image.new("RGB", (w, h), (8, 12, 18))
        image = Image.blend(image, overlay, 0.025)
    return image


def render_clip(scene_index, variant, frames, size, seed):
    return np.stack([
        np.asarray(draw_scene(scene_index, variant, i, frames, size, seed), dtype=np.uint8)
        for i in range(frames)
    ])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", default="data")
    parser.add_argument("--scenes", type=int, default=8, help="Number of scene templates to use (1-8)")
    parser.add_argument("--variants", type=int, default=4, help="Variants per scene")
    parser.add_argument("--frames", type=int, default=8)
    parser.add_argument("--size", type=int, default=128)
    parser.add_argument("--fps", type=int, default=8)
    parser.add_argument("--seed", type=int, default=2026)
    args = parser.parse_args()
    if not 1 <= args.scenes <= len(SCENES) or args.variants < 1 or args.frames < 2 or args.size < 64 or args.fps < 1:
        raise SystemExit("scenes must be 1-8, variants >= 1, frames >= 2, size >= 64, fps >= 1")

    root = Path(args.out)
    image_dir, video_dir, caption_dir = root/"images", root/"videos", root/"captions"
    for folder in (image_dir, video_dir, caption_dir):
        folder.mkdir(parents=True, exist_ok=True)

    manifest = []
    total = 0
    for scene_index, (slug, title, base_caption) in enumerate(SCENES[:args.scenes]):
        for variant in range(args.variants):
            name = f"{slug}_{variant+1:03d}"
            image = draw_scene(scene_index, variant, 0, args.frames, args.size, args.seed + scene_index*1000 + variant)
            image.save(image_dir/f"{name}.png")
            image_caption = f"Stylized synthetic illustration of {title.lower()}, variant {variant+1}; {base_caption}"
            (caption_dir/f"{name}.txt").write_text(image_caption, encoding="utf-8")

            clip = render_clip(scene_index, variant, args.frames, args.size, args.seed + scene_index*1000 + variant)
            video_name = f"{name}_motion"
            iio.imwrite(video_dir/f"{video_name}.mp4", clip, fps=args.fps, codec="libx264")
            motion_caption = (
                f"{base_caption} The subject and scene elements move in a simple stylized animation; "
                f"synthetic scene template {slug}, variation {variant+1}. "
                "This is procedurally rendered training-bootstrap footage, not a real recording."
            )
            (caption_dir/f"{video_name}.txt").write_text(motion_caption, encoding="utf-8")
            manifest.append({
                "id": name, "image": f"images/{name}.png",
                "image_caption": image_caption, "video": f"videos/{video_name}.mp4",
                "video_caption": motion_caption, "frames": args.frames, "fps": args.fps,
                "size": args.size, "synthetic": True,
            })
            total += 1

    (root/"synthetic_manifest.json").write_text(json.dumps({
        "generator": "RIKSDO procedural renderer", "seed": args.seed,
        "scene_count": args.scenes, "variants_per_scene": args.variants,
        "clip_count": total, "notice": "Synthetic stylized bootstrap data; not photorealistic footage."
    }, indent=2), encoding="utf-8")
    (root/"synthetic_manifest.jsonl").write_text(
        "".join(json.dumps(row, ensure_ascii=False)+"\n" for row in manifest), encoding="utf-8"
    )
    print(f"Generated {total} original synthetic images and {total} matching MP4 clips in {root}")
    print("Reminder: this dataset tests and bootstraps the pipeline; it does not teach photorealistic people or complex real-world motion.")


if __name__ == "__main__":
    main()
