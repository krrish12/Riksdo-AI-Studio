"""Small CPU forward-pass checks for RIKSDO image and temporal networks."""
import torch

from riksdo_model import RiksdoDiffusion, encode_prompt, cosine_schedule
from video_model import RiksdoVideoDiffusion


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

    schedule = cosine_schedule(100, "cpu")
    assert schedule.shape == (100,)
    assert torch.isfinite(schedule).all()
    assert torch.all(schedule > 0) and torch.all(schedule < 1)
    print("RIKSDO image/video forward-pass smoke tests passed (CPU, random weights).")


if __name__ == "__main__":
    main()
