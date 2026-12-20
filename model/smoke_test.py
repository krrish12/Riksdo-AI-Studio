"""Small CPU forward-pass checks for RIKSDO image and temporal networks."""
import torch

from riksdo_model import RiksdoDiffusion, encode_prompt, cosine_schedule
from video_model import RiksdoVideoDiffusion
from video_sampling import sample_video
from audit_video_dataset import motion_score


def main():
    torch.manual_seed(7)
    tokens = encode_prompt("cinematic Indian coastline at sunrise").unsqueeze(0)
    timestep = torch.tensor([10], dtype=torch.long)

    image_model = RiksdoDiffusion(width=32, text_dim=64, max_steps=100)
    image = torch.randn(1, 3, 32, 32)
    image_prediction = image_model(image, timestep, tokens)
    assert image_prediction.shape == image.shape, image_prediction.shape
    assert torch.isfinite(image_prediction).all(), "Image model returned non-finite values"

    video_model = RiksdoVideoDiffusion(width=32, text_dim=64, max_steps=100)
    clip = torch.randn(1, 3, 2, 32, 32)
    first_frame = clip[:, :, :1]
    video_prediction = video_model(clip, timestep, tokens, first_frame)
    assert video_prediction.shape == clip.shape, video_prediction.shape
    assert torch.isfinite(video_prediction).all(), "Video model returned non-finite values"

    # The sampler must preserve the conditioning image exactly as frame zero.
    alpha_bar = torch.cumprod(1 - cosine_schedule(100, "cpu"), dim=0)
    source = torch.randn(1, 3, 1, 32, 32).clamp(-1, 1)
    sampled = sample_video(
        video_model, alpha_bar, tokens, source,
        frames=2, steps=5, seed=9, device="cpu",
    )
    assert sampled.shape == (1, 3, 2, 32, 32), sampled.shape
    assert torch.equal(sampled[:, :, :1], source), "Sampler changed the source frame"
    assert torch.isfinite(sampled).all(), "Video sampler returned non-finite values"

    # Dataset audit should distinguish a still clip from visible frame changes.
    still = torch.zeros(3, 16, 16).numpy()
    changed = torch.full((3, 16, 16), 255.0).numpy()
    assert motion_score([still, still]) == 0.0
    assert motion_score([still, changed]) > 0.0

    schedule = cosine_schedule(100, "cpu")
    assert schedule.shape == (100,)
    assert torch.isfinite(schedule).all()
    assert torch.all(schedule > 0) and torch.all(schedule < 1)
    print("RIKSDO image/video forward-pass smoke tests passed (CPU, random weights).")


if __name__ == "__main__":
    main()
