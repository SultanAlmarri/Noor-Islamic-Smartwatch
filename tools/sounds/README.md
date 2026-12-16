# Sound pipeline

Minhad bundles only the set the owner asked for: five Adhan voices, each with its Fajr version (0.27: Makkah, Madinah,
Al-Quds and Egypt are recordings the owner bought with the rights to use them in Minhad, kept in `tools/sounds/owner/`
in this private repository; Dubai is the owner's own pair), each whole and as its opening (exactly the first two takbirs, "Allahu Akbar, Allahu Akbar",
since 0.26), and five alert sounds (0.27, 28 November 2026, replacing 0.26's): real recordings of songbirds and of
real devices' beeps or chimes, each in a full version (about 10–20 s) and a short one (about 1.5–3 s: "chirp chirp",
two beeps) that starts exactly as the full one does. Nothing is generated: every alert sound is a recording whose licence allows redistribution and
use in an app that may become commercial (public domain, CC0, CC BY, CC BY-SA; never NC or ND).
`docs/SOUNDS.md` credits each one; `build_library.py` writes it.

0. **Discovery** — `discover_commons.py` (run by the *Discover Adhan recordings* workflow) lists every Adhan
   recording on Commons with its licence, author, description and length and publishes the list on the `sound-research`
   pre-release, for review. Nothing reaches the app from it directly. `discover_alerts.py` (the same workflow, run by
   hand with `what: alerts`, 0.27) does the same for alert sounds (devices' beeps and chimes, songbirds) and also
   downloads the freely licensed candidates as FLAC to the `sound-research-alerts` pre-release, so they can be judged
   as spectrograms before one is chosen.
1. **Sources** — `adhan_sources.json` lists every recording, of three kinds: `commons` (a Wikimedia Commons file and the
   licence it must have), `url` (a file from an archive that states its licence: the US National Park Service sound
   libraries, which are public domain, or a Freesound upload by its recordist under CC0; the page, author, licence and
   the file's SHA-1 are recorded by hand) and `local` (a recording the owner supplies, kept in `tools/sounds/owner/`,
   with who made it and who holds the rights).
2. **Fetch** — `fetch_commons.py <manifest> <out>` (run by the *Fetch licensed Adhan recordings* workflow on every change
   to the list) checks each source: on Commons the live licence must match the manifest; every file's SHA-1 must
   match. It keeps the audio as FLAC and writes `sources.json` with the attribution data, published with the files on
   the `sound-sources` pre-release. Requests carry a descriptive User-Agent and honour `Retry-After`. (Wikimedia's file
   host answers a cloud session "429 Too Many Requests" at times, for an hour or more: then fetch on GitHub with the
   workflow, never around the limit.)
3. **Library** — `build_library.py <sources_dir> <repo_root> [--keep-whole]` cuts each recording (the cut points are
   in the script), adds short fades, a high-pass (70 Hz for voices; for an alert sound, just below the sound itself),
   one gain (the Adhans to −16 LUFS, less where the true peak would pass −1.5 dBTP; the alert sounds to −17 LUFS, with
   a gentle limiter only if a peak would pass −1.5 dBTP), mono Ogg Vorbis, and writes `assets/sounds` for the phone
   (everything) and the watch (Adhan openings and the alert sounds), `library.json`, the backup alert sound
   (`alerts/src/main/res/raw/noor_backup_adhan.ogg`, a byte copy of the Makkah opening) and `docs/SOUNDS.md`.
   `--keep-whole` leaves the whole Adhans already in the repository as they are (0.26 re-cut only the openings);
   `--keep-adhans` leaves every Adhan file and the backup sound as they are, byte for byte (0.27 replaced only the
   alert sounds). `--only=<id>` renders only that voice (whole and opening) and keeps every other file and the alert
   sounds' library entries as they are (0.30 replaced the Egypt recording this way: its FLAC from `fetch_commons.py`,
   the other recordings' attribution from the `sound-sources` pre-release's `sources.json`). Each alert sound is written twice, `fx_<id>.ogg` (full) and `fx_<id>_short.ogg` (short), on both
   devices, each levelled on its own; `library.json` gives the short one as the entry's `short`, as for the Adhans.

