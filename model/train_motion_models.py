"""Train RIKSDO motion models from synthetic clips and generated pseudo-labels."""
import argparse,random
from pathlib import Path
import cv2,imageio.v3 as iio,numpy as np,torch
import torch.nn.functional as F
from torch.utils.data import Dataset,DataLoader,random_split
from motion_models import RiksdoMotionFlow,RiksdoCameraMotion,RiksdoFrameSmooth
class Pairs(Dataset):
 def __init__(self,root,size):
  self.rows=[]
  for path in sorted((Path(root)/"videos").glob("*.mp4")):
   clip=iio.imread(path)
   if clip.ndim!=4 or len(clip)<3: continue
   frames=[cv2.resize(f[:,:,:3],(size,size)) for f in clip]
   for i in range(len(frames)-2):
    a,b,c=frames[i:i+3]; ga=cv2.cvtColor(a,cv2.COLOR_RGB2GRAY); gb=cv2.cvtColor(b,cv2.COLOR_RGB2GRAY)
    flow=cv2.calcOpticalFlowFarneback(ga,gb,None,.5,3,15,3,5,1.2,0).astype(np.float32); flow[:,:,0]/=size; flow[:,:,1]/=size
    cam=np.zeros(4,np.float32); p=cv2.goodFeaturesToTrack(ga,100,.01,4)
    if p is not None and len(p)>=4:
     q,st,_=cv2.calcOpticalFlowPyrLK(ga,gb,p,None)
     if q is not None:
      aff,_=cv2.estimateAffinePartial2D(p[st.ravel()==1],q[st.ravel()==1],method=cv2.RANSAC)
      if aff is not None:
       cam[:]=[aff[0,2]/size,aff[1,2]/size,np.arctan2(aff[1,0],aff[0,0]),np.log(max(1e-4,np.hypot(aff[0,0],aff[1,0])))]
    def t(x): return torch.from_numpy(x.astype(np.float32)/127.5-1).permute(2,0,1)
    self.rows.append((t(a),t(b),t(c),torch.from_numpy(flow).permute(2,0,1),torch.from_numpy(cam)))
  if not self.rows: raise RuntimeError("No usable video frame triplets found.")
 def __len__(self): return len(self.rows)
 def __getitem__(self,i): return self.rows[i]
def epoch(model,loader,opt,device,kind):
 model.train(opt is not None); losses=[]
 with torch.set_grad_enabled(opt is not None):
  for a,b,c,flow,cam in loader:
   a,b,c,flow,cam=[v.to(device) for v in (a,b,c,flow,cam)]
   if kind=="flow": pred=model(torch.cat((a,b),1)); loss=F.smooth_l1_loss(pred,flow)
   elif kind=="camera": pred=model(torch.cat((a,b),1)); loss=F.smooth_l1_loss(pred,cam)
   else: pred=model(torch.cat((a,c),1)); loss=F.l1_loss(pred,b)
   if opt:
    opt.zero_grad(set_to_none=True); loss.backward(); torch.nn.utils.clip_grad_norm_(model.parameters(),1); opt.step()
   losses.append(loss.item())
 return sum(losses)/max(1,len(losses))
def train(name,model,kind,data,args,device):
 nv=max(1,round(len(data)*.1)) if len(data)>=10 else 0
 if nv: tr,va=random_split(data,[len(data)-nv,nv],generator=torch.Generator().manual_seed(args.seed))
 else: tr,va=data,None
 tl=DataLoader(tr,batch_size=args.batch_size,shuffle=True); vl=DataLoader(va,batch_size=args.batch_size) if va else None
 model.to(device); opt=torch.optim.AdamW(model.parameters(),lr=args.lr); best=float("inf"); out=Path(args.out); out.mkdir(parents=True,exist_ok=True)
 for e in range(args.epochs):
  x=epoch(model,tl,opt,device,kind); y=epoch(model,vl,None,device,kind) if vl else x
  print(f"{name} epoch={e+1}/{args.epochs} train={x:.6f} val={y:.6f}",flush=True)
  if y<best:
   best=y; torch.save({"model":model.state_dict(),"architecture":name,"epoch":e+1,"train_loss":x,"val_loss":y,"size":args.size,"seed":args.seed},out/f"riksdo-{kind}.pt")
def main():
 p=argparse.ArgumentParser(); p.add_argument("--data",default="data"); p.add_argument("--out",default="checkpoints"); p.add_argument("--epochs",type=int,default=12); p.add_argument("--batch-size",type=int,default=8); p.add_argument("--size",type=int,default=64); p.add_argument("--lr",type=float,default=.001); p.add_argument("--seed",type=int,default=42); a=p.parse_args()
 if a.epochs<1 or a.batch_size<1 or a.size<32 or a.size%8: raise ValueError("Use positive epochs/batch size and size >=32 divisible by 8")
 random.seed(a.seed); np.random.seed(a.seed); torch.manual_seed(a.seed); dev="cuda" if torch.cuda.is_available() else "cpu"; ds=Pairs(a.data,a.size); print(f"Prepared {len(ds)} triplets on {dev}")
 train("RiksdoMotionFlow",RiksdoMotionFlow(),"flow",ds,a,dev); train("RiksdoCameraMotion",RiksdoCameraMotion(),"camera",ds,a,dev); train("RiksdoFrameSmooth",RiksdoFrameSmooth(),"smooth",ds,a,dev)
if __name__=="__main__": main()
