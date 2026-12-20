"""Original RIKSDO temporal diffusion network; initialized entirely from random weights."""
import torch
from torch import nn
import torch.nn.functional as F
from riksdo_model import VOCAB

class VideoResBlock(nn.Module):
    def __init__(self, channels: int, cond_dim: int):
        super().__init__()
        self.norm1 = nn.GroupNorm(8, channels)
        self.conv1 = nn.Conv3d(channels, channels, 3, padding=1)
        self.norm2 = nn.GroupNorm(8, channels)
        self.conv2 = nn.Conv3d(channels, channels, 3, padding=1)
        self.film = nn.Linear(cond_dim, channels * 2)

    def forward(self, x, cond):
        scale, shift = self.film(cond).chunk(2, dim=1)
        h = self.conv1(F.silu(self.norm1(x)))
        h = self.norm2(h)
        h = h * (1 + scale[:, :, None, None, None]) + shift[:, :, None, None, None]
        return x + 0.5 * self.conv2(F.silu(h))

class RiksdoVideoDiffusion(nn.Module):
    """Small spatial-temporal DDPM denoiser for short 64px clips.

    Input and output tensors use [batch, channels, frames, height, width].
    The first source frame is repeated as a conditioning stream; all parameters
    are randomly initialized and learned from paired video clips.
    """
    def __init__(self, width=32, text_dim=256, max_steps=1000):
        super().__init__()
        self.max_steps = max_steps
        self.token = nn.Embedding(VOCAB, text_dim, padding_idx=0)
        self.text = nn.Sequential(nn.Linear(text_dim, text_dim), nn.SiLU(), nn.Linear(text_dim, text_dim))
        self.time_steps = nn.Embedding(max_steps, text_dim)
        self.time = nn.Sequential(nn.Linear(text_dim, text_dim), nn.SiLU(), nn.Linear(text_dim, text_dim))
        self.input = nn.Conv3d(6, width, 3, padding=1)
        self.block1 = VideoResBlock(width, text_dim)
        self.down = nn.Conv3d(width, width * 2, (1, 4, 4), stride=(1, 2, 2), padding=(0, 1, 1))
        self.mid1 = VideoResBlock(width * 2, text_dim)
        self.mid2 = VideoResBlock(width * 2, text_dim)
        self.up = nn.Conv3d(width * 2, width, 3, padding=1)
        self.block2 = VideoResBlock(width, text_dim)
        self.output = nn.Sequential(nn.GroupNorm(8, width), nn.SiLU(), nn.Conv3d(width, 3, 3, padding=1))

    def forward(self, noisy_clip, timestep, tokens, source_frame):
        text = self.token(tokens)
        mask = tokens.ne(0).unsqueeze(-1)
        pooled = (text * mask).sum(1) / mask.sum(1).clamp_min(1)
        cond = self.text(pooled) + self.time(self.time_steps(timestep))
        source = source_frame.expand(-1, -1, noisy_clip.shape[2], -1, -1)
        h = self.block1(self.input(torch.cat([noisy_clip, source], dim=1)), cond)
        h = self.down(h)
        h = self.mid1(h, cond)
        h = self.mid2(h, cond)
        h = F.interpolate(h, size=(noisy_clip.shape[2], noisy_clip.shape[3], noisy_clip.shape[4]), mode="trilinear", align_corners=False)
        h = self.block2(self.up(h), cond)
        return self.output(h)
