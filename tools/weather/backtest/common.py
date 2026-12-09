"""Shared settings and helpers for the Gulf forecast backtest (plain Python, standard library only)."""
import json
import os
import time
import urllib.error
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(HERE, "data")
UA = "Minhad/0.36 (minhad.app@gmail.com)"

# ICAO -> (GHCNh id, WMO id, name, airport lat, lon). Coordinates from NOAA's station lists.
STATIONS = {
    "OMDB": ("AEI0000OMDB", "41194", "Dubai International", 25.2550, 55.3643),
    "OMAA": ("AEI0000OMAA", "41217", "Abu Dhabi (Zayed) International", 24.4330, 54.6511),
    "OMDW": ("AEI0000OMDW", "none (ISD 411945-99999)", "Dubai Al Maktoum International", 24.8861, 55.1722),
    "OMSJ": ("AEI0000OMSJ", "41196", "Sharjah International", 25.3286, 55.5172),
}

START = "2024-01-01"
END = "2026-12-08"
YEARS = (2024, 2025, 2026)


LAST_HEADERS = {}  # headers of the last successful response (Open-Meteo reports its rate-limit cost)


def http_get(url, dest, tries=3, timeout=600, wait=30, max_wait_429=2400):
    """Fetch url to dest (atomically).

    - HTTP 429 ("not now"): wait and back off (doubling, at most 10 minutes per wait, at most `max_wait_429`
      seconds in all), then give up.
    - Server errors and timeouts: up to `tries` attempts with the same doubling wait.
    - Other HTTP errors (a bad model id, ...): no retry.
    On giving up, writes dest + ".error" so a rerun skips it until that file is deleted. Never loops forever.
    """
    last = None
    attempt = 0
    waited_429 = 0
    w429 = 60
    while True:
        req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Encoding": "identity"})
        try:
            with urllib.request.urlopen(req, timeout=timeout) as r:
                body = r.read()
                LAST_HEADERS.clear()
                LAST_HEADERS.update({k.lower(): v for k, v in r.headers.items()})
            tmp = dest + ".part"
            with open(tmp, "wb") as f:
                f.write(body)
            os.replace(tmp, dest)
            return True
        except urllib.error.HTTPError as e:
            last = "HTTP %d %s" % (e.code, e.read()[:300])
            if e.code == 429:
                if b"Daily" in last.encode() or "Daily" in last:
                    raise SystemExit("Open-Meteo's daily limit is reached; rerun tomorrow (files already fetched are kept).")
                if "Hourly" in last:
                    print("  hourly limit reached; waiting 20 minutes", flush=True)
                    time.sleep(1200)
                    continue
                if waited_429 + w429 > max_wait_429:
                    break
                print("  %s; waiting %d s" % (last, w429), flush=True)
                time.sleep(w429)
                waited_429 += w429
                w429 = min(w429 * 2, 600)
                continue
            if e.code < 500:
                break
        except Exception as e:  # timeout or network hiccup
            last = repr(e)
        attempt += 1
        if attempt >= tries:
            break
        print("  %s; waiting %d s" % (last, wait), flush=True)
        time.sleep(wait)
        wait *= 2
    with open(dest + ".error", "w", encoding="utf-8") as f:
        f.write(str(last))
    return False


def load_json(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)
