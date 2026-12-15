"""Rig byzmod3d's CC0 head and hands, tailor clothes, bake 14 motion clips.
Run from art/ with Python 3, numpy, g++, and ImageMagick. No external runtime assets."""
import ctypes as ct
from math import sin,cos,pi,radians
import subprocess as sp
import tempfile
from pathlib import Path
import numpy as np
V=np.array
I=np.eye(3)
def rot(axis,angle):
    a=radians(angle)
    c,s=cos(a),sin(a)
    m=np.roll(np.roll(V([[1,0,0],[0,c,-s],[0,s,c]]),axis,1),axis,0)
    return m
def X(a):return rot(0,a)
def Y(a):return rot(1,a)
def Z(a):return rot(2,a)
def rgb(code):return V(list(bytes.fromhex(code)),float)
skin="935138"
shade='74382B'
jeans="426592"
denim="253356"
gold='FFD066'
cloth="EEE4CF"
green="343037"
black='201D26'
white='FFF8E3'
rubber='D5DDC8'
def mesh(v,indices,color):
    v=V(v)
    i=V(indices)
    faces.append(v[i])
    colors.append(np.repeat(rgb(color)[None,:],len(i),axis=0) if isinstance(color,str) else V(color))
def loft(origin,basis,rings,material,n=12):
    # y, horizontal radius, depth radius, offset z. Connect elliptic cross sections.
    a=np.arange(n)*2*pi/n
    pts=np.concatenate([np.stack([np.sin(a)*x,np.full(n,y),z+np.cos(a)*d],axis=1) for y,x,d,z in rings])
    ids=[];tex=[]
    for j in range(len(rings)-1):
        for k in range(n):
            l=j*n+k;r=j*n+(k+1)%n
            ids.extend(((l,r,l+n),(l+n,r,r+n)))
            col=material if isinstance(material,str) else material(j,k)
            tex.extend([rgb(col)]*2)
    for k in range(1,n-1):
        last=len(pts)-n
        ids.extend(((0,k,k+1),(last,last+k,last+k+1)))
        tex.extend([rgb(material if isinstance(material,str) else material(j,0))]*2)
    mesh(origin+pts@basis.T,ids,tex)
def oval(o,b,r,c):
    x,y,z=r
    loft(o,b,[(sin(a)*y,x*cos(a),z*cos(a),0) for a in np.linspace(-1.5,1.5,6)],c,9)
vs=[]; fs=[]
for ln in open('base.obj'):
    if ln.startswith('v '):vs.append([float(f) for f in ln.split()[1:]])
    if ln.startswith('f '):
        ix=[int(f.split('/')[0])-1 for f in ln.split()[1:]]
        fs.extend((ix[0],ix[i],ix[i+1]) for i in range(1,len(ix)-1))
