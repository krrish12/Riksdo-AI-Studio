# RIKSDO model research runtime

This directory contains an original, randomly initialized, compact text-conditioned diffusion model. It does not download pretrained weights, use Hugging Face, or call a hosted image-generation API.

## What it is (and is not)

- The architecture and weights are initialized locally from random values.
- Training learns from image/caption pairs supplied by the project owner.
- The starter configuration generates 64x64 research images. It is not a cinematic production model.
- There is no pretrained text encoder: prompts are encoded as UTF-8 bytes.
- Video generation is not implemented yet. A genuine video model needs a temporal architecture and a substantial video dataset; the API must not claim to generate video until that model is trained and evaluated.

## Dataset

Create:
```
data/
  images/
    scene_001.jpg
  captions/
    scene_001.txt
```
Use only images you own or have permission to use. Each caption file should describe its matching image. Start with a small curated dataset for a smoke test; meaningful quality requires a much larger, diverse, consistently captioned dataset.

## Train from random initialization

Install dependencies in a Python environment with a compatible PyTorch build:
```bash
pip install -r requirements.txt
python train.py --data data --epochs 10 --batch-size 8 --size 64
```
The first training run starts from random weights. Checkpoints are saved to `checkpoints/riksdo-image.pt`.

## Run API

```bash
RIKSDO_CHECKPOINT=checkpoints/riksdo-image.pt uvicorn serve:app --host 0.0.0.0 --port 8000
```
- `GET /health`
- `POST /v1/images/generations` with JSON `{"prompt":"a red bicycle in a quiet garden","steps":50,"seed":42}`

The image response contains `image_base64`. If no trained checkpoint exists, generation returns HTTP 503 instead of pretending an image was generated.

## Compute and roadmap

CPU is suitable only for code checks and tiny experiments. Training at useful scale needs GPU memory, time, and a carefully curated licensed dataset. Do not put private keys in this folder or in the Android app.

Next research milestones: improve resolution and text conditioning, build validation metrics and sample grids, then design and train a separate temporal video model from scratch.
