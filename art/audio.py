"""Westbound, 94 bpm. Original audio, procedural instruments. Run from repo root."""
from pathlib import Path
import numpy as np
import subprocess as sp
out=Path('app/src/main/res/raw')
out.mkdir(exist_ok=True)
sr=32000
rng=np.random.default_rng(515)
beat=60/94
def synth(track,at,duration,note,kind,g):
    t=np.arange(int(duration*sr))/sr
    f=440*2**((note-69)/12)
    alpha=2*np.pi*f
    env=np.minimum(t*400,1)*np.clip((duration-t)*45,0,1)
    p=t*alpha
    if kind=='kick':
        v=np.sin(310*t+38*(1-np.exp(-43*t)))*np.exp(-13*t)
    elif kind=='clap':
        v=(rng.normal(size=t.size)*.45+np.sin(t*1210)*.23)*np.exp(-20*t)*(1+.4*np.cos(t*460))
    elif kind=='hat':
        v=np.diff(rng.normal(size=t.size+1))*.32*np.exp(-56*t)
    elif kind=='bass':
        v=np.tanh(1.7*np.sin(p+.32*np.sin(p*2)*np.exp(-10*t)))*np.exp(-2*t)
    elif kind=='keys':
        v=np.sin(p+.83*np.sin(3*p)*np.exp(-15*t))*np.exp(-6*t)
    elif kind=='bleep':
        v=(np.sin(p)+.25*np.sin(p*2))*np.exp(-19*t)
    else:
        p+=.32*np.sin(31*t)-alpha*.012*(1-np.exp(-21*t))
        v=np.sin(p+.36*np.sin(p))*np.minimum(t*30,1)*np.exp(-1.5*t)
    start=int(sr*at)
    data=v*g*env
    track[start:start+len(t)] += data[:len(track)-start]
def export(name,a):
    a=np.tanh(a*1.35)
    a=a*.88/np.max(np.abs(a))
    sp.run(['ffmpeg','-loglevel','error','-y','-f','f32le','-ar',str(sr),'-ac','1','-i','-','-c:a','libvorbis','-q:a','5',str(out/(name+'.ogg'))],input=a.astype('<f4').tobytes(),check=True)
song=np.zeros(round(sr*32*beat))
for bar in range(8):
    root,chord=[(33,[55,60,64,71]),(33,[55,60,64,71]),(38,[54,60,64,69]),(36,[55,58,62,64])][bar%4]
    def hit(b,l,n,k,v):
        synth(song,(bar*4+b)*beat,l*beat,n,k,v)
    for i in range(8):
        hit(i*.5+(i%2)*.048,.2,0,'hat',.145 if i%2 else .09)
    for b in [0,1.56,2.24,3.54]: hit(b,.5,0,'kick',.84)
    for b in [1,3]:hit(b,.4,0,'clap',.55)
    for b,len_,shift in [(0,.69,0),(.78,.22,12),(1.54,.48,7),(2.24,.47,0),(2.8,.18,12),(3.55,.29,-2)]:
        hit(b,len_,root+shift,'bass',.47)
    for b in [.54,1.75,2.54,3.26]:
        for i,n in enumerate(chord): hit(b+i*.009,.35,n,'keys',.106)
    seq=[(0,.64,76),(.75,.26,79),(1.25,.25,81),(1.54,.85,84),(2.75,.39,81),(3.25,.56,79)] if bar%2==0 else [(.25,.65,76),(1,.42,74),(1.54,.26,72),(2,.99,69)]
    for b,l,n in seq: hit(b,l,n+([0,0,2,0][bar%4]),'lead',.31)
export('westbound',song)
for name,notes in dict(select_fx=[76,83],back_fx=[74,67],tap_fx=[69,76,81],plug_fx=[64,71,76,83],unplug_fx=[79,74,67]).items():
    gap=.045 if len(notes)<3 else .09
    clip=np.zeros(int(sr*(len(notes)*gap+.19)))
    for i,n in enumerate(notes):synth(clip,i*gap,.19,n,'bleep',.8)
    export(name,clip)
