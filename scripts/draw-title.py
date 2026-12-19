#!/usr/bin/env python3
"""Disegna il titolo "TURF CONTROL" in store/originals/title.png (sfondo trasparente).

Uso: python3 scripts/draw-title.py   (richiede Pillow, numpy, opencv; circa un minuto)

Le lettere sono contorni geometrici: smusso, spessore e contorno al neon si ricavano dalla distanza
esatta dal bordo, quindi restano netti. scripts/prepare-art.py monta poi il titolo sulle illustrazioni.
"""
from pathlib import Path

import cv2
import numpy as np
from PIL import Image
OUT=Path(__file__).resolve().parent.parent/'store/originals/title.png'
S=4                         # pixel di lavoro per pixel dell'originale
X0,Y0,W,H=60,120,1010,520   # zona del titolo nell'originale
w,h=W*S,H*S
def A(pts): return [((60+x/1.8-X0)*S,(140+y/1.8-Y0)*S) for x,y in pts]      # misure prese dall'ingrandimento 1,8x
def arc(cx,cy,rx,ry,a0,a1,n=60): return [(cx+rx*np.cos(np.radians(a)),cy+ry*np.sin(np.radians(a))) for a in np.linspace(a0,a1,n)]
def pill(x0,y0,x1,y1,r): # rettangolo con angoli ellittici: lati dritti e testa tonda
    rx=(x1-x0)/2; return arc(x0+rx,y0+r,rx,r,180,360)+arc(x0+rx,y1-r,rx,r,0,180)
def fill(outer,holes=()): # una lettera = [contorno esterno, eventuali fori], in pixel di lavoro
    return [np.array(A(r),np.float64) for r in [outer[0],*holes]]
def raster(g,bits=4):
    m=np.zeros((h,w),np.uint8)
    cv2.fillPoly(m,[np.round(r*(1<<bits)).astype(np.int32) for r in g],255,cv2.LINE_AA,bits)
    return m
def field(g):
    """Distanza esatta dal bordo e direzione di luce del lato più vicino, nel riquadro della lettera."""
    x0,y0,x1,y1=[int(v) for v in (*g[0].min(0),*g[0].max(0))]; x0-=2;y0-=2;x1+=3;y1+=3
    X,Y=np.meshgrid(np.arange(x0,x1,dtype=np.float32)+.5,np.arange(y0,y1,dtype=np.float32)+.5)
    best=np.full(X.shape,1e9,np.float32); lit=np.zeros_like(best)
    for i,r in enumerate(g):
            c=np.vstack([r,r[:1]]); area=(c[:-1,0]*c[1:,1]-c[1:,0]*c[:-1,1]).sum(); sg=(1 if area>0 else -1)*(1 if i==0 else -1)
            c=c.astype(np.float32)
            for (ax,ay),(bx,by) in zip(c[:-1],c[1:]):
                dx,dy=bx-ax,by-ay; l2=dx*dx+dy*dy
                if l2<1e-6: continue
                t=np.clip(((X-ax)*dx+(Y-ay)*dy)/l2,0,1); e=(X-ax-t*dx)**2+(Y-ay-t*dy)**2
                l=l2**.5; nx,ny=sg*dy/l,-sg*dx/l      # normale verso l'esterno della lettera
                k=e<best; best[k]=e[k]; lit[k]=-nx*0.45-ny*0.9
    return (slice(y0,y1),slice(x0,x1)),np.sqrt(best)/S,np.clip(lit,-1,1)
def C(x0,y0,x1,y1):
    r=104; rx=(x1-x0)/2; ix0,ix1=x0+73,x1-73; q=(ix1-ix0)/2; ty,by=y0+103,y1-107
    out=arc(x0+rx,y0+r,rx,r,0,-180)+arc(x0+rx,y1-r,rx,r,180,0)+[(x1,by),(ix1,by)]
    inn=arc(ix0+q,y1-54-50,q,50,0,180)+arc(ix0+q,y0+54+49,q,49,180,360)
    return fill([out+inn+[(ix1,ty),(x1,ty)]])
