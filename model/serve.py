"""Inference API for trained RIKSDO checkpoints; refuses generation if untrained."""
import os
import io
import logging
import time
import base64
import threading
import uuid
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import imageio.v3 as iio
import tempfile
try:
    import cv2
except ImportError:
    cv2 = None
import numpy as np
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field
from PIL import Image
import torch

from riksdo_model import RiksdoDiffusion, encode_prompt, cosine_schedule
from video_model import RiksdoVideoDiffusion
from video_sampling import sample_video
from motion_models import RiksdoMotionFlow, RiksdoCameraMotion, RiksdoFrameSmooth

logging.basicConfig(level=os.getenv("LOG_LEVEL", "INFO").upper(), format="%(asctime)s %(levelname)s %(name)s %(message)s")
logger = logging.getLogger("riksdo.inference")

app = FastAPI(title="RIKSDO Model API", version="0.2.0")
device = "cuda" if torch.cuda.is_available() else "cpu"
image_model = None
video_model = None
image_abar = None
video_abar = None
motion_flow_model = None
camera_motion_model = None
frame_smooth_model = None
image_size = 64
video_size = 64
video_frames = 8
output_frames = int(os.getenv("RIKSDO_OUTPUT_FRAMES", "24"))
output_size = int(os.getenv("RIKSDO_OUTPUT_SIZE", "256"))
# CPU-only Render instances need a practical default; 12 steps matches the
# previously exercised video-job setting while allowing server-side tuning.
text_video_steps = max(5, min(50, int(os.getenv("RIKSDO_TEXT_VIDEO_STEPS", "12"))))

# One CPU-heavy video job at a time keeps the free instance from being overloaded.
video_executor = ThreadPoolExecutor(max_workers=1, thread_name_prefix="riksdo-video")
video_jobs = {}
video_jobs_lock = threading.Lock()


class ImageRequest(BaseModel):
    prompt: str = Field(min_length=3, max_length=1000)
    steps: int = Field(default=5, ge=3, le=20)
    seed: int = Field(default=42, ge=0, le=2147483647)


class VideoRequest(BaseModel):
    prompt: str = Field(min_length=3, max_length=1000)
    image_base64: str = Field(min_length=32)
    steps: int = Field(default=50, ge=5, le=250)
    fps: int = Field(default=8, ge=2, le=24)
    seed: int = Field(default=42, ge=0, le=2147483647)
    aspect_ratio: str = Field(default="16:9", pattern="^(16:9|9:16|1:1)$")


class TextToVideoRequest(BaseModel):
    prompt: str = Field(min_length=3, max_length=1000)
    duration_seconds: int = Field(default=5, ge=3, le=12)
    aspect_ratio: str = Field(default="16:9", pattern="^(16:9|9:16|1:1)$")


def _load_checkpoint(path, model_class):
    if not Path(path).exists():
        return None, None
    checkpoint = torch.load(path, map_location=device, weights_only=True)
    model = model_class().to(device)
    model.load_state_dict(checkpoint["model"])
    model.eval()
    betas = cosine_schedule(model.max_steps, device)
    alpha_bar = torch.cumprod(1 - betas, dim=0)
    return (model, alpha_bar), checkpoint


