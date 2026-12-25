# every tenth of a degree within 20 degrees of the date line, at eight latitudes, and a control every 7.3 degrees round the world
import sys
o=open(sys.argv[1],'w'); n=0
for lat in (-76.3,-52.1,-43.95,-17.7,0.4,21.3,52.1,65.6,71.2):
    x=[round(-180+k*0.1,2) for k in range(201)]+[round(160+k*0.1,2) for k in range(200)]+[round(-159+k*7.3,2) for k in range(44)]
    for lon in x: o.write(f"{n}\tgrid\t\t{round(lat*1e5)}\t{round(lon*1e5)}\t\t\t\t0\t\t0\n"); n+=1
