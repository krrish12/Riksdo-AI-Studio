# RIKSDO model research runtime

RIKSDO is a from-scratch research project. Image and temporal-video networks start with random weights. The project does not download pretrained weights, use Hugging Face, or call hosted image/video generation APIs.

## Model components

- `riksdo_model.py`: byte-level text-conditioned image diffusion denoiser.
- `train.py`: image/caption training loop from random initialization.
- `video_model.py`: spatial-temporal 3D-convolution diffusion denoiser conditioned on a source frame and caption.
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

## Train the image model from scratch

```bash
pip install -r requirements.txt
python train.py --data data --epochs 10 --batch-size 8 --size 64
```

Initial weights are random. Checkpoints are saved to `checkpoints/riksdo-image.pt`.

## Train the temporal video model from scratch

```bash
python train_video.py --data data --epochs 10 --batch-size 1 --size 64 --frames 8
```

The first frame conditions the generated clip. The model learns temporal denoising from paired video/caption examples. The starter configuration is not yet a cinematic video generator.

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

Next steps: validate the dataset, train small checkpoints on a permitted dataset, add sample grids and held-out validation, improve text conditioning and resolution, and evaluate temporal consistency. Do not describe a model as trained until a checkpoint and evaluation results exist.
