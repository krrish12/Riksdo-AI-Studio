"""Train RIKSDO from random initialization on image/caption pairs.

Dataset layout:
  data/images/example.jpg
  data/captions/example.txt
No pretrained weights or external model downloads are used.
"""
import argparse, random
from pathlib import Path
from PIL import Image
import torch
from torch.utils.data import Dataset, DataLoader
from torchvision import transforms
from riksdo_model import RiksdoDiffusion, encode_prompt, cosine_schedule

class CaptionImages(Dataset):
    def __init__(self, root, size):
        self.root=Path(root); self.images=sorted(p for p in (self.root/"images").glob("*") if p.suffix.lower() in {".jpg",".jpeg",".png",".webp"})
        self.transform=transforms.Compose([transforms.Resize(size),transforms.CenterCrop(size),transforms.ToTensor(),transforms.Normalize([.5]*3,[.5]*3)])
        if not self.images: raise RuntimeError(f"No images found in {self.root}/images")
    def __len__(self): return len(self.images)
    def __getitem__(self,i):
        p=self.images[i]; cp=self.root/"captions"/(p.stem+".txt")
        caption=cp.read_text(encoding="utf-8").strip() if cp.exists() else p.stem.replace("_"," ")
        return self.transform(Image.open(p).convert("RGB")),encode_prompt(caption)

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--data",default="data"); ap.add_argument("--out",default="checkpoints/riksdo-image.pt")
    ap.add_argument("--epochs",type=int,default=10); ap.add_argument("--batch-size",type=int,default=8)
    ap.add_argument("--size",type=int,default=64); ap.add_argument("--lr",type=float,default=2e-4)
    args=ap.parse_args(); device="cuda" if torch.cuda.is_available() else "cpu"
    ds=CaptionImages(args.data,args.size); loader=DataLoader(ds,batch_size=args.batch_size,shuffle=True,num_workers=2)
    model=RiksdoDiffusion().to(device); opt=torch.optim.AdamW(model.parameters(),lr=args.lr)
    beta=cosine_schedule(model.max_steps,device); alpha=1-beta; abar=torch.cumprod(alpha,0)
    print(f"Training from random initialization on {len(ds)} images using {device}")
    for epoch in range(args.epochs):
        model.train(); total=0
        for images,tokens in loader:
            images,tokens=images.to(device),tokens.to(device); b=images.size(0)
            t=torch.randint(0,model.max_steps,(b,),device=device); noise=torch.randn_like(images)
            noisy=abar[t,None,None,None].sqrt()*images+(1-abar[t,None,None,None]).sqrt()*noise
            pred=model(noisy,t,tokens); loss=torch.nn.functional.mse_loss(pred,noise)
            opt.zero_grad(); loss.backward(); torch.nn.utils.clip_grad_norm_(model.parameters(),1.0); opt.step()
            total+=loss.item()
        print(f"epoch {epoch+1}/{args.epochs} loss={total/len(loader):.5f}")
        Path(args.out).parent.mkdir(parents=True,exist_ok=True)
        torch.save({"model":model.state_dict(),"size":args.size,"epoch":epoch+1},args.out)
    print(f"Saved trained checkpoint: {args.out}")
if __name__=="__main__": main()
