"""Shared image-conditioned temporal diffusion sampler.

The conditioning frame is clamped to its correctly noised value at each
reverse-diffusion step and restored exactly at the end. This prevents the
source frame from drifting during inference; it does not guarantee identity
preservation in later frames.
"""
import torch


@torch.inference_mode()
def sample_video(model, alpha_bar, tokens, source_frame, frames, steps, seed, device):
    if source_frame.ndim != 5 or source_frame.shape[2] != 1:
        raise ValueError("source_frame must have shape [B, C, 1, H, W]")
    if frames < 2 or steps < 2 or steps > model.max_steps:
        raise ValueError("frames must be >=2 and steps must be in [2, max_steps]")

    batch, channels, _, height, width = source_frame.shape
    generator = torch.Generator(device=device).manual_seed(seed)
    clip = torch.randn(
        (batch, channels, frames, height, width),
        generator=generator, device=device,
    )
    source_noise = torch.randn(
        source_frame.shape, generator=generator, device=device
    )
    schedule = torch.linspace(
        model.max_steps - 1, 0, steps, device=device
    ).long()

    for index, value in enumerate(schedule):
        timestep = int(value.item())
        alpha = alpha_bar[timestep]
        # Keep the known first frame on the same forward-noise trajectory.
        clip[:, :, :1] = (
            alpha.sqrt() * source_frame
            + (1 - alpha).sqrt() * source_noise
        )
        timestep_tensor = torch.full(
            (batch,), timestep, dtype=torch.long, device=device
        )
        predicted_noise = model(clip, timestep_tensor, tokens, source_frame)
        clean = (
            (clip - (1 - alpha).sqrt() * predicted_noise) / alpha.sqrt()
        ).clamp(-1, 1)

        if index + 1 < len(schedule):
            previous = int(schedule[index + 1].item())
            previous_alpha = alpha_bar[previous]
            clip = (
                previous_alpha.sqrt() * clean
                + (1 - previous_alpha).sqrt() * predicted_noise
            )
        else:
            clip = clean

    # Exact source-frame preservation in the exported first frame.
    clip[:, :, :1] = source_frame
    return clip
