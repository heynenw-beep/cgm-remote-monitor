# Crops the two avatar sheets (lib1.jpg: 9x5 circles, lib2.jpg: 8x6 framed cards) into 256 px circular PNGs in ./out.
# Then convert to WebP into app/src/main/res/drawable-nodpi and regenerate data/AvatarLibrary.kt.
# Usage: python3 crop_avatars.py  (with lib1.jpg / lib2.jpg, 2752x1536, in the current folder)
from PIL import Image, ImageDraw, ImageFilter
import numpy as np, sys, os
S = 2752/2000
def refine(gray, x0, x1, y0, y1, axis):
    pass
def cells1():
    xs=[302,484,666,848,1031,1213,1398,1583,1767]; ys=[107,291,475,658,841]; w=165
    return [(c,r,x,y,w) for r,y in enumerate(ys) for c,x in enumerate(xs)]
def cells2():
    xs=[298,502,705,913,1179,1386,1589,1793]; ys=[115,275,433,591,749,907]; w=152
    return [(c,r,x,y,w) for r,y in enumerate(ys) for c,x in enumerate(xs)]
def find_circle(arr, cx, cy, R):
    # refine centre: circle is brighter/coloured vs dark cell bg; use saturation+brightness mask centroid
    x0,y0=int(cx-R*1.25),int(cy-R*1.25); sub=arr[y0:int(cy+R*1.25), x0:int(cx+R*1.25)].astype(float)
    mx=sub.max(axis=2); mn=sub.min(axis=2); lum=sub.mean(axis=2)
    m=(lum>45)|((mx-mn)>40)
    ys,xs=np.nonzero(m)
    return x0+xs.mean(), y0+ys.mean()
def run(src, cells, prefix, circle_bg):
    im=Image.open(src).convert('RGB'); arr=np.asarray(im)
    out=[]
    for c,r,x,y,w in cells:
        cx=(x+w/2)*S; cy=(y+w/2)*S
        if circle_bg:
            R=w*0.455*S
            cx,cy=find_circle(arr,cx,cy,R)
        else:
            R=w*0.47*S  # square artwork: inscribed circle inside the frame
        box=(int(round(cx-R)),int(round(cy-R)),int(round(cx+R)),int(round(cy+R)))
        crop=im.crop(box).resize((512,512),Image.LANCZOS).resize((256,256),Image.LANCZOS)
        crop=crop.filter(ImageFilter.UnsharpMask(radius=1.2, percent=60, threshold=2))
        mask=Image.new('L',(1024,1024),0); ImageDraw.Draw(mask).ellipse((6,6,1018,1018),fill=255)
        mask=mask.resize((256,256),Image.LANCZOS)
        rgba=crop.convert('RGBA'); rgba.putalpha(mask)
        name=f"{prefix}_{r+1}{chr(ord('a')+c)}"
        rgba.save(f"out/{name}.png"); out.append(name)
    return out
os.makedirs('out',exist_ok=True)
a=run('lib1.jpg',cells1(),'av1',True); b=run('lib2.jpg',cells2(),'av2',False)
# contact sheet
names=a+b; cols=12
sheet=Image.new('RGB',(cols*132, ((len(names)+cols-1)//cols)*132),(20,24,32))
for i,n in enumerate(names):
    t=Image.open(f'out/{n}.png').resize((128,128),Image.LANCZOS)
    sheet.paste(t,((i%cols)*132+2,(i//cols)*132+2),t)
sheet.save('sheet.png'); print(len(names))
