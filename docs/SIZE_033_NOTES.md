# 0.33: the size of the APKs (area SIZE)

The owner (30 November 2026): "the size of the app, 70 megabytes, it's a bit much, optimize that without having any
effect on the app". So every change here is lossless: the apps read the same bytes, the same places, the same pixels
and the same sounds as 0.32. Anything that would change what is seen or heard is listed at the end for the owner instead.

## What was made smaller

| Item | 0.32 | 0.33 | Saved | How | Why nothing changes |
|---|---|---|---|---|---|
| `app/.../assets/world.bin` (839,301 offline places) | 9,082,869 | 8,157,436 | **925 KB** | Re-encoded as "NWP2" (`tools/geo/worldbin.py`): the same columns, but latitude, longitude, population and elevation stored as byte planes instead of varints, kind as plain bytes, and the gzip made by zopfli | `WorldBinTest`: 839,301 places and the CRC-32 over every name, region, coordinate, population, zone, elevation and kind equals the value of 0.32's file (read by the NWP1 reader, the same test passed on the 0.32 file). `verify_same.py` compares every stored column with 0.32's. |
| land distance pictures `sky2/land/*/g.png` (6) | 2,417,222 | 1,815,236 | **602 KB** | oxipng (libdeflate level 12), every reduction off: still 8-bit RGB, not interlaced, the same ancillary chunks | Every pixel of every channel compared with 0.32's (`shrink_assets.py`, `verify_same.py`); same IHDR. `SunSkylineTest` (its own PNG reader) passes. |
| `shared/.../assets/gazetteer.bin` (phone **and watch**) | 983,135 | 896,827 | **86 KB** each APK | zopfli gzip | The decompressed bytes are identical. |
| `app/.../assets/tzmap.bin` | 2,069,061 | 2,047,527 | **22 KB** | zopfli gzip | The decompressed bytes are identical. |
| `sky2/land/ocean/m.webp` | 6,458 | removed | 6 KB | Never read: the engine (`RealSkyEngine.want`, line 137 and 957) and the bench (`bench.js` 299) read `m` only when `land.json` says `"mask": true`; the ocean's says false. | Nothing ever opened it. |
| watch: `assets/faces/horizon_gold.apk` | 123,393 (117 KB in the APK) | removed | **117 KB** | It was byte for byte `assets/default_watchface.apk` (the face Wear OS installs itself). `build_pushed_face.py` now moves it there instead of copying; `FacePush.Catalogue.assetPath` reads the default face from there. | The same bytes and the same validation token; `FaceAssetsTest` opens every face of the catalogue from the built assets and checks the duplicate is gone. |

