"""Inference API for trained RIKSDO checkpoints; refuses generation if untrained."""
import os, io, base64
from pathlib import Path
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field
from PIL import Image
import torch
from riksdo_model import RiksdoDiffusion, encode_prompt, cosine_schedule

app=FastAPI(title="RIKSDO Model API",version="0.1.0")
device="cuda" if torch.cuda.is_available() else "cpu"
model=None; betas=alphas=abar=None; image_size=64
class ImageRequest(BaseModel):
    prompt:str=Field(min_length=3,max_length=1000)
    steps:int=Field(default=50,ge=5,le=250)
    seed:int=Field(default=42,ge=0,le=2147483647)

@app.on_event("startup")
def load_model():
    global model,betas,alphas,abar,image_size
    path=os.getenv("RIKSDO_CHECKPOINT","checkpoints/riksdo-image.pt")
    if not Path(path).exists(): return
    ckpt=torch.load(path,map_location=device,weights_only=True); image_size=int(ckpt.get("size",64))
    model=RiksdoDiffusion().to(device); model.load_state_dict(ckpt["model"]); model.eval()
    betas=cosine_schedule(model.max_steps,device); alphas=1-betas; abar=torch.cumprod(alphas,0)

@app.get("/health")
def health():
    return {"status":"ok","model_loaded":model is not None,"device":device,"resolution":image_size}

@app.post("/v1/images/generations")
@torch.inference_mode()
def generate(req:ImageRequest):
    if model is None: raise HTTPException(503,"RIKSDO checkpoint not trained or not mounted. Train first; no fake output is returned.")
    g=torch.Generator(device=device).manual_seed(req.seed)
    x=torch.randn((1,3,image_size,image_size),generator=g,device=device)
    tokens=encode_prompt(req.prompt).unsqueeze(0).to(device)
    schedule=torch.linspace(model.max_steps-1,0,req.steps,device=device).long()
    for i,tv in enumerate(schedule):
        t=int(tv.item()); ti=torch.tensor([t],device=device)
        eps=model(x,ti,tokens); at=abar[t]
        x0=((x-torch.sqrt(1-at)*eps)/torch.sqrt(at)).clamp(-1,1)
        if i+1<len(schedule):
            prev=int(schedule[i+1].item()); ap=abar[prev]
            x=torch.sqrt(ap)*x0+torch.sqrt(1-ap)*eps
        else: x=x0
    arr=((x[0].permute(1,2,0).cpu()+1)*127.5).clamp(0,255).byte().numpy()
    buf=io.BytesIO(); Image.fromarray(arr).save(buf,format="PNG")
    return {"model":"RIKSDO-from-scratch","image_base64":base64.b64encode(buf.getvalue()).decode(),"width":image_size,"height":image_size}

@app.post("/v1/videos/generations")
def generate_video():
    raise HTTPException(501,"The from-scratch temporal video model is not trained or available yet. Video generation is intentionally disabled.")
