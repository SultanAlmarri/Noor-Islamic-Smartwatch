g(){ for k in 1 2 3 4 5 6 7 8; do r=$(curl -s -f -m 40 "https://aa.usno.navy.mil/api/rstt/oneday?date=$2&coords=$3&tz=$4") && break; sleep 5; done; echo "$1 $2 $(echo "$r" | python3 -c "import sys,json; d=json.load(sys.stdin)['properties']['data']; print([(x['phen'],x['time']) for x in d['sundata']])" 2>&1 | tail -1)"; }
for d in 2027-09-19 2027-09-20 2027-09-21; do g Suva $d -18.1416,178.4415 12; done
for d in 2027-04-28 2027-04-29 2027-04-30; do g Labasa $d -16.4332,179.3645 12; done
g Tromso 2027-03-27 69.6489,18.9551 1; g Tromso 2027-03-28 69.6489,18.9551 2; g Nuuk 2026-03-28 64.1835,-51.7216 -2; g Kyiv 2027-01-15 50.4501,30.5234 2
