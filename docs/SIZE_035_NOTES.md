# 0.35: the size of the APKs, a second look (area SIZE)

The owner (7 December 2026): reduce the size "with absolutely zero noticeable things"; for the pictures "store it more
efficiently ... I want you to promise me that there will be no visible effect"; for the sounds "zero quality loss".
So, as in 0.33 (`docs/SIZE_033_NOTES.md`), only changes that leave every decoded pixel and every decoded sample exactly
as they were are applied. Everything else was measured and is listed for the owner, not done.

## Where the space goes (the released 0.34 APKs, `dev-latest`, bytes in the APK)

Phone, 68.95 MB:

| What | MB | Notes |
|---|---|---|
| `assets/sky2` (the real sky: 683 lossy WebP, 6 distance PNGs, the Moon's JPEG, shaders) | 31.3 | land 19.4 (meadow 4.5, ocean 3.9, pnw 3.4, canyon 3.2, arctic 3.2, dunes 1.1), clouds 10.0 (20 sets), night 1.9 (star map 1.4) |
| `assets/sounds` (30 Ogg Vorbis: 5 Adhans × whole/Fajr/openings, 5 alerts × full/short) | 17.7 | mono 44.1 kHz, about 59 kbps, 40 minutes in all |
| `assets/world.bin` (offline places) | 8.2 | being removed by another 0.35 helper |
| `classes.dex` | 3.1 | R8 full mode and resource shrinking already on |
| `assets/medium` (the painted lands) | 2.2 | 35 lossy WebP |
| `assets/tzmap.bin` | 2.0 | gzip (zopfli since 0.33) |
| `resources.arsc` | 1.6 | stored uncompressed (Android requires it); the texts of 11 languages plus the libraries' own texts in ~85 |
| `assets/gazetteer.bin` | 0.9 | |
| fonts (6, compressed) | 0.6 | every weight used |
| everything else (pictures in res, native libraries 60 KB in 4 ABIs, licences) | 1.3 | |

Watch, 11.47 MB: `classes.dex` 3.8 (stored uncompressed, as Android 9+ wants), the watch faces it installs 2.9
(`original.apk` 1.7: its bytes are what Google's validator signed), sounds 1.9 (the Adhan openings and the alert sounds:
**the watch plays them**, through the shared alert engine), gazetteer 0.9, `resources.arsc` 0.8, fonts 0.5.

Nothing is stored twice inside one APK (every file's MD5 compared). Phone and watch share the openings and the alert
sounds, but each APK needs its own copy.

## What was made smaller

| Item | 0.34 | 0.35 | Saved | How | Proof that nothing changes |
|---|---|---|---|---|---|
| the land distance pictures `sky2/land/*/g.png` → `g.webp` (6) | 1,815,236 | 1,483,448 | **331,788 bytes (0.33 MB)** | Lossless WebP (VP8L; libwebp 1.6 at its slowest, best effort, `exact`), by `tools/size/shrink_assets.py`, which refuses to write it unless every pixel reads the same | (1) Android's own decoder (Robolectric native graphics, Android 8.0 and 14) with the renderer's exact options (not premultiplied, ARGB_8888, full size, mutable), `copyPixelsToBuffer`: every byte of every picture identical, old PNG vs new WebP. (2) Chromium's WebGL 2 as the bench loads it (`createImageBitmap`, no premultiplying, no colour conversion, `texImage2D`, read back from the texture): 0 differing bytes of 11.9 million, and the byte sums equal Pillow's. (3) Pillow: identical. (4) The PNGs carried no colour profile or gamma (only an EXIF block with the resolution, and pHYs/oFFs), so no decoder could have treated them differently. (5) `SunSkylineTest` reads the WebP with Android's decoder and passes; `LandDistanceFormatTest` fails if a g.webp is ever lossy or a g.png is left. |

Changed with it: `RealSkyEngine.want` and `tools/sky3d/bench.js` read `g.webp`; `tools/scenery/bake.py` still writes
`g.png` (Blender), then `tools/size/shrink_assets.py` turns it into `g.webp` and removes the PNG (`--check` fails while
a g.png is left); `open_horizon.py`, `fix_distance.py` and `pnw_chain.py` read either and write `g.png`
(`tools/scenery/README.md`).

Measured APKs (`:app:assembleRelease`, `:wear:assembleRelease` of this branch, entry by entry against the released 0.34
APKs): the phone's distance pictures take exactly **331,788 bytes less** (they are stored uncompressed, as every
picture is); the phone APK of plan/035 with this change is 68,662,773 bytes (the rest of its difference from 0.34 is
other 0.35 work: code, shaders, texts; world.bin was still in it). The watch APK is unchanged (11,471,260 bytes): it
carries no sky pictures.

## Looked at again, and nothing left to gain without a change

- **Every picture is read.** As in 0.33: each file under `sky2` matches a name the engine and the bench ask for (the
  land's `a`, `k`, `g`, `m` where `land.json` has a mask, the seasons it names, the Suns `s_l0..7`, `s_r0..7`, `s_top`,
  `s_gl`, `s_gr`; the clouds' `a`, `f`, `k`, `g` and the same Suns plus `s_lu0/1`, `s_ru0/1`; all 20 cloud sets in
  `SkyDirector`), and all of `medium/`. `res/raw/clouds.webp` (the 0.9 sky's clouds, 353 KB) is already dropped from
  the APK by the resource shrinker.
- **The lossy WebP pictures carry nothing but the picture**: no EXIF, XMP or colour-profile chunks (every chunk of all
  718 listed). A lossy WebP cannot be stored smaller without decoding and encoding it again, which changes pixels.
- **Alpha channels** of the 47 WebP with transparency (0.3 MB): already losslessly compressed; a rewrite might save
  some tens of KB. Not worth a hand-made chunk rewriter.
- **The Moon's JPEG** (139 KB, already progressive): a lossless Huffman re-optimisation saves a few KB at most.
- **Sounds: exact digital silence.** Measured on every file: 0 to 0.29 s of exact zeros at the ends, 1.8 s in all
  (≈14 KB). Vorbis cannot be cut without encoding again (lossy), so it stays.
- **Sounds: repacking the Ogg pages** into fewer, larger pages decodes to the very same samples (checked: same MD5 of
  the decoded audio) but saves only 0.3% (≈50 KB in all) and makes seeking coarser: Android seeks to whole pages, and
  `AlertPlayer.seekTo` is used. Not done.
- **Sounds: tags and duplicates**: a 30-byte encoder tag each; no picture; no duplicate within an APK.
- **Native libraries** (60 KB, 4 ABIs): kept; GitHub's emulators are x86_64.

## For the owner to decide (each would change something, so not done)

1. **The libraries' own texts in languages Minhad does not speak** (`androidResources.localeFilters` limited to
   Minhad's 11 languages): about 4,800 texts from AndroidX, Material and Play services in ~75 other languages, roughly
   0.25 MB of `resources.arsc` (stored uncompressed; estimated from the resource table of the 0.34 APK, not built). What would change: on a phone set to, say, Japanese, the few
   library texts (TalkBack's spoken labels such as "Selected", a bottom sheet's "Dismiss", Play services' "Update"
   prompt) would be in English like the rest of Minhad instead of in Japanese.
2. **Re-encoding the sky pictures at a lower WebP quality**: the bakes' lossless originals are not kept, so this
   would compress already-compressed pictures a second time. Measured on 30 pictures chosen at random (1.14 MB):
   quality 60 → 27% smaller (≈7.9 MB off the 29 MB of WebP), SSIMULACRA2 median 78.7 (worst 65.9); quality 50 → 33%
   (≈9.7 MB), median 77.0 (worst 58.7); quality 40 → 41% (≈11.9 MB), median 71.3 (worst 49.8). On that scale 90 and
   above is "visually lossless"; these scores mean differences a careful eye can see. Re-encoding some pictures at
   quality 60 even made them *larger* (a second generation). Not recommended.
3. **Sounds at a lower Vorbis quality** (still Ogg Vorbis, so it plays everywhere it plays now): from q3 (≈59 kbps,
   at the edge of what listening tests call transparent for Vorbis) to q1 saves about 20% (≈3.5 MB), to q0 about 35%
   (≈6 MB) on the phone (measured on two Adhans, encoded again from the shipped files). Lower Vorbis qualities are where listening tests start to hear artefacts (pre-echo, a
   "watery" top end) on voice with reverberation, which is what an Adhan is. Not recommended.
4. **Opus instead of Vorbis**: rejected (compatibility). It would have saved 3.3 MB at 48 kbps to 8.1 MB at 32 kbps on
   the phone and 0.5–0.9 MB on the watch, but Android plays Opus in an Ogg file only from Android 10, and Minhad
   supports Android 8; an Adhan that fails to sound is the worst possible bug.

## Not tested

- No phone or watch in this session: the proof is the decoded bytes in Android's decoder under Robolectric (the
  same Skia/libwebp code the phone runs), in Chromium's WebGL, and in Pillow; the unit tests; and release builds.
