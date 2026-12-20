"""RIKSDO research image model. All parameters are initialized from scratch."""
import math
import torch
from torch import nn
import torch.nn.functional as F

VOCAB = 257  # padding plus UTF-8 byte values

def encode_prompt(text, length=128):
    raw = list(text.encode("utf-8")[:length])
    return torch.tensor([b + 1 for b in raw] + [0] * (length-len(raw)), dtype=torch.long)

class ResBlock(nn.Module):
    def __init__(self, channels, cond_dim):
        super().__init__()
        self.n1=nn.GroupNorm(8,channels); self.c1=nn.Conv2d(channels,channels,3,padding=1)
        self.n2=nn.GroupNorm(8,channels); self.c2=nn.Conv2d(channels,channels,3,padding=1)
        self.film=nn.Linear(cond_dim,channels*2)
    def forward(self,x,cond):
        scale,shift=self.film(cond).chunk(2,dim=1)
        h=self.c1(F.silu(self.n1(x)))
        h=self.n2(h)*(1+scale[:,:,None,None])+shift[:,:,None,None]
        return x+self.c2(F.silu(h))*0.5

class RiksdoDiffusion(nn.Module):
    """Compact 64px conditional DDPM denoiser with a byte-level text encoder."""
    def __init__(self, width=64, text_dim=256, max_steps=1000):
        super().__init__(); self.max_steps=max_steps
        self.token=nn.Embedding(VOCAB,text_dim,padding_idx=0)
        self.text=nn.Sequential(nn.Linear(text_dim,text_dim),nn.SiLU(),nn.Linear(text_dim,text_dim))
        self.time=nn.Sequential(nn.Linear(text_dim,text_dim),nn.SiLU(),nn.Linear(text_dim,text_dim))
        self.time_steps=nn.Embedding(max_steps,text_dim)
        self.in_conv=nn.Conv2d(3,width,3,padding=1)
        self.down1=ResBlock(width,text_dim); self.downsample1=nn.Conv2d(width,width*2,4,2,1)
        self.mid1=ResBlock(width*2,text_dim); self.mid2=ResBlock(width*2,text_dim)
        self.upsample1=nn.ConvTranspose2d(width*2,width,4,2,1)
        self.out_block=ResBlock(width,text_dim); self.out=nn.Sequential(nn.GroupNorm(8,width),nn.SiLU(),nn.Conv2d(width,3,3,padding=1))
    def forward(self,x,t,tokens):
        emb=self.text(self.token(tokens).sum(1)/(tokens.ne(0).sum(1,keepdim=True).clamp_min(1)))
        cond=emb+self.time(self.time_steps(t))
        h=self.down1(self.in_conv(x),cond)
        h=self.downsample1(h); h=self.mid1(h,cond); h=self.mid2(h,cond)
        h=self.upsample1(h); h=self.out_block(h,cond)
        return self.out(h)

def cosine_schedule(steps, device):
    s=0.008
    x=torch.linspace(0,steps,steps+1,device=device)
    a=torch.cos(((x/steps+s)/(1+s))*math.pi/2)**2
    a=a/a[0]
    return (1-a[1:]/a[:-1]).clamp(1e-5,0.999)
