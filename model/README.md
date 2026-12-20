# RIKSDO model research runtime

RIKSDO is being developed as a from-scratch research project. Its image and temporal-video networks are initialized randomly; this repository does not download pretrained weights, use Hugging Face, or call a hosted image-generation API.

## Model components

- `riksdo_model.py`: byte-level text-conditioned image diffusion denoiser.
- `train.py`: image/caption training loop from random initialization.
- `video_model.py`: spatial-temporal 3D-convolution diffusion denoiser, conditioned on a clip's first frame and its caption.
- `train_video.py`: trains the temporal model from video/caption pairs.
- `serve.py`: image inference API. It refuses generation until an image checkpoint is trained and mounted. Video inference remains disabled until a trained temporal checkpoint and validated sampler are integrated.

These are original starter architectures, not production-quality cinematic models. The image starter targets 64x64 research images. The video starter targets short low-resolution clips. Quality depends on dataset scale, caption quality, compute, and evaluation.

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

Image captions should describe the scene, subjects, composition, lighting, and style. Video captions should additionally describe visible motion and camera movement. Avoid private or sensitive footage.

## Train the image model from scratch

```bash
pip install -r requirements.txt
python train.py --data data --epochs 10 --batch-size 8 --size 64
```

The initial weights are random. Checkpoints are saved to `checkpoints/riksdo-image.pt`.

## Train the temporal video model from scratch

```bash
python train_video.py --data data --epochs 10 --batch-size 1 --size 64 --frames 8
```

The first frame is supplied as a conditioning signal; the network learns temporal denoising over the sampled clip. The starter configuration is deliberately small and is not a cinematic video generator.

## Run image inference API

```bash
RIKSDO_CHECKPOINT=checkpoints/riksdo-image.pt uvicorn serve:app --host 0.0.0.0 --port 8000
```

- `GET /health`
- `POST /v1/images/generations` with JSON `{"prompt":"a red bicycle in a quiet garden","steps":50,"seed":42}`

The response contains `image_base64`. If no trained image checkpoint exists, generation returns HTTP 503. Video generation returns HTTP 501 until temporal checkpoint loading, safe image conditioning, and video encoding are implemented and tested.

## Compute and roadmap

CPU is suitable for code checks and tiny experiments only. Training beyond toy experiments requires GPU memory, time, and a carefully curated, licensed dataset. A normal free CPU web-service instance is not suitable for high-quality image or video training/inference.

Next steps: validate dataset ingestion, train small checkpoints on a permitted dataset, add sample grids and held-out validation, improve prompt conditioning and resolution, then implement and evaluate the temporal inference sampler before enabling video generation. No model should be described as trained until an actual checkpoint and evaluation results exist.