def O(x0,y0,x1,y1): return fill([pill(x0,y0,x1,y1,106)],[pill(x0+69,y0+55,x1-69,y1-57,52)])
def R(x0,y0,x1,y1,st,cx,cy,bowl):
    bx,ry=x1-cx-8,bowl/2
    out=[(x0,y0),(cx,y0)]+arc(cx,y0+ry,bx,ry,-90,52)+[(x1+12,y1),(x1-70,y1),(x0+st+24,y0+bowl),(x0+st,y0+bowl),(x0+st,y1),(x0,y1)]
    hole=[(x0+st,y0+62),(cx-4,y0+62)]+arc(cx-4,y0+ry,bx-st+6,ry-62,-90,90)+[(x0+st,y0+bowl-62)]
    return fill([out],[hole])
t,b=88,405
TURF=[fill([[(401,t),(637,t),(634,163),(558,163),(552,b),(462,b),(470,163),(398,163)]]),
 fill([[(656,t),(742,t),(738,290)]+arc(776,290,38,46,180,0)+[(810,t),(896,t),(895,300)]+arc(773,300,122,107,0,180)]),
 R(928,t,1172,b,84,1072,0,198),
 fill([[(1193,t),(1400,t),(1396,163),(1279,163),(1279,212),(1386,212),(1382,284),(1279,284),(1275,b),(1192,b)]])]
t,b=447,730
CONTROL=[C(118,444,336,733),O(347,444,572,733),
 fill([[(594,t),(674,t),(738,606),(738,t),(810,t),(808,b),(732,b),(662,566),(662,b),(588,b)]]),
 fill([[(827,t),(1023,t),(1022,514),(964,514),(964,b),(886,b),(886,514),(827,514)]]),
 R(1042,t,1250,b,74,1160,0,180),O(1265,444,1490,733),
 fill([[(1498,t),(1577,t),(1586,657),(1693,657),(1696,b),(1517,b)]])]
yy,xx=np.mgrid[0:h,0:w].astype(np.float32)
def dist(m): return cv2.distanceTransform(m,cv2.DIST_L2,cv2.DIST_MASK_PRECISE)
def hexc(s): return np.array([int(s[i:i+2],16) for i in (0,2,4)],np.float32)
def ramp(v,stops):
    p=[q for q,_ in stops]; c=np.array([hexc(x) for _,x in stops]); return np.stack([np.interp(v,p,c[:,i]) for i in range(3)],-1).astype(np.float32)
def over(img,col,a): return img*(1-a[...,None])+col*a[...,None]
def sm(x): return np.clip(x+0.5,0,1)            # copertura dal campo di distanza
CX=(565-X0)*S; DY=21*S; K=0.062
def shift(m,k,nearest=True):
    M=np.float32([[1-K*k,0,CX*K*k],[0,1,DY*k]]); return cv2.warpAffine(m,M,(w,h),flags=cv2.INTER_NEAREST)
img=np.zeros((h,w,3),np.float32); sil=np.zeros((h,w),np.uint8)
rows=[(TURF,[(0,'E92F92'),(.22,'EF48A8'),(.40,'F78FD6'),(.515,'FFEFFB'),(.52,'BE1F78'),(.64,'E8327A'),(.80,'FA6A55'),(1,'FDB02F')],['FFC4F0','B04BC8','FF7A5C']),
      (CONTROL,[(0,'F97F2F'),(.22,'FDA543'),(.38,'FFD98A'),(.485,'FFFBEA'),(.49,'B01B78'),(.62,'E5336F'),(.82,'FA7B43'),(1,'FDB335')],['FFE6B8','E8578A','FF6A5A'])]
paint=[]
for letters,stops,bev in rows:
    masks=[raster(L) for L in letters]; m=np.max(masks,0); hard=((m>127)*255).astype(np.uint8); ys=np.where(m.any(1))[0]; y0,y1=ys[0],ys[-1]
    n=DY; side=np.zeros((h,w,3),np.float32); smask=np.zeros((h,w),np.uint8)
    g=cv2.GaussianBlur(m.astype(np.float32)/255,(0,0),2.2*S); gx=cv2.Sobel(g,cv2.CV_32F,1,0,ksize=5); gy=cv2.Sobel(g,cv2.CV_32F,0,1,ksize=5); q=np.hypot(gx,gy)+1e-6; nx,ny=-gx/q,-gy/q
    for i in range(n,0,-1):
        k=i/n; s=shift(hard,k); smask|=s
        a,bn=shift(nx,k),shift(ny,k)
        # facce verso il basso blu-viola, di lato viola scuro, con riflessi freddi sulle curve
        base=hexc('241850')*(1-np.clip(bn,0,1))[...,None]+hexc('47307F')*np.clip(bn,0,1)[...,None]
        base=base+hexc('1E5C86')*(np.exp(-((a+0.35)/0.16)**2)*np.clip(bn,0,1)*0.75)[...,None]
        base=base*(1.18-0.62*k)
        side[s>0]=base[s>0]
    sil|=smask|hard; paint.append((list(zip(letters,masks)),m,stops,bev,y0,y1,side,smask))