4. **Envelopes** (0.35) — `envelope.py [repo_root]`, run by `build_library.py` at its end: each Adhan's loudness every
   50 ms, eased (quick up, slow down) and set against its own loud phrases, in `app/src/main/assets/voice/<name>.env`
   (about 45 KB for all twenty files): the ringing screen's light swells with the muezzin's phrases from it.
   `EnvelopeAssetsTest` checks that every Adhan has one of its own length.

5. **Phrases** (0.37; 16 December 2026) — `phrase_bounds.py [repo_root] --write` (not run by `build_library.py`):
   where each phrase of each Adhan starts and where the muezzin's voice ends, in `app/src/main/assets/voice/<name>.phr`,
   for the ringing screen's words and "Say". It starts from the breaths the files already have (`phrases.py` found
   them first; do not run that again) and says its method in its own notes; the results, the checks and a table per
   recording are in docs/SOUNDS.md, "Where each phrase is". A sound replaced is a new recording: read its breaths
   again, by measurement and by ear, before it gets words.

`synthesize.py` (Noor's own generated alert sounds up to 0.16) is no longer used: the owner wants no generated sounds.

## Replacing a sound

An alert sound's id is stored in users' settings (a prayer's alert, an alarm, the favourites, on the phone and the
watch). When a sound is replaced, map its old id to the new one in `SoundIds.RENAMED` (`core/prayer`, read wherever
settings are decoded and in `SoundLibrary.byId`) and list the old id in the new entry's `replaces` in `EFFECTS`;
`SoundIdsTest`, `SoundLibraryTest`, `BackupSoundTest` and `DateNavigationTest` check that every old id still finds a
sound.

## Adding a voice from the owner's own recording

Put the file in `tools/sounds/owner/`, add a `local` entry to `adhan_sources.json` (id, path relative to this folder,
name, artist, licence, provenance: who recorded it, where, when, who holds the rights and on what terms), run
`fetch_commons.py`, add an entry to `ADHANS` in `build_library.py` with `owner=True`, its cut points (`full`, `short`,
`short_fade`) and a line on how the opening was found (`how`), and run `build_library.py`.

## How the cut points were chosen

Each recording's band energy (voice band 250–2500 Hz for the Adhans, 50–100 ms frames; the bird's or device's own band
for the alert sounds) was segmented and checked on spectrograms (`ffmpeg showspectrumpic`), which were looked at.

- **Adhan openings (0.26)**: the owner wants exactly the first "Allahu Akbar, Allahu Akbar". Each voice was checked with
  a speech recogniser (faster-whisper, model "medium", Arabic, word times: `pip install faster-whisper`; its model
  downloads from Hugging Face) on the first 40 s: Madinah, Makkah, Dubai and Dubai's Fajr sing the first two takbirs
  in one breath and the next two in the next breath, so the opening is the first breath and ends in the pause after it;
  Egypt sings the first two quickly (4.7 s) and draws the next two out over 16 s, so its opening is the first short
  phrase (the recogniser heard "الله أكبر الله أكبر" in it alone, word confidence 0.6–1.0); until 0.25 Egypt's opening
  held all four takbirs. Each opening starts with a fade of at most 0.2 s just before the voice and ends with a fade of
  0.25–0.3 s in the pause; the exact times and the evidence are in `ADHANS` and in `docs/SOUNDS.md`.
- **Whole Adhans**: cut in the silence before the first phrase and after the last, never inside a phrase.
- **Alert sounds** (0.27): the cleanest stretch (least background, no other bird or noise), cut in the silence before
  the first call or beep, so that the sound starts at once. The short version ends in the silence after the first
  call (or the first two, "chirp chirp"); the full version carries on in the same recording, from the same start, to
  the silence after a later call, so that, repeated by an alarm, it keeps its rhythm. Judged without hearing: band
  energy in 20 ms frames (background floor, loudness of each call above it, gaps), spectrograms that were looked at,
  clipping, and the finished files' loudness and true peak.

Nothing is pitch-shifted, time-stretched, looped, spliced or denoised.