@app.on_event("startup")
def load_models():
    global image_model, video_model, image_abar, video_abar
    global motion_flow_model, camera_motion_model, frame_smooth_model
    global image_size, video_size, video_frames

    image_result, image_checkpoint = _load_checkpoint(
        os.getenv("RIKSDO_CHECKPOINT", "checkpoints/riksdo-image.pt"),
        RiksdoDiffusion,
    )
    if image_result:
        image_model, image_abar = image_result
        image_size = int(image_checkpoint.get("size", 64))

    video_result, video_checkpoint = _load_checkpoint(
        os.getenv("RIKSDO_VIDEO_CHECKPOINT", "checkpoints/riksdo-video.pt"),
        RiksdoVideoDiffusion,
    )
    if video_result:
        video_model, video_abar = video_result
        video_size = int(video_checkpoint.get("size", 64))
        video_frames = int(video_checkpoint.get("frames", 8))
    motion_specs = (
        ("flow", "RIKSDO_FLOW_CHECKPOINT", "checkpoints/riksdo-flow.pt", RiksdoMotionFlow),
        ("camera", "RIKSDO_CAMERA_CHECKPOINT", "checkpoints/riksdo-camera.pt", RiksdoCameraMotion),
        ("smooth", "RIKSDO_SMOOTH_CHECKPOINT", "checkpoints/riksdo-smooth.pt", RiksdoFrameSmooth),
    )
    motion_models = {}
    for name, env_name, default_path, model_class in motion_specs:
        path = os.getenv(env_name, default_path)
        try:
            if not Path(path).exists():
                logger.warning("Optional motion checkpoint missing name=%s path=%s", name, path)
                continue
            checkpoint = torch.load(path, map_location=device, weights_only=True)
            model = model_class().to(device)
            model.load_state_dict(checkpoint["model"])
            model.eval()
            motion_models[name] = model
            logger.info("Motion checkpoint loaded name=%s path=%s epoch=%s val_loss=%s", name, path, checkpoint.get("epoch"), checkpoint.get("val_loss"))
        except Exception:
            logger.exception("Optional motion checkpoint failed to load name=%s path=%s", name, path)
    motion_flow_model = motion_models.get("flow")
    camera_motion_model = motion_models.get("camera")
    frame_smooth_model = motion_models.get("smooth")
    logger.info("Model startup complete device=%s image_loaded=%s video_loaded=%s flow_loaded=%s camera_loaded=%s smooth_loaded=%s video_size=%s video_frames=%s", device, image_model is not None, video_model is not None, motion_flow_model is not None, camera_motion_model is not None, frame_smooth_model is not None, video_size, video_frames)
    logger.info("Text-to-video inference configuration video_steps=%s output_frames=%s output_size=%s", text_video_steps, output_frames, output_size)


@app.get("/health")
def health():
    return {
        "status": "ok",
        "device": device,
        "image_model_loaded": image_model is not None,
        "image_resolution": image_size,
        "video_model_loaded": video_model is not None,
        "video_resolution": video_size,
        "video_frames": video_frames,
        "output_frames": output_frames,
        "output_size": output_size,
        "motion_flow_loaded": motion_flow_model is not None,
        "camera_motion_loaded": camera_motion_model is not None,
        "frame_smooth_loaded": frame_smooth_model is not None,
    }


@app.post("/v1/images/generations")
@torch.inference_mode()
def generate_image(req: ImageRequest):
    if image_model is None:
        raise HTTPException(
            503,
            "RIKSDO image checkpoint is not trained or mounted. Train first; no fake output is returned.",
        )
    generator = torch.Generator(device=device).manual_seed(req.seed)
    sample = torch.randn(
        (1, 3, image_size, image_size), generator=generator, device=device
    )
    tokens = encode_prompt(req.prompt).unsqueeze(0).to(device)
    schedule = torch.linspace(
        image_model.max_steps - 1, 0, req.steps, device=device
    ).long()

    for index, timestep_value in enumerate(schedule):
        timestep = int(timestep_value.item())
        timestep_tensor = torch.tensor([timestep], device=device)
        predicted_noise = image_model(sample, timestep_tensor, tokens)
        current_alpha = image_abar[timestep]
        predicted_clean = (
            (sample - torch.sqrt(1 - current_alpha) * predicted_noise)
            / torch.sqrt(current_alpha)
        ).clamp(-1, 1)
        if index + 1 < len(schedule):
            previous_timestep = int(schedule[index + 1].item())
            previous_alpha = image_abar[previous_timestep]
            sample = (
                torch.sqrt(previous_alpha) * predicted_clean
                + torch.sqrt(1 - previous_alpha) * predicted_noise
            )
        else:
            sample = predicted_clean

    pixels = (
        (sample[0].permute(1, 2, 0).cpu() + 1) * 127.5
    ).clamp(0, 255).byte().numpy()
    buffer = io.BytesIO()
    Image.fromarray(pixels).save(buffer, format="PNG")
    return {
        "model": "RIKSDO-from-scratch",
        "image_base64": base64.b64encode(buffer.getvalue()).decode("ascii"),
        "width": image_size,
        "height": image_size,
    }