# contorni comuni alle due righe: blu notte, poi neon
rr=int(22*S); pad=cv2.copyMakeBorder(sil,rr,rr,rr,rr,cv2.BORDER_CONSTANT)
grown=((dist(cv2.bitwise_not(pad))<rr)*255).astype(np.uint8); closed=((dist(grown)>rr)*255).astype(np.uint8)[rr:-rr,rr:-rr]|sil
cs,_=cv2.findContours(closed,cv2.RETR_EXTERNAL,cv2.CHAIN_APPROX_NONE); sil=cv2.drawContours(np.zeros_like(sil),cs,-1,255,-1)
d=cv2.GaussianBlur(dist(cv2.bitwise_not(sil)),(0,0),2)/S
navy=sm((10-d)*S); cyan=sm((15.2-d)*S)
alpha=cyan.copy(); img=over(img,ramp(yy/h,[(0,'5FE6FF'),(1,'34C3F2')]),cyan)
core=np.exp(-((d-12.6)/1.5)**2)*(d>10); img=over(img,hexc('D9FAFF'),np.clip(core*0.55,0,1))
img=over(img,ramp(yy/h,[(0,'1C2150'),(1,'151238')]),navy)
for letters,m,stops,bev,y0,y1,side,smask in paint:
    a=cv2.GaussianBlur(smask.astype(np.float32)/255,(0,0),0.8); img=over(img,cv2.GaussianBlur(side,(0,0),0.9),a*(smask>0))
    for L,mask in letters:
        sl_,di,lit=field(L); X=xx[sl_]; Yv=(yy[sl_]-y0)/(y1-y0); v=Yv+0.006*np.sin(X/(17*S))+0.003*np.sin(X/(6.3*S))
        face=ramp(v,stops); flat=ramp(Yv,[(p,c) for p,c in stops if p in(0,1)]); hi,lo,bot=map(hexc,bev)
        up=np.clip(lit,0,1)[...,None]; dn=np.clip(-lit,0,1)[...,None]
        bevel=(lo+(hi-lo)*up+(bot-lo)*dn)*0.82+flat*0.18; BW=5.0
        c=over(face,np.float32([120,20,90]),np.exp(-((di-BW-2.4)/1.3)**2)*0.16)
        c=over(c,bevel,sm((BW-di)*S)); c=over(c,hexc('FFF6F2'),np.exp(-((di-BW-0.5)/0.62)**2)*0.92)
        c=over(c,hexc('3A1250'),np.exp(-(di/0.5)**2)*0.5)
        img[sl_]=over(img[sl_],np.clip(c,0,255),mask[sl_].astype(np.float32)/255)
glow=cv2.GaussianBlur(sm((15-d)*S),(0,0),13*S)*0.75+cv2.GaussianBlur(sm((15-d)*S),(0,0),5*S)*0.45
rgb=np.clip(img,0,255)
edge=np.minimum.reduce([xx,yy,w-1-xx,h-1-yy])/(14*S)
gl=np.clip(glow,0,1)*np.clip(edge,0,1)*0.55*(1-alpha)          # alone azzurro attorno al contorno
total=alpha+gl
col=(rgb*alpha[...,None]+hexc('46D6FF')*gl[...,None])/np.maximum(total,1e-4)[...,None]
rgba=np.dstack([np.clip(col,0,255),np.clip(total,0,1)*255]).astype(np.uint8)
Image.fromarray(rgba).resize((W*3,H*3),Image.LANCZOS,reducing_gap=3).save(OUT,optimize=True)
print(OUT)
