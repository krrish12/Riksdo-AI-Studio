"""RIKSDO motion components initialized from scratch."""
import torch
from torch import nn
class PairEncoder(nn.Module):
 def __init__(self,out_channels):
  super().__init__()
  self.net=nn.Sequential(nn.Conv2d(6,32,5,2,2),nn.SiLU(),nn.Conv2d(32,64,3,2,1),nn.SiLU(),nn.Conv2d(64,96,3,2,1),nn.SiLU(),nn.Conv2d(96,96,3,padding=1),nn.SiLU(),nn.ConvTranspose2d(96,64,4,2,1),nn.SiLU(),nn.ConvTranspose2d(64,32,4,2,1),nn.SiLU(),nn.ConvTranspose2d(32,out_channels,4,2,1))
 def forward(self,x): return self.net(x)
class RiksdoMotionFlow(PairEncoder):
 """Dense optical-flow predictor; output has normalized dx,dy channels."""
 def __init__(self): super().__init__(2)
class RiksdoCameraMotion(nn.Module):
 """Predicts global translation, rotation and log-scale from paired frames."""
 def __init__(self):
  super().__init__()
  self.net=nn.Sequential(nn.Conv2d(6,32,5,2,2),nn.SiLU(),nn.Conv2d(32,64,3,2,1),nn.SiLU(),nn.Conv2d(64,96,3,2,1),nn.SiLU(),nn.AdaptiveAvgPool2d(1),nn.Flatten(),nn.Linear(96,64),nn.SiLU(),nn.Linear(64,4))
 def forward(self,x): return self.net(x)
class RiksdoFrameSmooth(PairEncoder):
 """Predicts the middle frame from the two surrounding frames."""
 def __init__(self): super().__init__(3)
 def forward(self,x): return torch.tanh(super().forward(x))
