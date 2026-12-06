import math
def lin(v): c=v/255; return c/12.92 if c<=0.04045 else ((c+0.055)/1.055)**2.4
def gam(x): x=min(max(x,0),1); return round((12.92*x if x<=0.0031308 else 1.055*x**(1/2.4)-0.055)*255)
def lum(c): return 0.2126*lin(c>>16&255)+0.7152*lin(c>>8&255)+0.0722*lin(c&255)
def contrast(a,b):
    x,y=lum(a),lum(b); return (max(x,y)+0.05)/(min(x,y)+0.05)
def clamp(c,K=4.6):
    m=1.05/K-0.05; r,g,b=lin(c>>16&255),lin(c>>8&255),lin(c&255); L=0.2126*r+0.7152*g+0.0722*b
    if L<=m: return c
    k=m/L*0.995; return (gam(r*k)<<16)|(gam(g*k)<<8)|gam(b*k)
def over(c,a,u):
    A=a/255; return sum(int(((c>>s&255)*A+(u>>s&255)*(1-A)))<<s for s in (16,8,0))
def laid(c,a,u,up=False):
    out=0
    for s in (16,8,0):
        p=((c>>s&255)*a+127)//255; v=(u>>s&255)*(255-a)
        out|=min(255,p+((v+255)//256 if up else (v+127)//255))<<s
    return out
W=0x7A6A72; WHITE=0xFFFFFF; INK=0x1C1C1E
import sys
for col in [0xE5484D,0x808080]:
  for op in [60,65,70]:
    a=(op*255+50)//100; c=clamp(col)
    grounds={'over':over(c,a,W),'laid':laid(c,a,W),'up':laid(c,a,W,True)}
    print(hex(col),op,{k:(hex(g),round(contrast(WHITE,g),3),round(contrast(INK,g),3)) for k,g in grounds.items()})

def overA(c,alpha,u):
    A=alpha/255; return sum(int(((c>>s&255)*A+(u>>s&255)*(1-A)))<<s for s in (16,8,0))
def least(ink,base,backs,target=4.55):
    a=base
    while a<1 and any(contrast(overA(ink,int(255*a),g),g)<target for g in backs): a+=0.02
    return min(a,1)
print('---')
def case(name,col,op,ink,bases=(0.72,0.52,0.5),dark=False):
    a=(op*255+50)//100; c=clamp(col) if dark else col
    o=over(c,a,W); l=laid(c,a,W); u=laid(c,a,W,True)
    for b in bases:
        k=least(ink,b,[o])
        al=int(255*k)
        print(name,op,'base',b,'k',round(k,2),'over',round(contrast(overA(ink,al,o),o),3),'laid',round(contrast(overA(ink,al,l),l),3),'up',round(contrast(overA(ink,al,u),u),3))
case('black C8C8CC',0x000000,60,0xC8C8CC)
case('red white',0xE5484D,60,0xFFFFFF,dark=True)
case('grey white',0x808080,60,0xFFFFFF,dark=True)