Measured APKs (`:app:assembleRelease`, `:wear:assembleRelease` of this branch, entry by entry against the released
0.32 APKs, which this machine's 0.32 build reproduces to the byte in size):

- **phone: 70,002,883 → 68,360,004 bytes (−1.64 MB)**: world.bin −926 KB, g.png −602 KB, gazetteer −86 KB,
  tzmap −22 KB, ocean mask −6 KB (classes.dex +0.6 KB: the NWP2 reader and the digest).
- **watch: 11,426,715 → 11,222,912 bytes (−0.20 MB)**: faces/horizon_gold.apk −117 KB, gazetteer −86 KB.

Loading time: world.bin, read on the JVM 6 times each in one process: 0.32's file 356–483 ms, the NWP2 file 177–220 ms
(byte planes are read with one `readFully` instead of 2.5 million varint calls): about twice as fast. Not measured on a
phone (no device in this session).

## The tools keep it so

- `tools/geo/build_world.py` writes NWP2 directly (through `worldbin.write_nwp2`); `build_timezones.py` and
  `build_gazetteer.py` gzip through `worldbin.gzip_best` (zopfli when `pip install zopfli` is done, level 9 otherwise).
- `tools/size/shrink_assets.py` packs the gzip files and the g.png pictures again after they are made again (Blender's
  PNG writer is a quarter larger than it need be), checks the result reads the same, and `--check` fails if a file is
  still more than 1% larger than it could be. `tools/scenery/README.md` says to run it after a bake.
- `tools/size/verify_same.py [<commit>]` compares each changed file with 0.32.0's (from git): decoded bytes, places, pixels.
- The app still reads NWP1 (the reader accepts both), so an old world.bin keeps working.

## Looked at, and left as it is

- **Lossy WebP pictures** (672 files, 27.5 MB: the land and cloud pictures under every Sun, the painted lands, the night
  sky): they cannot be re-encoded without changing pixels, and every one is read. I traced every loader: the land reads
  `a`, `k`, `g`, `m` (with a mask), `a_/k_<season>` (the seasons `land.json` names) and `s_l0..7`, `s_r0..7`, `s_top`,
  `s_gl`, `s_gr` (`LightWeights.of`, `want`); the clouds `a`, `f`, `k`, `g` and the same Suns plus `s_lu0/1`, `s_ru0/1`
  (Suns under the horizon); all 20 cloud sets are in `SkyDirector.SETS`; the painted lands' seven lights are
  `PaintedLand.STATES` for five sceneries. Every file present matches one of these, except the ocean's mask (removed).
- **Alpha channels** in the 47 lossy WebP with alpha: 541 KB in all, already losslessly compressed; recompressing them
  alone might save some tens of KB and needs a hand-made WebP chunk rewriter. Not worth the risk.
- **Lossless WebP for g.png** would save a further 330 KB, but g.png is read and written by `SunSkylineTest`'s own PNG
  reader, `bench.js`, `bake.py`, `open_horizon.py`, `fix_distance.py` and `pnw_chain.py`: too many places to change for
  that.
- **Sounds** (17.7 MB phone, 2.1 MB watch): the owner's purchased recordings, Ogg Vorbis. Their tags are a few bytes
  (an encoder string, no pictures); the codebooks (needed) and the Ogg page headers (173 KB, 1%) are all there is to
  strip. Repacking pages would save perhaps 80 KB and touches seeking; not done. No lossy re-encoding (the owner's rule).
- **classes.dex** (2.7 MB compressed): R8 full mode is already on (AGP 8.10 default) with `proguard-android-optimize`.
  The only unobfuscated library code kept is DataStore's protobuf (its own consumer rules). Nothing safe to gain.
- **xz/LZMA for the data files** would save another ~1.9 MB (world 7.9 MB, tzmap 1.5, gazetteer 0.76 at xz -9e) but
  Android has no LZMA decoder: a Java one adds ~100 KB of code and decodes 21 MB several times slower than the
  platform's native inflate, so searching places would start later. Not done.
- **tzmap.bin as separate x/y streams**: 43 KB at most. Not worth a format change.
- **Fonts**: every weight of IBM Plex Sans Arabic is used (`Type.kt`, `FontWeight.Light` … `Bold` all appear); subsetting
  them would drop glyphs place names may need.
- **META-INF/kotlin metadata files**: 31 KB, including licence notices. Left.
- **Native libraries**: 4 ABIs, 66 KB in all. Kept (as asked).
- **The watch's inner face APKs** (original.apk 1.7 MB, 15 Studio faces): their bytes are what Google's validator signed
  tokens for; repacking them changes the tokens. Left as the build makes them.

## For the owner to decide (each would change something, so not done)

1. **Keep only English and Arabic in the libraries' texts** (`androidResources.localeFilters += listOf("en", "ar")`):
   the libraries (AppCompat, Compose, Material, Play services) bring their own texts in about 85 languages, though the
   app speaks two. Measured: resources.arsc 996 KB → 307 KB, the phone APK **−689 KB** more (68.36 → 67.67 MB). What would change: with the phone in another
   language (French, say) and Minhad set to follow the system, the few texts that come from the libraries (for example
   spoken descriptions for TalkBack and the date and time pickers' labels) would be in English, like the rest of
   Minhad, instead of in French. Also `en-GB`/`en-AU` spellings in those library texts would become US English.
2. **Compress the watch app's code** (`packaging { dex { useLegacyPackaging = true } }` in `wear`): the watch's
   classes.dex (3.76 MB) is stored uncompressed, Google's default for Android 9+ so the watch can run it in place.
   Compressed, the watch APK would be about 1.8 MB smaller to download, but the watch would then keep a second,
   unpacked copy of the code after installing, so it would take **more** room on the watch. I recommend leaving it.

## Not tested

- No phone or watch in this session: everything above was checked by comparing bytes, places and pixels, by the unit
  tests and by release builds. The loading time was measured on the JVM, not on a phone.
- Watch Face Push with the default face read from `default_watchface.apk`: the bytes and token are the same as before,
  and the Robolectric test opens it, but no watch has installed it from there.