vs=V(vs);fs=V(fs)
centers=vs[fs].mean(axis=1)
head=fs[centers[:,1]>1.947]
hands={s:fs[(centers[:,0]*s>.31)&(centers[:,1]<1.18)&(centers[:,1]>.89)] for s in (-1,1)}
clips='idle walk run crouch leap fall land wave dance look held rest celebrate stretch'.split()
def pose(action,frame):
    global faces,colors
    faces=[];colors=[]
    t=frame/12; u=frame/11; a=t*2*pi; f=sin(a); q=cos(a); ease=sin(pi*u)
    walk=action in ('walk','run'); run=action=='run'
    angle=64 if walk else 27
    twist=0;lean=0;side=0;dip=0;turn=0;nod=0;tilt=0
    if action=="idle":lean=1.5*f;turn=6*q;nod=2*f;side=1.5*q
    if walk:lean=14 if run else 5;twist=11*f;nod=3*cos(2*a)
    if action=='crouch':dip=u
    if action=='leap':dip=.6*(1-u);lean=12*(1-u)
    if action=='fall':tilt=4*f
    if action=='land':dip=ease
    if action=='held':side=9*f;turn=22*q
    if action=='look':turn=52*f;twist=18*f;nod=7*q
    if action=='wave':side=5*ease;turn=-12*ease
    if action=='dance':dip=.36+.31*sin(2*a);side=12*f;twist=22*q;nod=12*sin(2*a)
    if action=='rest':dip=.96+.03*f;turn=8*f;nod=18
    if action=='celebrate':dip=.24*(1+cos(2*a));side=8*f
    if action=='stretch':side=13*f;nod=-13
    lean+=dip*25
    legs=[];height=0
    for s in (-1,1):
        phase=f*s
        thigh=3+dip*49;knee=6+dip*94
        if walk:
            thigh=(24 if run else 10)+(44 if run else 29)*phase
            knee=(18 if run else 10)+(86 if run else 46)*max(0,s*q)
        if action in ('leap','held','fall'):
            thigh,knee={'leap':(56 if s==1 else 2,73 if s==1 else 61),'held':(9+s*18*f,18),'fall':(21+s*16,24)}[action]
        upper=Z(s*(9+6*dip))@X(-thigh)
        lower=upper@X(knee)
        ankle=upper@[0,-.496,0]+lower@[0,-.48,0]
        height=max(height,-ankle[1]+.117)
        legs.append((s,upper,lower))
    hip=V([0,height,0])
    torso=Z(side)@X(lean)@Y(twist)
    for s,up,lo in legs:
        o=hip+V([s*.127,0,0])
        k=o+up@[0,-.496,0]
        an=k+lo@[0,-.48,0]
        loft(o,up,[(.115,.11,.14,0),(.01,.147,.175,0),(-.21,.134,.15,0),(-.39,.12,.128,0),(-.44,.125,.141,.01),(-.51,.114,.124,0),(-.55,.105,.093,0)],lambda j,l:denim if l==(3 if s>0 else 8) or j==4 else jeans)
        loft(k,lo,[(.055,.111,.135,0),(-.075,.129,.135,0),(-.23,.116,.128,0),(-.35,.124,.144,.008),(-.381,.113,.126,0),(-.42,.13,.142,0),(-.47,.127,.144,0)],lambda j,l:denim if j in (3,5) or l==(3 if s>0 else 8) else jeans)
        shoe=Y(s*10)@X(26 if walk and q*s>.26 else 0)
        loft(an,shoe,[(.08,.091,.102,0),(.018,.106,.145,.024),(-.023,.113,.208,.084),(-.068,.116,.222,.09),(-.08,.118,.223,.09),(-.115,.116,.223,.09)],lambda j,l:[black,"9B3728",white,black,rubber][j])
        for z in (.114,.157,.198):oval(an+shoe@[0,.015-(z-.11)*.4,z],shoe,(.062,.009,.009),white)
    loft(hip,torso,[(-.07,.249,.169,0),(.12,.249,.164,0),(.17,.22,.15,0)],denim)
    # Cream baseball jersey, contrast piping and pendant.
    loft(hip,torso,[(.039,.271,.194,0),(.084,.277,.20,0),(.113,.268,.192,0),(.15,.264,.198,0),(.37,.253,.168,0),(.567,.307,.194,0),(.657,.304,.167,0),(.73,.245,.136,0),(.766,.123,.11,0)],lambda j,k: white if j==0 or k in (0,15) else ('EBE3CF' if k in (1,14) and j>2 else green if j==1 or k in (3,12) else cloth),16)
    loft(hip,torso,[(.716,.116,.105,0),(.825,.094,.094,.01),(.95,.086,.093,.017)],skin)
    for s in (-1,1):
        for r in np.linspace(0,1,13):
            oval(hip+torso@[s*.12*r,.456+.285*r,.185-.065*r*r],torso,(.016,.016,.016),gold)
    oval(hip+torso@[0,.445,.203],torso,(.046,.058,.015),gold)
    neck=hip+torso@[0,.802,.018]
    h=torso@Y(turn)@X(nod)@Z(tilt)
    mesh(neck+((vs-[0,1.94,-.045])*[1.35,1.14,1.23])@h.T,head,skin)
    loft(neck,h,[(.218,.135,.144,.002),(.267,.143,.16,.001),(.348,.135,.157,0),(.383,.093,.112,0),(.391,.067,.088,0)],lambda j,l:black if j>0 else '352832')
    # Backwards burgundy cap, short bill and brass snap.
    loft(neck,h,[(.246,.143,.16,0),(.263,.153,.168,0),(.344,.14,.16,0),(.39,.102,.107,0),(.409,.045,.045,0)],lambda j,l:"51252B" if j==0 else "A52F27")
    oval(neck+h@[0,.257,-.19],h,(.127,.018,.116),"662026")
    oval(neck+h@[0,.275,.162],h,(.054,.012,.014),gold)
    for s in (-1,1):
        oval(neck+h@[s*.12,.147,-.008],h,(.03,.05,.031),skin)
        oval(neck+h@[s*.14,.12,.007],h,(.015,.014,.013),gold)
        oval(neck+h@[s*.063,.178,.124],h@Y(22*s),(.071,.044,.026),'16242F')
        oval(neck+h@[s*.063,.197,.144],h@Y(22*s),(.056,.007,.012),'9AB9B6')
        oval(neck+h@[s*.117,.18,.065],h,(.014,.012,.08),black)
    oval(neck+h@[0,.178,.143],h,(.041,.009,.012),black)
    oval(neck+h@[0,.065,.132],h,(.044,.008,.01),shade)
    for s in (-1,1):
        swing=-6;curl=15;spread=14;out=0
        if walk:swing=-phase*(49 if run else 29)-(25 if run else 8);curl=79 if run else 24
        if action in ('crouch','land','rest'):swing=32*dip;curl=22;spread+=16*dip
        if action=="wave" and s<0:spread+=72*ease;out=-(94+29*sin(3*a))*ease;curl=10
        if action=='celebrate':spread=127+s*15*f;out=-24;curl=30
        if action=='dance':swing=16+s*50*f;curl=68;spread=41+s*24*q;out=14
        if action=="held":spread=146;curl=24;out=-14
        if action=='stretch':spread=131;out=-63;curl=16
        if action=='leap':spread=50+32*u;swing=s*62;curl=30
        if action=='fall':spread=80+15*f;curl=27
        if action=='look' and s==1:spread=39;curl=84;out=65
        arm=torso@Z(spread*s)@X(-swing)
        fore=arm@Z(-out*s)@X(-curl)
        o=hip+torso@[s*.291,.627,0]; elbow=o+arm@[0,-.37,0];wrist=elbow+fore@[0,-.31,0]
        loft(o,arm,[(.085,.067,.075,0),(.036,.105,.132,0),(-.14,.122,.128,0),(-.179,.122,.131,0),(-.192,.12,.13,0)],lambda j,l:green if j==2 else "E8E2CD")
        loft(o,arm,[(-.15,.095,.098,0),(-.21,.103,.101,0),(-.33,.079,.077,0),(-.409,.067,.069,0)],skin)
        loft(elbow,fore,[(.055,.068,.07,0),(-.072,.083,.086,0),(-.271,.054,.054,0),(-.34,.056,.055,0)],skin)
        if s==1:loft(elbow,fore,[(-.245,.067,.068,0),(-.284,.066,.067,0)],gold)
        mesh(wrist+((vs-[.408*s,1.151,-.015])*[.94,.97,.92])@fore.T,hands[s],skin)
    return angle

