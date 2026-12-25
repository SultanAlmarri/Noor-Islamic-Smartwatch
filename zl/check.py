# the written laws against Python's own reading of IANA's files (fat, another code path): every hour of 2020 to 2037, and to 2099 by days
import re,datetime as dt,sys
from zoneinfo import ZoneInfo
sys.path.insert(0,'zl'); import build_zone_law as B
def expand(l):
    off,ch,foot=l.split('|'); out=[(int(x.split(':')[0],36)*60,int(x.split(':')[1])*60) for x in ch.split()]; now=int(off)*60
    if foot:
        r=B.rule(foot); last=out[-1][0] if out else B.FROM
        # (a rule that has run since before 2020 begins at FROM)
        for y in range(2020,2101):
            for c in B.by_rule(r,y):
                if c[0]>last and c[1]!=(out[-1][1] if out else now): out.append(c)
    return now,out
def at(law,t):
    o=law[0]
    for a,b in law[1]:
        if a<=t: o=b
        else: break
    return o
def check(rows,v,end=4102444800):
    bad=0; n=0
    for zs,l in rows:
        law=expand(l)
        for z in zs:
            q=ZoneInfo.from_file(open(f'tz/{v}-fat/{z}','rb')); t=B.FROM; i=0; o=law[0]; ch=law[1]
            while t<end:
                while i<len(ch) and ch[i][0]<=t: o=ch[i][1]; i+=1
                n+=1
                if dt.datetime.fromtimestamp(t,q).utcoffset().total_seconds()!=o:
                    bad+=1
                    if bad<9: print('APART',v,z,dt.datetime.fromtimestamp(t,dt.timezone.utc),dt.datetime.fromtimestamp(t,q).utcoffset(),o/3600)
                t+=3600 if t<2145916800 else 6*3600
    print(v,'hours compared',n,'apart',bad); return bad
k=open('out/ZoneLawData.kt',encoding='utf8').read(); rows=[(x.split('|',1)[0].split(),x.split('|',1)[1]) for x in re.search(r'"""(.*?)"""',k,re.S).group(1).split('\n')]
bad=check(rows,'2026f'); old={}
for l in open('out/old-laws.txt',encoding='utf8'):
    v,r=l.rstrip('\n').split(' ',1); z,x=r.split('|',1)
    if x!='unknown': old.setdefault(v,[]).append(([z],x))
for v in sorted(old): bad+=check(old[v],v,1956528000); print(v,len(old[v]),'zones differ')
sys.exit(1 if bad else 0)
