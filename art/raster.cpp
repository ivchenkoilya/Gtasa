// Orthographic depth buffer, run offline by bake.py. No code from here runs on Android.
#include <vector>
#include <cmath>
#include <algorithm>
using namespace std;
extern "C" void draw(float* tris, int count, unsigned char* out,int w,int h){
    vector<float> z(w*h,-1000);
    for(int i=0;i<count;i++){
        float *p=tris+i*12;
        float a=p[0],b=p[1],c=p[3]-a,d=p[4]-b,e=p[6]-a,f=p[7]-b;
        float det=c*f-e*d;
        if(abs(det)<0.0001f) continue;
        int x0=max(0,(int)floor(min({a,p[3],p[6]}))),x1=min(w-1,(int)ceil(max({a,p[3],p[6]})));
        int y0=max(0,(int)floor(min({b,p[4],p[7]}))),y1=min(h-1,(int)ceil(max({b,p[4],p[7]})));
        for(int y=y0;y<=y1;++y)for(int x=x0;x<=x1;++x){
            float u=((x-a)*f-(y-b)*e)/det,v=((y-b)*c-(x-a)*d)/det;
            if(u<0 || v<0 || u+v>1) continue;
            float depth=p[2]+u*(p[5]-p[2])+v*(p[8]-p[2]);
            int j=y*w+x;
            if(depth<=z[j])continue;
            z[j]=depth;
            for(int k=0;k<3;++k)out[j*4+k]=(unsigned char)clamp(p[9+k],0.f,255.f);
            out[j*4+3]=255;
        }
    }
}
