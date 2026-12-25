# RIKSDO V2 — Step 17: Wan 2.1 Video Generation

This document records the first-video generation cell and the prompt-cleaning dependency repair for the Colab recovery environment.

## Runtime prerequisites

The RIKSDO V2 recovery cell must already have assembled `pipe` with:
- Wan 2.1 T2V 1.3B pipeline
- FP16 transformer with block-level group offloading
- 4-bit NF4 UMT5 text encoder
- CPU FP32 VAE
- Original `UniPCMultistepScheduler` (`flow_shift=3.0`)

Install and expose `ftfy` to the Wan pipeline module before generation:

```python
%pip install -q ftfy

import ftfy
import diffusers.pipelines.wan.pipeline_wan as wan_module
wan_module.ftfy = ftfy

print("ftfy:", ftfy.__version__)
print("Wan prompt preprocessing ready.")
```

## Step 17 generation cell

```python
import os, gc, torch
from diffusers.utils import export_to_video

print("=" * 65)
print("RIKSDO V2 — STEP 17 VIDEO GENERATION")
print("=" * 65)

prompt = (
    "A majestic white-tailed eagle soaring gracefully over a "
    "beautiful mountain landscape, cinematic natural lighting, "
    "realistic documentary footage, smooth camera movement"
)

seed = 20261225
height = 480
width = 832
num_frames = 9
num_inference_steps = 30
guidance_scale = 5.0
fps = 4

output_dir = "/content/RIKSDO_V2_OUTPUT"
os.makedirs(output_dir, exist_ok=True)
output_path = os.path.join(output_dir, "riksdo_v2_step17.mp4")

gc.collect()
torch.cuda.empty_cache()

assert "pipe" in globals(), "Pipeline missing. Run recovery cell first."
assert pipe.scheduler.__class__.__name__ == "UniPCMultistepScheduler"
assert pipe.scheduler.config.flow_shift == 3.0

# Ensure the pipeline module has the dependency in its own global namespace.
import ftfy
import diffusers.pipelines.wan.pipeline_wan as wan_module
wan_module.ftfy = ftfy

generator = torch.Generator(device="cuda").manual_seed(seed)

print("\n[1] CONFIGURATION")
print("Scheduler:", pipe.scheduler.__class__.__name__)
print("Flow shift:", pipe.scheduler.config.flow_shift)
print("Resolution:", width, "x", height)
print("Frames:", num_frames)
print("Inference steps:", num_inference_steps)
print("Seed:", seed)

print("\n[2] GENERATING VIDEO...")
with torch.inference_mode():
    result = pipe(
        prompt=prompt,
        height=height,
        width=width,
        num_frames=num_frames,
        num_inference_steps=num_inference_steps,
        guidance_scale=guidance_scale,
        generator=generator
    )

frames = result.frames[0]

print("\n[3] EXPORTING MP4...")
export_to_video(frames, output_path, fps=fps)

assert os.path.exists(output_path) and os.path.getsize(output_path) > 0

print("\n[4] GENERATION COMPLETE")
print("Output:", output_path)
print("File size:", round(os.path.getsize(output_path) / 1024 / 1024, 2), "MB")
print("Frames:", len(frames))
print("Resolution:", frames[0].size)
print("\nRIKSDO V2 STEP 17 SUCCESS")
```

## Test configuration

| Setting | Value |
|---|---|
| Model | Wan 2.1 T2V 1.3B |
| Scheduler | UniPCMultistepScheduler |
| Flow shift | 3.0 |
| Resolution | 832 × 480 |
| Frames | 9 |
| Inference steps | 30 |
| Guidance scale | 5.0 |
| Seed | 20261225 |
| FPS | 4 |

**Status:** Generation attempt reached Wan prompt preprocessing but stopped with `NameError: ftfy is not defined`. The package was installed (`ftfy 6.3.1`); the module-global binding repair above was then identified. A successful MP4 export has not yet been confirmed.

The generated MP4 is created in the Colab runtime at `/content/RIKSDO_V2_OUTPUT/riksdo_v2_step17.mp4`. It is not included in this source-code commit. Do not commit model weights or large generated media files to this repository.
