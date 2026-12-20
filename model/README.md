# RIKSDO model research runtime

RIKSDO is a from-scratch research project. Image and temporal-video networks start with random weights. The project does not download pretrained weights, use Hugging Face, or call hosted image/video generation APIs.

## Model components

- `riksdo_model.py`: byte-level text-conditioned image diffusion denoiser.
- `train.py`: image/caption training loop from random initialization with held-out validation.
- `evaluate.py`: reproducible prompt-grid evaluation for a trained image checkpoint.
- `video_model.py`: spatial-temporal 3D-convolution diffusion denoiser conditioned on a source frame and caption.\n- `video_sampling.py`: shared sampler that clamps the conditioning frame through reverse diffusion and restores it exactly as output frame zero.
- `train_video.py`: temporal model training from video/caption pairs.
- `serve.py`: checkpoint-backed image and image-to-video inference API.

These are original starter architectures, not production-quality cinematic models. The image and video starters target 64x64 research output and short clips. Quality depends on dataset scale, caption quality, compute, architecture improvements, and evaluation.

## Dataset rules and layout

Use only media you own or have permission to use for model training. Keep a caption file for every asset.

```
data/
  images/
    scene_001.jpg
  videos/
    motion_001.mp4
  captions/
    scene_001.txt
    motion_001.txt
```

Image captions should describe scene, subjects, composition, lighting, and style. Video captions should additionally describe visible motion and camera movement. Avoid private or sensitive footage.

Validate the dataset before training:

```bash
python validate_dataset.py --data data --min-images 1
python validate_dataset.py --data data --min-images 1 --min-videos 1
```

Audit video clips before training:

```bash
python audit_video_dataset.py --data data --min-videos 5 --min-motion 0.5
```

The audit checks readable frames, exact duplicate files, matching nonempty captions, resolution, and a rough adjacent-frame pixel-difference score. A low score can flag still-image clips, but a high score does not prove realistic motion or good training value. Review each clip and caption yourself.

The validator checks readable files and reports missing captions. Training now refuses to start if any image caption is missing or empty.

## Train the image model from scratch

```bash
pip install -r requirements.txt
python train.py --data data --epochs 10 --batch-size 8 --size 64 --val-fraction 0.1
```

Initial weights are random. Checkpoints are saved to `checkpoints/riksdo-image.pt`. For fewer than five images, the script warns and disables the validation split; such a run is only a pipeline test, not evidence of useful model quality.

## Evaluate a trained image checkpoint

```bash
python evaluate.py --checkpoint checkpoints/riksdo-image.pt --out evaluation/prompt-grid.png --steps 50 --seed 1234
```

The evaluator generates a repeatable grid from four held-out-style cinematic prompts and writes a JSON sidecar containing prompts, seeds, checkpoint epoch, and validation loss. Inspect the image visually; training loss alone does not prove quality. The evaluator exits clearly if the checkpoint is missing.

## Generate an original synthetic starter dataset without pretrained models

Generate stylized scene images, animated MP4 clips, captions, and manifests locally:

```bash
pip install -r requirements.txt
python generate_synthetic_dataset.py --out data --scenes 8 --variants 4 --frames 8 --size 128 --fps 8
python validate_dataset.py --data data --min-images 1
python validate_dataset.py --data data --min-images 1 --min-videos 1
python audit_video_dataset.py --data data --min-videos 5 --min-motion 0.5
```

This creates 32 images and 32 matching clips by default. It uses a deterministic Pillow renderer and does not download weights or call external generation APIs. The scenes are stylized illustrations with simple animated elements; they are not photorealistic AI imagery. Treat this as pipeline-bootstrap data only. It is not sufficient to train a production-quality image/video generator, particularly for realistic human movement.

## Create synthetic motion clips for pipeline testing

If you currently have still images but no video footage, you can create simple pan/zoom MP4 clips:

```bash
python make_motion_clips.py --data data --frames 8 --size 64 --fps 8 --motion push-in
```

This writes clips under `data/videos/` and matching captions under `data/captions/`. These clips contain only synthetic camera movement over still images. They are useful for checking video loading and training code, but they do not teach realistic object motion, actions, or cinematic movement. Do not use them as the sole dataset for a meaningful video model.

## Train the temporal video model from scratch

```bash
python train_video.py --data data --epochs 10 --batch-size 1 --size 64 --frames 8
```

The first frame conditions the generated clip and is excluded from the denoising loss; the model learns to denoise subsequent frames from paired video/caption examples. The starter configuration is not yet a cinematic video generator.

## Evaluate a trained image-to-video checkpoint

After training the temporal model and confirming that the checkpoint exists, run:

```bash
python evaluate_video.py \
  --checkpoint checkpoints/riksdo-video.pt \
  --image data/images/scene_001.jpg \
  --prompt "gentle camera push-in as the trees sway in the breeze" \
  --out evaluation/scene-001.mp4 --steps 50 --fps 8 --seed 1234
```

The evaluator writes an MP4 and a JSON sidecar with the checkpoint, conditioning image, motion prompt, seed, and sampling settings. It refuses to run without a trained checkpoint or a valid source image. The shared sampler keeps the clean conditioning image fixed during sampling and preserves it exactly as frame zero. This does not guarantee that the subject remains consistent in later frames. Inspect the clip for temporal consistency, subject stability, and flicker; a successful export is not proof of cinematic quality.

## Run the inference API

```bash
RIKSDO_CHECKPOINT=checkpoints/riksdo-image.pt \
RIKSDO_VIDEO_CHECKPOINT=checkpoints/riksdo-video.pt \
uvicorn serve:app --host 0.0.0.0 --port 8000
```

- `GET /health` reports whether each checkpoint is loaded.
- `POST /v1/images/generations` accepts `{"prompt":"a red bicycle in a quiet garden","steps":50,"seed":42}`.
- `POST /v1/videos/generations` accepts `{"prompt":"the subject slowly turns toward the camera","image_base64":"...","steps":50,"fps":8,"seed":42}`. The image must be base64-encoded PNG or JPEG data (a data-URL prefix is also accepted).

Image responses contain `image_base64`; video responses contain `video_base64` for an MP4. If the relevant trained checkpoint is absent, the API returns HTTP 503 rather than fabricating output. Video encoding requires the FFmpeg support installed by `imageio[ffmpeg]`.

## Compute and roadmap

CPU is suitable for code checks and tiny experiments only. Training beyond toy experiments requires GPU memory, time, and a curated, licensed dataset. A free CPU web-service instance is not suitable for high-quality image or video training/inference.

Next steps: curate and validate a sufficiently large dataset, train small checkpoints, inspect held-out prompt grids, improve text conditioning and resolution, and evaluate temporal consistency. Do not describe a model as trained until a checkpoint and evaluation results exist.
