#!/bin/bash
# The zone names of the app (its list and its map) against the zone data Android shipped, compiled from IANA's own releases.
set -u; repo=$1; out=$2; mkdir -p tz; cat $out/names.txt >/dev/null
for v in 2017a 2017b 2017c 2018c 2018e 2018i 2019b 2019c 2020a 2020f 2021a 2021e 2022a 2023a 2024a; do mkdir -p tz/src$v tz/$v; curl -sfL --retry 5 https://data.iana.org/time-zones/releases/tzdata$v.tar.gz | tar xz -C tz/src$v || echo "no $v"
 (cd tz/src$v; zic -b fat -d ../$v africa antarctica asia australasia europe northamerica southamerica etcetera backward $( [ -f pacificnew ] && echo pacificnew ) 2>/dev/null); done
now=$(curl -sfL https://data.iana.org/time-zones/tzdb/version); echo "IANA's newest: $now"; mkdir -p tz/srcnow tz/now; curl -sfL https://data.iana.org/time-zones/releases/tzdata$now.tar.gz | tar xz -C tz/srcnow; (cd tz/srcnow; zic -b fat -d ../now africa antarctica asia australasia europe northamerica southamerica etcetera backward)
python3 - $out <<'P'
import sys,os,datetime as dt
from zoneinfo import ZoneInfo
out=sys.argv[1]; names=[l.strip() for l in open(out+"/names.txt") if l.strip()]
vs=[v for v in sorted(os.listdir("tz")) if not v.startswith("src") and v!="now"]
print(len(names),"names used by the app")
def z(v,n):
    p=f"tz/{v}/{n}"
    return ZoneInfo.from_file(open(p,"rb"),key=n) if os.path.isfile(p) else None
step=[dt.datetime(2026,1,1,tzinfo=dt.timezone.utc)+dt.timedelta(hours=3*i) for i in range(8*1826)]
def off(q): return [t.astimezone(q).utcoffset().total_seconds()/3600 for t in step]
now={n:off(z("now",n)) for n in names if z("now",n)}
print("not in IANA's newest:",[n for n in names if n not in now])
stand={"Europe/Kyiv":["Europe/Kiev"],"America/Ciudad_Juarez":["America/Denver"],"America/Coyhaique":["America/Punta_Arenas"],"Asia/Qostanay":["Asia/Oral","Asia/Aqtobe","Asia/Qyzylorda","Asia/Almaty"],"Pacific/Kanton":["Pacific/Enderbury"],"America/Nuuk":["America/Godthab","America/Scoresbysund","Atlantic/South_Georgia"]}
for v in vs:
    miss=[n for n in names if not os.path.isfile(f"tz/{v}/{n}")]
    print(v,"lacks",miss)
    for m in miss:
        for s in stand.get(m,[]):
            q=z(v,s)
            if q: o=off(q); d=sum(a!=b for a,b in zip(o,now[m])); print("   ",m,"by",s,"in",v,": same clock 2026-2030" if d==0 else f": apart {100*d/len(o):.0f}% of the time, by {sorted(set(b-a for a,b in zip(o,now[m]) if a!=b))} h")
    stale=[]
    for n in names:
        q=z(v,n)
        if q and n in now:
            o=off(q); d=sum(a!=b for a,b in zip(o,now[n]))
            if d: stale.append(f"{n} {100*d/len(o):.0f}%")
    print("    names it has, whose hours have changed since:",len(stale),"; ".join(stale))
P