def render(clip,i):
    ang=pose(clip,i)
    pts=np.concatenate(faces)@(X(3)@Y(ang)).T
    ns=np.cross(pts[:,1]-pts[:,0],pts[:,2]-pts[:,0])
    ns/=np.maximum(1e-8,np.linalg.norm(ns,axis=1)[:,None])
    ns[ns[:,2]<0]*=-1
    light=np.maximum(0,ns@[-.63,.69,.34])[:,None]
    rim=np.maximum(0,ns@[.86,.49,-.25])[:,None]**3
    c=np.concatenate(colors)*([.60,.65,.76]+light*[.64,.55,.44])+rim*[103,74,40]
    pts[:,:,:2]=pts[:,:,:2]*[240,-240]+[288,613]
    arr=np.ascontiguousarray(np.hstack((pts.reshape((-1,9)),c)),dtype=np.float32)
    buf=np.zeros((672,576,4),dtype=np.uint8)
    so.draw(ct.c_void_p(arr.ctypes.data),len(arr),ct.c_void_p(buf.ctypes.data),576,672)
    return buf
with tempfile.TemporaryDirectory() as d:
    lib=Path(d)/'raster.so'
    sp.run(['g++','-O3','-fPIC','-shared','raster.cpp','-o',lib],check=True)
    so=ct.CDLL(str(lib))
    atlas=Path('../app/src/main/assets/ray.webp')
    with sp.Popen(['convert','-size','6912x9408','-depth','8','rgba:-','-filter','Lanczos','-resize','33.333333%','-quality','94',str(atlas)],stdin=sp.PIPE) as pipe:
        for clip in clips:
            pipe.stdin.write(np.concatenate([render(clip,i) for i in range(12)],axis=1).tobytes())
        pipe.stdin.close()
        assert pipe.wait()==0
