"""Download NOAA GHCNh hourly observations (one station, one year per request).

GHCNh is NCEI's successor to ISD (global-hourly); ISD's Access Data Service stops at 24 August 2025 for the UAE
stations, GHCNh continues to the present and carries the same reports (METAR, SYNOP) with quality codes and the
raw METAR text. Files land in data/obs/GHCNh_<id>_<year>.psv. Existing files are kept unless --refresh.
"""
import os
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # the embeddable Python does not add it
from common import DATA, STATIONS, YEARS, http_get

BASE = "https://www.ncei.noaa.gov/oa/global-historical-climatology-network/hourly/access/by-year/%d/psv/GHCNh_%s_%d.psv"


def main():
    refresh = "--refresh" in sys.argv
    want = [a for a in sys.argv[1:] if not a.startswith("--")] or list(STATIONS)
    out = os.path.join(DATA, "obs")
    os.makedirs(out, exist_ok=True)
    for icao in want:
        gid = STATIONS[icao][0]
        for y in YEARS:
            dest = os.path.join(out, "GHCNh_%s_%d.psv" % (gid, y))
            # The current year is still growing: refetch it when asked.
            if os.path.exists(dest) and not refresh:
                print("have", dest)
                continue
            url = BASE % (y, gid, y)
            print("get", url, flush=True)
            ok = http_get(url, dest)
            print("  ok" if ok else "  FAILED", flush=True)
            time.sleep(2)


if __name__ == "__main__":
    main()
