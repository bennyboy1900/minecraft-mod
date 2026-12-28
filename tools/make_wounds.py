"""Cuts, bandages and the edges of the screen for the events Still Bleeding, Out of Breath and Turtle."""
import os, random
from PIL import Image
OUT=os.path.join(os.path.dirname(__file__),'../src/main/resources/assets/lockout/textures')
S=2  # pixels per pixel of a skin
CUT=[(92,8,14,255),(150,14,22,255),(205,34,38,255)]
WRAP=[(232,226,208,255),(214,206,184,255),(188,178,154,255)]

# Where the sides of a limb lie on a skin, the bare skin and the layer above it: x, y, width.
SIDES={
 'chest':[(20,20,8),(20,36,8)], 'back':[(32,20,8),(32,36,8)], 'flank_r':[(16,20,4),(16,36,4)], 'flank_l':[(28,20,4),(28,36,4)],
 'arm_r':[(40,20,16),(40,36,16)], 'arm_l':[(32,52,16),(48,52,16)], 'leg_r':[(0,20,16),(0,36,16)], 'leg_l':[(16,52,16),(0,52,16)],
 'head':[(0,8,32),(32,8,32)],
}

def new(): return Image.new('RGBA',(64*S,64*S))

def cut(img,side,x,y,length,lean,seed):
    r=random.Random(seed)
    for sx,sy,w in SIDES[side]:
        r.seed(seed)
        for i in range(length):
            px,py=x+i,round(y+i*lean+r.choice((0,0,1)))
            thick=1 if i in (0,length-1) else 2
            for t in range(thick):
                if 0<=px<w*S: img.putpixel((sx*S+px,sy*S+py+t),CUT[1 if t else 2])
            if 0<i<length-1 and 0<=px<w*S: img.putpixel((sx*S+px,sy*S+py+2),CUT[0])
            # One or two drops, it is a scratch and not a horror film.
            if i%4==2:
                for d in range(r.randint(1,2)):
                    if 0<=px<w*S: img.putpixel((sx*S+px,sy*S+py+3+d),CUT[1] if d<2 else CUT[0])

def band(img,side,y,rows,lean=0,stain=None):
    for sx,sy,w in SIDES[side]:
        for px in range(w*S):
            for row in range(rows):
                py=round(y+row+px*lean)
                if not 0<=py<12*S: continue
                # The edge of every winding throws a little shadow, and they cross each other.
                winding=(row*2+px//3)%6
                c=WRAP[2 if winding==5 or row==rows-1 else 1 if winding in (1,3) and (px+row)%2 else 0]
                img.putpixel((sx*S+px,sy*S+py),c)
        if stain:
            for dx in range(-2,3):
                for dy in range(-1,2):
                    if abs(dx)+abs(dy)<3: img.putpixel((sx*S+stain[0]+dx,sy*S+stain[1]+dy),(176,58,54,255) if abs(dx)+abs(dy)<2 else (206,142,128,255))

cuts=[new() for _ in range(5)]; bands=[new() for _ in range(5)]
cut(cuts[0],'arm_r',9,9,7,.5,3); cut(cuts[0],'arm_r',1,12,6,-.3,8)
cut(cuts[1],'chest',4,7,8,.6,5)
cut(cuts[2],'leg_l',8,6,8,.4,7); cut(cuts[2],'leg_l',25,9,6,.4,9)
cut(cuts[3],'head',26,1,4,.6,3)
cut(cuts[4],'back',4,8,8,.5,13); cut(cuts[4],'leg_r',9,11,7,-.4,4)
band(bands[0],'arm_r',7,9,0,(12,11))
band(bands[1],'chest',4,6,.6,(8,11)); band(bands[1],'back',13,6,-.6)
band(bands[2],'leg_l',5,8,0,(12,9))
band(bands[3],'head',2,5,0,(23,4))
band(bands[4],'chest',16,6); band(bands[4],'back',16,6,0,(7,18)); band(bands[4],'flank_r',16,6); band(bands[4],'flank_l',16,6)
os.makedirs(OUT+'/entity/wound',exist_ok=True)
for i in range(5):
    cuts[i].save(f'{OUT}/entity/wound/cut{i}.png'); bands[i].save(f'{OUT}/entity/wound/band{i}.png')

# White with alpha only, the colour comes in the game. Steps of light instead of a smooth blur.
W,H=320,180
edge=Image.new('RGBA',(W,H)); px=edge.load()
BAYER=[[0,8,2,10],[12,4,14,6],[3,11,1,9],[15,7,13,5]]
for y in range(H):
    for x in range(W):
        u,v=abs(x-W/2+.5)/(W/2),abs(y-H/2+.5)/(H/2)
        a=max(0,min(1,((u**2.6+v**2.6)**(1/2.6)-.55)/.62))**1.5
        a=min(12,int(a*12+BAYER[y%4][x%4]/16))/12
        px[x,y]=(255,255,255,int(a*255))
edge.save(OUT+'/event/dark_edge.png')

# Looking out of a shell: a dark arch above, the plate of the belly below.
rim=Image.new('RGBA',(W,H)); px=rim.load(); r=random.Random(2)
G=[(28,42,22),(43,66,32),(62,92,42),(86,122,54)]; B=[(96,84,52),(140,126,82),(176,162,112)]
for y in range(H):
    for x in range(W):
        u=(x-W/2+.5)/(W/2)
        top=34+46*abs(u)**2.6; low=H-20-34*abs(u)**3
        if y<top:
            d=top-y; seam=(x+int(12*(y%2)))%46<2 and d>9
            c=(14,20,12) if d<3 else G[2] if d<6 else G[1] if d<10 else G[0]
            if seam: c=(16,24,13)
            elif d>10 and r.random()<.12: c=G[1]
            px[x,y]=c+(255,)
        elif y>low:
            d=y-low
            c=(40,34,20) if d<2 else B[1] if d<5 else B[0]
            if d>5 and x%52<2: c=(60,52,32)
            elif d>5 and r.random()<.1: c=B[1]
            px[x,y]=c+(255,)
        elif y<top+7: px[x,y]=(0,0,0,int(120*(1-(y-top)/7)))
rim.save(OUT+'/event/shell_rim.png')
