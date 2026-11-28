"""(0.20) The medium graphics' pictures on the scenery cards (Settings -> Home scenery), made with the bench from the
app's own shaders (the layered land) and clouds: each scenery on a fine afternoon in Dubai, without the path, the marks or the text, framed as the
high graphics' cards are (560 x 420, the horizon 62 % down, the whole width of a phone).

    cd tools/skybench
    python3 cards.py scenes          # writes cards.json
    NODE_PATH=$(npm root -g) node run.js cards.json cards_out
    python3 cards.py crop            # writes ../../app/src/main/res/drawable-nodpi/scenery_medium_<id>.webp

The low graphics' pictures come from the app's own code in a software render (SceneryCardPicturesTest)."""
import json, os, sys
from PIL import Image
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "medium"))
import rim as RIM   # (0.27) PaintedLand.dropOf: a painting set lower than painted

# The scenery cards (Biome ids) and the 0.9 sky's terrain for each (Terrain.of(Biome)).
CARDS = [("dunes", "dunes"), ("pnw", "forest"), ("arctic", "arctic"), ("ocean", "sea"), ("meadow", "hills"), ("canyon", "canyon")]
DXB = {"lat": 25.2048, "lon": 55.2708, "tz": 4}
DEN = 1.5
W_DP, H_DP, HORIZON_DP = 412, 560, 380   # (0.22: 560 tall, so the page's fade at the foot stays out of the card)
# (0.22) The painted sceneries (PaintedLand.idOf): drawn from their pictures in assets/medium, as the app does.
PAINTED = {"pnw": "pnw", "arctic": "arctic", "ocean": "ocean", "meadow": "meadow", "canyon": "canyon"}

if sys.argv[1:2] == ["scenes"]:
    out = [dict(name=f"card_{cid}", place=DXB, date="2026-11-04", fraction=(15 * 60 + 40) / 1440, terrain=t, dunes=t == "dunes",
                seed=5, landSeed=78, weatherType=1, density=DEN, skyScale=0.6, wDp=W_DP, hDp=H_DP, horizonDp=HORIZON_DP,
                **({"painted": PAINTED[cid]} if cid in PAINTED else {}), arcTopDp=150, topDp=40, time=40, hijriDay=14, pathAlpha=0, marksAlpha=0, text=False,
                # (0.20) A fair afternoon's clouds (the real sky's baked sets, as the app shows them: SetClouds).
                legs=[dict(set="hi_wisps", offset=8, weight=1, turned=False), dict(set="lo_few", offset=-6, weight=1, turned=False)]) for cid, t in CARDS]
    # (0.27) As the app draws them: the meadow set lower (PaintedLand.dropOf), the Ocean's waves (PaintedSea, meta.json "sea").
    for sc in out:
        pid = sc.get("painted")
        if pid:
            meta = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../app/src/main/assets/medium", pid, "meta.json")))
            sc["paintedDrop"] = RIM.DROP.get(pid, 0.0)
            if "sea" in meta: sc["sea"] = meta["sea"]
    json.dump(out, open("cards.json", "w"))
elif sys.argv[1:2] == ["crop"]:
    res = os.path.join(os.path.dirname(__file__), "../../app/src/main/res/drawable-nodpi")
    only = sys.argv[2:]   # (0.27) e.g. "crop ocean meadow dunes": only the cards whose scenery changed
    for cid, _ in CARDS:
        if only and cid not in only: continue
        im = Image.open(f"cards_out/card_{cid}.png").convert("RGB")
        w = im.width; hy = HORIZON_DP * DEN
        sh = w * 420 / 560; top = max(0, hy - sh * 0.62)
        im.crop((0, int(top), w, int(top + sh))).resize((560, 420), Image.LANCZOS).save(os.path.join(res, f"scenery_medium_{cid}.webp"), "WEBP", quality=86)
        print(cid)
else:
    print(__doc__)