@app.post("/v1/videos/generations")
def generate_video(req: VideoRequest):
    # Backward-compatible synchronous endpoint; the Android app uses /jobs below.
    return _generate_video_result(req)


@torch.inference_mode()
def _generate_video_result(req: VideoRequest, duration_seconds: int | None = None):
    if video_model is None:
        raise HTTPException(
            503,
            "RIKSDO video checkpoint is not trained or mounted. Train model/train_video.py first.",
        )

    encoded = req.image_base64.split(",", 1)[-1]
    try:
        image_bytes = base64.b64decode(encoded, validate=True)
        with Image.open(io.BytesIO(image_bytes)) as source:
            source = source.convert("RGB")
            # The current checkpoint is square; letterbox instead of cropping away
            # the user's image when conditioning the model.
            source.thumbnail((video_size, video_size), Image.Resampling.LANCZOS)
            canvas = Image.new("RGB", (video_size, video_size), (0, 0, 0))
            canvas.paste(source, ((video_size - source.width) // 2, (video_size - source.height) // 2))
            source_array = np.asarray(canvas, dtype=np.float32) / 127.5 - 1.0
    except Exception as exc:
        raise HTTPException(400, "image_base64 must contain a valid image") from exc

    source_tensor = (
        torch.from_numpy(source_array)
        .permute(2, 0, 1)
        .unsqueeze(0)
        .unsqueeze(2)
        .to(device)
    )
    tokens = encode_prompt(req.prompt).unsqueeze(0).to(device)
    sample = sample_video(
        video_model, video_abar, tokens, source_tensor,
        video_frames, req.steps, req.seed, device,
    )

    frames = (
        (sample[0].permute(1, 2, 3, 0).cpu().numpy() + 1) * 127.5
    ).clip(0, 255).astype(np.uint8)
    frames = _apply_motion_components(frames)
    target_frames = max(output_frames, req.fps * duration_seconds) if duration_seconds else output_frames
    frames = _prepare_export_frames(frames, req.aspect_ratio, target_frames, output_size)
    output_bytes = None
    try:
        # OpenCV handles frame conversion and MP4 writing. Keep imageio as a
        # fallback because some minimal OpenCV builds lack an MP4 writer.
        if cv2 is not None:
            height, width = frames.shape[1], frames.shape[2]
            with tempfile.TemporaryDirectory() as temp_dir:
                video_path = str(Path(temp_dir) / "riksdo-output.mp4")
                writer = cv2.VideoWriter(
                    video_path, cv2.VideoWriter_fourcc(*"mp4v"),
                    float(req.fps), (width, height),
                )
                if writer.isOpened():
                    try:
                        for frame in frames:
                            writer.write(cv2.cvtColor(frame, cv2.COLOR_RGB2BGR))
                    finally:
                        writer.release()
                    candidate = Path(video_path).read_bytes()
                    # A non-empty MP4 is not enough: verify the container can be
                    # reopened and that all expected frames are actually readable.
                    capture = cv2.VideoCapture(video_path)
                    decoded = 0
                    if capture.isOpened():
                        while True:
                            ok, _ = capture.read()
                            if not ok:
                                break
                            decoded += 1
                    capture.release()
                    if candidate and decoded >= len(frames):
                        output_bytes = candidate
                    else:
                        logger.error("OpenCV MP4 validation failed bytes=%s decoded_frames=%s expected_frames=%s", len(candidate), decoded, len(frames))
        if output_bytes is None:
            output = io.BytesIO()
            iio.imwrite(output, frames, extension=".mp4", fps=req.fps, codec="libx264")
            output_bytes = output.getvalue()
            if not output_bytes or len(output_bytes) < 2048:
                raise RuntimeError("Encoder returned an empty or suspiciously small MP4")
    except Exception as exc:
        logger.exception("Video encoding failed")
        raise HTTPException(
            500, "Video encoding failed; verify OpenCV or imageio ffmpeg support."
        ) from exc

    return {
        "model": "RIKSDO-temporal-from-scratch",
        "video_base64": base64.b64encode(output_bytes).decode("ascii"),
        "width": int(frames.shape[2]),
        "height": int(frames.shape[1]),
        "frames": len(frames),
        "fps": req.fps,
        "duration_seconds": round(len(frames) / req.fps, 2),
    }


def _prepare_export_frames(frames: np.ndarray, aspect_ratio: str, target_frames: int, target_size: int) -> np.ndarray:
    """Interpolate the checkpoint's short clip and upscale it for practical playback.

    This is temporal interpolation and spatial upscaling, not new learned detail.
    The learned model still predicts its native low-resolution frame sequence.
    """
    if target_frames < len(frames):
        target_frames = len(frames)
    source_positions = np.linspace(0, len(frames) - 1, target_frames)
    interpolated = []
    for position in source_positions:
        left = int(np.floor(position))
        right = min(left + 1, len(frames) - 1)
        weight = float(position - left)
        frame = (1.0 - weight) * frames[left].astype(np.float32) + weight * frames[right].astype(np.float32)
        interpolated.append(np.clip(frame, 0, 255).astype(np.uint8))

    ratios = {"16:9": (16, 9), "9:16": (9, 16), "1:1": (1, 1)}
    ratio_w, ratio_h = ratios.get(aspect_ratio, (16, 9))
    canvas_w = target_size if ratio_w >= ratio_h else max(2, int(target_size * ratio_w / ratio_h))
    canvas_h = target_size if ratio_h >= ratio_w else max(2, int(target_size * ratio_h / ratio_w))
    if canvas_w % 2: canvas_w -= 1
    if canvas_h % 2: canvas_h -= 1

    exported = []
    for frame in interpolated:
        image = Image.fromarray(frame, mode="RGB")
        image.thumbnail((canvas_w, canvas_h), Image.Resampling.LANCZOS)
        canvas = Image.new("RGB", (canvas_w, canvas_h), (0, 0, 0))
        canvas.paste(image, ((canvas_w - image.width) // 2, (canvas_h - image.height) // 2))
        exported.append(np.asarray(canvas, dtype=np.uint8))
    logger.info("Video export prepared source_frames=%s output_frames=%s output_size=%sx%s aspect_ratio=%s", len(frames), len(exported), canvas_w, canvas_h, aspect_ratio)
    return np.stack(exported, axis=0)


@torch.inference_mode()
def _apply_motion_components(frames: np.ndarray) -> np.ndarray:
    """Apply conservative learned motion refinements; absent models are skipped."""
    if not any((motion_flow_model, camera_motion_model, frame_smooth_model)):
        return frames
    output = frames.astype(np.float32).copy()
    height, width = output.shape[1], output.shape[2]
    for index in range(1, len(output)):
        previous = torch.from_numpy(output[index - 1] / 127.5 - 1.0).permute(2, 0, 1).unsqueeze(0).to(device)
        current = torch.from_numpy(output[index] / 127.5 - 1.0).permute(2, 0, 1).unsqueeze(0).to(device)
        pair = torch.cat((previous, current), dim=1)
        if motion_flow_model is not None:
            predicted_flow = motion_flow_model(pair)[0].permute(1, 2, 0).cpu().numpy()
            # Training targets are normalized by image size. Apply a small
            # fraction to avoid unstable large displacements from a tiny model.
            yy, xx = np.mgrid[0:height, 0:width].astype(np.float32)
            map_x = xx - np.clip(predicted_flow[:, :, 0] * width * 0.15, -2.0, 2.0)
            map_y = yy - np.clip(predicted_flow[:, :, 1] * height * 0.15, -2.0, 2.0)
            if cv2 is not None:
                warped = cv2.remap(output[index].astype(np.uint8), map_x, map_y, cv2.INTER_LINEAR, borderMode=cv2.BORDER_REFLECT)
                output[index] = warped.astype(np.float32)
        if camera_motion_model is not None and cv2 is not None:
            params = camera_motion_model(pair)[0].cpu().numpy()
            tx = float(np.clip(params[0] * width * 0.10, -2.0, 2.0))
            ty = float(np.clip(params[1] * height * 0.10, -2.0, 2.0))
            angle = float(np.clip(params[2] * 0.10, -0.025, 0.025))
            scale = float(np.exp(np.clip(params[3] * 0.10, -0.02, 0.02)))
            matrix = cv2.getRotationMatrix2D((width / 2.0, height / 2.0), angle * 57.2958, scale)
            matrix[0, 2] += tx
            matrix[1, 2] += ty
            output[index] = cv2.warpAffine(output[index].astype(np.uint8), matrix, (width, height), flags=cv2.INTER_LINEAR, borderMode=cv2.BORDER_REFLECT).astype(np.float32)
    if frame_smooth_model is not None and len(output) >= 3:
        refined = output.copy()
        for index in range(1, len(output) - 1):
            left = torch.from_numpy(output[index - 1] / 127.5 - 1.0).permute(2, 0, 1).unsqueeze(0).to(device)
            right = torch.from_numpy(output[index + 1] / 127.5 - 1.0).permute(2, 0, 1).unsqueeze(0).to(device)
            predicted = frame_smooth_model(torch.cat((left, right), dim=1))[0].permute(1, 2, 0).cpu().numpy()
            predicted = (predicted + 1.0) * 127.5
            refined[index] = 0.85 * output[index] + 0.15 * predicted
        output = refined
    logger.info("Motion refinement applied flow=%s camera=%s smooth=%s frames=%s", motion_flow_model is not None, camera_motion_model is not None, frame_smooth_model is not None, len(output))
    return np.clip(output, 0, 255).astype(np.uint8)



def _run_video_job(job_id: str, req: VideoRequest):
    started = time.monotonic()
    logger.info("Video job started job_id=%s steps=%s fps=%s", job_id, req.steps, req.fps)
    with video_jobs_lock:
        video_jobs[job_id]["status"] = "running"
    try:
        result = _generate_video_result(req)
        with video_jobs_lock:
            video_jobs[job_id]["result"] = result
            video_jobs[job_id]["status"] = "completed"
        logger.info("Video job completed job_id=%s duration_seconds=%.2f output_bytes=%s", job_id, time.monotonic() - started, len(base64.b64decode(result["video_base64"])))
    except Exception as exc:
        logger.exception("Video job failed job_id=%s duration_seconds=%.2f", job_id, time.monotonic() - started)
        with video_jobs_lock:
            video_jobs[job_id]["error"] = str(exc)[:500]
            video_jobs[job_id]["status"] = "failed"


def _run_text_video_job(job_id: str, req: TextToVideoRequest):
    started = time.monotonic()
    logger.info("Text-to-video job started job_id=%s duration=%s aspect_ratio=%s",
                job_id, req.duration_seconds, req.aspect_ratio)
    with video_jobs_lock:
        video_jobs[job_id]["status"] = "running"
        video_jobs[job_id]["stage"] = "image_generation"
    try:
        # Stage 1: generate a first frame from the user's text using RIKSDO's
        # separately trained image diffusion checkpoint.
        image_result = generate_image(ImageRequest(prompt=req.prompt, steps=5, seed=42))
        image_base64 = image_result["image_base64"]
        logger.info("Text-to-video first frame generated job_id=%s width=%s height=%s",
                    job_id, image_result["width"], image_result["height"])

        # Stage 2: pass that generated frame and the same text prompt to the
        # existing image-conditioned temporal video model.
        with video_jobs_lock:
            video_jobs[job_id]["stage"] = "video_generation"
        logger.info("Text-to-video temporal generation started job_id=%s steps=%s", job_id, text_video_steps)
        video_request = VideoRequest(
            prompt=req.prompt,
            image_base64=image_base64,
            steps=text_video_steps,
            fps=8,
            seed=42,
            aspect_ratio=req.aspect_ratio,
        )
        result = _generate_video_result(video_request, duration_seconds=req.duration_seconds)
        logger.info("Text-to-video temporal generation finished job_id=%s frames=%s size=%sx%s", job_id, result.get("frames"), result.get("width"), result.get("height"))
        result["pipeline"] = ["RIKSDO-text-to-image", "RIKSDO-image-conditioned-video"]
        with video_jobs_lock:
            video_jobs[job_id]["result"] = result
            video_jobs[job_id]["status"] = "completed"
            video_jobs[job_id]["stage"] = "completed"
        logger.info("Text-to-video job completed job_id=%s duration_seconds=%.2f",
                    job_id, time.monotonic() - started)
    except Exception as exc:
        logger.exception("Text-to-video job failed job_id=%s duration_seconds=%.2f",
                         job_id, time.monotonic() - started)
        with video_jobs_lock:
            video_jobs[job_id]["error"] = str(exc)[:500]
            video_jobs[job_id]["status"] = "failed"
            video_jobs[job_id]["stage"] = "failed"


@app.post("/v1/videos/text/jobs", status_code=202)
def submit_text_video_job(req: TextToVideoRequest):
    if image_model is None:
        raise HTTPException(
            503,
            "RIKSDO text-to-image checkpoint is not trained or mounted. "
            "The text-to-video pipeline needs it to create the first frame.",
        )
    if video_model is None:
        raise HTTPException(
            503,
            "RIKSDO video checkpoint is not trained or mounted. "
            "The text-to-video pipeline needs it to animate the generated first frame.",
        )
    with video_jobs_lock:
        active = sum(1 for job in video_jobs.values()
                     if job["status"] in ("queued", "running"))
        if active >= 2:
            raise HTTPException(429, "RIKSDO is busy. Wait for the current video job to finish.")
        job_id = uuid.uuid4().hex
        video_jobs[job_id] = {
            "status": "queued", "stage": "queued", "result": None, "error": None
        }
    try:
        logger.info("Text-to-video job queued job_id=%s active_jobs=%s", job_id, active + 1)
        video_executor.submit(_run_text_video_job, job_id, req)
    except Exception:
        with video_jobs_lock:
            video_jobs.pop(job_id, None)
        raise HTTPException(503, "Could not queue the text-to-video generation job.")
    return {"job_id": job_id, "status": "queued", "stage": "queued"}


@app.post("/v1/videos/jobs", status_code=202)
def submit_video_job(req: VideoRequest):
    if video_model is None:
        raise HTTPException(
            503,
            "RIKSDO video checkpoint is not trained or mounted. Train model/train_video.py first.",
        )
    with video_jobs_lock:
        active = sum(1 for job in video_jobs.values()
                     if job["status"] in ("queued", "running"))
        if active >= 2:
            raise HTTPException(429, "RIKSDO is busy. Wait for the current video job to finish.")
        job_id = uuid.uuid4().hex
        video_jobs[job_id] = {"status": "queued", "result": None, "error": None}
    try:
        logger.info("Video job queued job_id=%s active_jobs=%s", job_id, active + 1)
        video_executor.submit(_run_video_job, job_id, req)
    except Exception:
        with video_jobs_lock:
            video_jobs.pop(job_id, None)
        raise HTTPException(503, "Could not queue the video generation job.")
    return {"job_id": job_id, "status": "queued"}


@app.get("/v1/videos/jobs/{job_id}")
def get_video_job(job_id: str):
    with video_jobs_lock:
        job = video_jobs.get(job_id)
        if job is None:
            raise HTTPException(404, "Video job was not found. It may have expired after a service restart.")
        logger.info("Video job status requested job_id=%s status=%s", job_id, job["status"])
        return {"job_id": job_id, "status": job["status"], "stage": job.get("stage", job["status"]), "error": job["error"]}


@app.get("/v1/videos/jobs/{job_id}/result")
def get_video_job_result(job_id: str):
    with video_jobs_lock:
        job = video_jobs.get(job_id)
        if job is None:
            raise HTTPException(404, "Video job was not found. It may have expired after a service restart.")
        if job["status"] == "failed":
            raise HTTPException(500, job["error"] or "Video generation failed.")
        if job["status"] != "completed" or job["result"] is None:
            raise HTTPException(409, "Video generation is not complete yet.")
        return job["result"]
