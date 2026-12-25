"""The new times against PyEphem (XEphem's own Sun, VSOP87), which shares nothing with the app's engine. sun.py <folder with sweep-*.tsv>"""
import ephem, glob, sys, math, datetime as dt, collections
from zoneinfo import ZoneInfo
D=math.degrees; R=math.radians; E0=dt.datetime(1970,1,1)
P=["Fajr","Shuruq","Dhuhr","Asr","Maghrib","Isha"]
def ed(u): return ephem.Date(E0+dt.timedelta(seconds=u))
def unix(d): return (float(d)-25567.5)*86400.0
class Place:
    def __init__(s,lat,lon):
        s.o=ephem.Observer(); s.o.lat=str(lat); s.o.lon=str(lon); s.o.elevation=0; s.o.pressure=0; s.s=ephem.Sun()
    def alt(s,u): s.o.date=ed(u); s.s.compute(s.o); return D(s.s.alt)
    def semi(s,u): s.o.date=ed(u); s.s.compute(s.o); return s.s.size/2/3600.0
    def noon(s,midnight): s.o.date=ed(midnight); return unix(s.o.next_transit(ephem.Sun()))
    def cross(s,target,noon,before):
        a=noon-43200 if before else noon+43200; b=noon   # low end, high end
        # (the lowest point is within a few minutes of 12 hours from noon)
        lo=min((s.alt(a+k*120),a+k*120) for k in range(-8,9))
        if lo[0]>target or s.alt(noon)<target: return None
        a=lo[1]
        for _ in range(42):
            m=(a+b)/2
            if s.alt(m)<target: a=m
            else: b=m
        return (a+b)/2
def own(lat,lon,zone,date,el,ram,prof):
    pid,fa,ia,im,imr,ma,sea,asr,extra,elev,off,rnd,table=prof.split(';')
    z=ZoneInfo(zone); mid=dt.datetime(date.year,date.month,date.day,tzinfo=z).timestamp()
    p=Place(lat,lon); noon=p.noon(mid); semi=p.semi(noon)
    h=-(semi+0.5667+float(extra)+(0.0353333*math.sqrt(max(el,0)) if elev=="true" else 0))
    rise=p.cross(h,noon,True); sset=p.cross(h,noon,False)
    zn=90-p.alt(noon); f=2 if asr=="HANAFI" else 1
    asrt=p.cross(D(math.atan(1/(f+math.tan(R(zn))))),noon,False) if zn<90 else None
    fajr=p.cross(-float(fa),noon,True)
    mg=sset if ma=="null" else p.cross(-float(ma),noon,False)
    mins=im if not ram or imr=="null" else imr
    isha=(sset+int(mins)*60 if sset else None) if mins!="null" else p.cross(-float(ia),noon,False)
    how=""
    if sea!="null": how="seasonal"
    elif rise and sset:
        night=86400-(sset-rise)
        lf=night*float(fa)/60
        if fajr is None or rise-fajr>lf: fajr=rise-lf; how+="F"
        if mins=="null":
            li=night*float(ia)/60
            if isha is None or isha-sset>li: isha=sset+li; how+="I"
    return [fajr,rise,noon,asrt,mg,isha],[int(x) for x in off.split(',')],rnd,how,table
def seen(rnd,s,o,mid):
    r=s-mid
    return int((math.ceil(r/60-1e-9) if rnd=='U' else math.floor(r/60+0.5))+o+mid/60)
worst=collections.defaultdict(lambda:[0,None]); count=collections.Counter(); minute=collections.Counter(); lines=[]
for f in sorted(glob.glob(sys.argv[1]+"/**/sweep-*.tsv",recursive=True)):
    for l in open(f,encoding="utf-8"):
        c=l.rstrip("\n").split("\t")
        if c[0] not in ("CHECK","SAMPLE"): continue
        kind,idx,name,cc,lat,lon,zone,day,el,ram,prof,secs,moments=c
        d=dt.date.fromisoformat(day); mine,off,rnd,how,table=own(float(lat),float(lon),zone,d,float(el),ram=="true",prof)
        mid=dt.datetime(d.year,d.month,d.day,12,tzinfo=ZoneInfo(zone)).timestamp()-43200
        count[kind]+=1
        for k in range(6):
            s=secs.split(',')[k]; m=moments.split(',')[k]
            if table=="true": minute[kind,"published table, not calculated"]+=1; continue
            if how=="seasonal" and k in (0,5): minute[kind,P[k]+" seasonal rule: not checked here"]+=1; continue
            if s=="none" or mine[k] is None:
                same=(s=="none")==(mine[k] is None); minute[kind,P[k]+(" none in both" if same else " NONE IN ONE ONLY")]+=1
                if not same: lines.append(f"ONE ONLY\t{name}\t{cc}\t{lat}\t{day}\t{P[k]}\tapp {s}\town {mine[k]}\t{prof}")
                continue
            e=float(s)-mine[k]; w=worst[kind,P[k]]
            if abs(e)>w[0]: worst[kind,P[k]]=[abs(e),(name,cc,lat,lon,day,round(e,1),how)]
            g=int(m)-seen(rnd[k],mine[k],off[k],mid); minute[kind,P[k]+f" printed minute off by {g}"]+=1
            if abs(g)>1 or abs(e)>20: lines.append(f"FAR\t{name}\t{cc}\t{lat}\t{day}\t{P[k]}\t{e:.1f} s\t{g} min\t{how}\t{prof}")
print("checked",dict(count))
for k in sorted(worst): print("largest distance in seconds",k,worst[k])
for k in sorted(minute): print(k,minute[k])
print(len(lines),"lines to look at"); print("\n".join(lines[:300]))
