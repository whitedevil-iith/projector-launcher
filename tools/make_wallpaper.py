import sys,numpy as np
from PIL import Image,ImageFilter
o=sys.argv[1];W,H=1280,720;S=2
x,y=np.meshgrid(np.linspace(0,16/9,W*S,dtype=np.float32),np.linspace(0,1,H*S,dtype=np.float32))
img=np.zeros((H*S,W*S,3),np.float32)
def fold(base,amp,freq,ph,slope,width,col,gain):
    c=base+slope*(x-.9)+amp*np.sin(freq*x+ph)+.35*amp*np.sin(2.1*freq*x+1.7*ph)
    w=width*(.55+.45*np.sin(1.6*x+ph*2)**2); d=(y-c)/w
    # crisp lit edge on one side, long soft falloff on the other: a sheet of folded glass
    s=np.where(d<0,np.exp(-(d*7)**2),np.exp(-d*1.5))
    edge=np.exp(-(d*22)**2)*.55
    fade=.35+.65*np.sin(1.25*x+ph)**2
    for i in range(3): img[...,i]+=(s*col[i]+edge*(.5*col[i]+.35))*gain*fade
fold(.16,.10,2.3,0.4,-.12,.34,(.05,.16,.55),.75)
fold(.38,.13,2.0,1.5,.16,.30,(.30,.08,.62),.70)
fold(.60,.12,2.4,2.7,-.20,.26,(.85,.16,.34),.62)
fold(.80,.09,2.1,4.0,.10,.30,(.02,.42,.60),.62)
img=1-np.exp(-img*1.15)
img*=(.80-.25*np.abs(x/(16/9)-.5)*2)[...,None]
im=Image.fromarray((np.clip(img,0,1)*255).astype(np.uint8)).resize((W,H),Image.LANCZOS)
def save(i,n):
    a=np.asarray(i).astype(np.float32)+np.random.default_rng(1).normal(0,1.1,(H,W,1))
    Image.fromarray(np.clip(a,0,255).astype(np.uint8)).save(f'{o}/{n}',quality=93)

# wall: the wallpaper. wall_blur: what shows through glass. wall_edge: the brighter band at a panel's edge.
save(im,'wall.jpg')
def half(i,n):
    a=np.asarray(i.resize((W//2,H//2),Image.LANCZOS)).astype(np.float32)+np.random.default_rng(2).normal(0,.9,(H//2,W//2,1))
    Image.fromarray(np.clip(a,0,255).astype(np.uint8)).save(f'{o}/{n}',quality=95)
half(im.filter(ImageFilter.GaussianBlur(18)).point(lambda v:min(255,int(v*1.75+9))),'wall_blur.jpg')
half(im.filter(ImageFilter.GaussianBlur(4)).point(lambda v:min(255,int(v*2.1))),'wall_edge.jpg')
