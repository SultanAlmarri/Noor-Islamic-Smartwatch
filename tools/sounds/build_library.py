#!/usr/bin/env python3
"""Builds Minhad's bundled sound library from the verified sources.

The library is the set the owner asked for: an Adhan voice for each of a few places (the whole Adhan and its opening,
exactly the first "Allahu Akbar, Allahu Akbar", 27 November 2026) and five alert sounds, each in a full and a short
version (0.27, 28 November 2026: birds that chirp, bells and a beep; see EFFECTS; the owner: "I don't want any AI
generated sounds. I want actual sound effects"). Nothing is synthesised or generated: every sound is a recording,
credited in docs/SOUNDS.md, which this script writes.

Inputs
  <sources_dir>  output of fetch_commons.py (FLAC files + sources.json): Wikimedia Commons files, files from licensed
                 archives (US National Park Service, Freesound) and the owner's own recordings (tools/sounds/owner)
Outputs
  app/src/main/assets/sounds/   every file + library.json                                (phone)
  wear/src/main/assets/sounds/  Adhan openings + every alert sound + library.json
                                (watch; whole Adhans are sent from the phone on demand)
  alerts/src/main/res/raw/noor_backup_adhan.ogg   the default Adhan's opening, byte for byte (BackupSoundTest)
  docs/SOUNDS.md                attribution and the exact edits made to each recording
  app/src/main/assets/voice/    (0.35) each Adhan's loudness, for the ringing screen's light (envelope.py)

Edits are limited to: keeping only the wanted part (cut in silence or in a pause, never inside a sound), a short
fade-in/out, a high-pass (70 Hz for voices; for the alert sounds, below the sound itself, to take away rumble), one
gain to the target loudness, mono, Ogg Vorbis; for the alert sounds only, where one gain would push a short peak past
the limit, a gentle peak limiter. Nothing is pitch-shifted, sped up, looped, spliced or denoised. Cut points were found
from each recording's band energy, spectrograms and, for the Adhan openings, a speech recogniser (tools/sounds/README.md).

usage: build_library.py <sources_dir> <repo_root> [--keep-whole | --keep-adhans | --only=<id>[,<id>...]]
  --keep-whole   do not render the whole Adhans again: keep the files already in the repository (their lengths are
                 read from them). Used in 0.26, which re-cut only the openings and replaced the alert sounds.
  --keep-adhans  keep every Adhan file already in the repository, whole and opening, on the phone and the watch, and
                 the backup sound, byte for byte (Ogg Vorbis encoding is not byte-identical between runs): only the
                 alert sounds, library.json and docs/SOUNDS.md are written. Used in 0.27, which replaced the alert
                 sounds alone.
  --only=<ids>   render only these Adhans (ids as in ADHANS, e.g. --only=egypt), whole and opening; every other file
                 stays byte for byte: the other Adhans, the backup sound (unless the default Adhan is listed) and the
                 alert sounds, whose library entries are read from the library.json already in the repository. The
                 sources directory then needs the listed recordings' FLAC files and a sources.json naming every
                 recording (the alert sounds' credits come from it). Used in 0.30, which replaced the Egypt recording.
"""
import json
import os
import shutil
import subprocess
import sys

# Every cut is (start_s, end_s) in the original recording.
#   "full"  the whole Adhan (None when the recording does not hold it: the entry is then its opening only).
#   "full_fade" (fade-in, fade-out) of the whole Adhan, in seconds (default 0.25, 1.5).
#   "short" the opening: exactly the first two takbirs, "Allahu Akbar, Allahu Akbar", ending in the pause after the
#           second, never cut through a sound. Found per voice from the voice band's energy (250-2500 Hz, 50 ms frames),
#           spectrograms and a speech recogniser (faster-whisper "medium", Arabic, word times; its times run late in
#           long melismas, so the phrase boundaries come from the energy); see "How the openings were cut" in
#           docs/SOUNDS.md.
#   "short_fade" (fade-in, fade-out) of the opening, in seconds.
#   "purchased" a recording the owner bought with the rights to use it in Minhad (0.27): credited as licensed to
#           Minhad, with no muezzin named (the files do not say who sings; the tags some carry are quoted in the
#           manifest's provenance, not shown as fact).
#   "keep"  the files already in the repository stay byte for byte (Ogg encoding is not byte-identical between runs).
# 0.27 (28 November 2026): the owner bought eight Adhan recordings (Makkah, Madinah, Al-Quds and Egypt, each with its
# Fajr version) and wants them to replace the Commons and Freesound voices; Dubai stays his own pair. The cities are
# the owner's; the Fajr versions were told apart by the recogniser hearing "الصلاة خير من النوم" in exactly these four.
PURCHASED = "Licensed to Minhad (purchased by the owner, November 2026)"
ADHANS = [
    dict(id="makkah", src="makkah", fajr=False, owner=True, purchased=True,
         title_en="Makkah", title_ar="مكة", place_en="Licensed recording", place_ar="تسجيل مرخّص",
         region="haramain", country_en="Saudi Arabia", country_ar="السعودية", year=None,
         full=(0.6, 201.0), full_fade=(0.1, 0.3), short=(0.6, 15.3), short_fade=(0.1, 0.3),
         how=("One breath, 0.8-12.05 s, its echo fading until 15.5 s; the recogniser heard \"الله أكبر الله أكبر\" "
              "in it, and again in the next breath (15.7-27.35 s), then the first shahada. The opening ends in the "
              "pause, 50 dB below the voice."),
         note_en=None, note_ar=None),
    dict(id="makkah_fajr", src="makkah_fajr", fajr=True, owner=True, purchased=True,
         title_en="Makkah", title_ar="مكة", place_en="Licensed recording · Fajr", place_ar="تسجيل مرخّص · الفجر",
         region="haramain", country_en="Saudi Arabia", country_ar="السعودية", year=None,
         full=(2.8, 252.0), full_fade=(0.2, 1.0), short=(2.8, 16.95), short_fade=(0.2, 0.3),
         how=("One breath, 3.4-13.6 s, its echo fading until 17.0 s; the recogniser heard \"الله أكبر الله أكبر\" "
              "in it and in the next breath (17.25-28.8 s). The recording carries a room's hiss and echo about 30 dB "
              "below the voice."),
         note_en=None, note_ar=None),
    dict(id="madinah", src="madinah", fajr=False, owner=True, purchased=True,
         title_en="Madinah", title_ar="المدينة", place_en="Licensed recording", place_ar="تسجيل مرخّص",
         region="haramain", country_en="Saudi Arabia", country_ar="السعودية", year=None,
         full=(0.0, 208.9), full_fade=(0.02, 0.8), short=(0.0, 18.05), short_fade=(0.02, 0.25),
         how=("The voice starts with the recording. One breath, 0.15-15.1 s, its echo fading until 18.0 s; the "
              "recogniser heard \"الله أكبر الله أكبر\" in it and again in the next breath (18.4-33.75 s)."),
         note_en=None, note_ar=None),
    dict(id="madinah_fajr", src="madinah_fajr", fajr=True, owner=True, purchased=True,
         title_en="Madinah", title_ar="المدينة", place_en="Licensed recording · Fajr", place_ar="تسجيل مرخّص · الفجر",
         region="haramain", country_en="Saudi Arabia", country_ar="السعودية", year=None,
         full=(0.9, 307.6), full_fade=(0.1, 0.4), short=(0.9, 22.05), short_fade=(0.1, 0.3),
         how=("One breath, 1.55-17.95 s, its echo fading until 22.1 s; the recogniser heard \"الله أكبر الله أكبر\" "
              "in it and in the next breath (22.35-40.75 s)."),
         note_en=None, note_ar=None),
    dict(id="alquds", src="alquds", fajr=False, owner=True, purchased=True,
         title_en="Al-Quds", title_ar="القدس", place_en="Licensed recording", place_ar="تسجيل مرخّص",
         region="middle_east", country_en="Palestine", country_ar="فلسطين", year=None,
         full=(0.0, 184.2), full_fade=(0.02, 0.3), short=(0.0, 16.3), short_fade=(0.02, 0.3),
         how=("The voice starts with the recording. One breath, 0.15-13.95 s, its echo fading until 16.3 s; the "
              "recogniser heard \"الله أكبر الله أكبر\" in it and again in the next breath (16.65-32.65 s). The "
              "purchased file stops 0.3 s after the last phrase."),
         note_en=None, note_ar=None),
    dict(id="alquds_fajr", src="alquds_fajr", fajr=True, owner=True, purchased=True,
         title_en="Al-Quds", title_ar="القدس", place_en="Licensed recording · Fajr", place_ar="تسجيل مرخّص · الفجر",
         region="middle_east", country_en="Palestine", country_ar="فلسطين", year=None,
         full=(0.7, 245.2), full_fade=(0.1, 0.3), short=(0.7, 26.3), short_fade=(0.1, 0.3),
         how=("Not certain, for a person to check by ear: the first breath (1.0-5.85 s) is short, and the recogniser "
              "heard one \"الله أكبر\" in it, with a single long vowel on \"Allah\" and no break inside; the second "
              "breath (8.8-25.75 s), with no pause in it, it heard as \"الله أكبر الله أكبر\". So the first two "
              "takbirs end inside the second breath, where the opening cannot be cut; the opening is both breaths "
              "and ends in the pause after the second (26.0-29.3 s), before the first shahada."),
         note_en=None, note_ar=None),
    dict(id="egypt", src="egypt", fajr=False, owner=True, purchased=True,
         title_en="Egypt", title_ar="مصر", place_en="Licensed recording", place_ar="تسجيل مرخّص",
         region="africa", country_en="Egypt", country_ar="مصر", year=None,
         # 0.30 (29 November 2026): the owner's newly bought recording replaced the first one (0.27: 0.45-199.03 s,
         # opening 0.45-13.9 s). The recogniser heard the twelve phrases of the usual Adhan and no "الصلاة خير من
         # النوم": the four takbirs in two breaths, the first two quickly (0.3-3.35 s), the next two drawn out
         # (3.95-19.1 s), and twelve breaths in all to "لا إله إلا الله" (163.6-179.55 s); digital silence from 182.25 s.
         full=(0.2, 182.2), full_fade=(0.05, 1.0), short=(0.2, 3.88), short_fade=(0.05, 0.25),
         how=("Egypt sings the first two takbirs quickly, in one short breath (0.3-3.35 s), and draws the next two "
              "out over the next (3.95-19.1 s): the recogniser heard \"الله أكبر الله أكبر\" in the first breath "
              "alone (word confidence 0.65-1.0). Between the two the voice's echo falls to about 30 dB below it "
              "(3.84-3.94 s), and the opening ends there, 0.08 s before the next breath. The recording, bought by "
              "the owner on 29 November 2026 to replace the first Egypt file, is a 16 kbit/s MP3 whose sound stops at "
              "about 5.5 kHz."),
         note_en=None, note_ar=None),
    dict(id="egypt_fajr", src="egypt_fajr", fajr=True, owner=True, purchased=True,
         title_en="Egypt", title_ar="مصر", place_en="Licensed recording · Fajr", place_ar="تسجيل مرخّص · الفجر",
         region="africa", country_en="Egypt", country_ar="مصر", year=None,
         full=(1.1, 292.2), full_fade=(0.1, 0.5), short=(1.1, 15.6), short_fade=(0.1, 0.4),
         how=("One breath, 1.35-14.4 s, then 10.7 s of quiet before the next (25.15-38.2 s); the recogniser heard "
              "\"الله أكبر الله أكبر\" in each. The opening ends 1.2 s into the quiet."),
         note_en=None, note_ar=None),
    # The owner's own recordings (16 November 2026). Their whole versions were made by hand that day with these edits
    # ("silence trimmed at both ends"); the cut points below reproduce them to within a few hundredths of a second.
    dict(id="dubai", src="dubai", fajr=False, owner=True, keep=True,
         title_en="Dubai", title_ar="دبي",
         place_en="Abdulrahman Al-Hindi", place_ar="عبد الرحمن الهندي",
         region="gulf", country_en="United Arab Emirates", country_ar="الإمارات", year=2026, categories=["renowned"],
         full=(0.79, 129.24), short=(0.76, 12.8), short_fade=(0.05, 0.3),
         how=("One breath, 0.8-11.3 s, its echo fading until 13.1 s; the recogniser heard \"الله أكبر الله أكبر\" in "
              "it and in the next breath (13.2-23.6 s), then the two shahadas. The opening ends in the echo, 25 dB "
              "below the voice."),
         note_en=None, note_ar=None),
    dict(id="dubai_fajr", src="dubai_fajr", fajr=True, owner=True, keep=True,
         title_en="Dubai", title_ar="دبي",
         place_en="Abdulrahman Al-Hindi · Fajr", place_ar="عبد الرحمن الهندي · الفجر",
         region="gulf", country_en="United Arab Emirates", country_ar="الإمارات", year=2026,
         categories=["renowned", "fajr"],
         full=(0.1, 183.79), short=(0.08, 11.85), short_fade=(0.05, 0.25),
         how=("One breath, 0.15-10.3 s, its echo fading until 11.9 s; the recogniser heard \"الله أكبر الله أكبر\" "
              "in it and in the next breath (12.0-20.6 s), then the two shahadas."),
         note_en=None, note_ar=None),
]

# Places the owner asked for that have no recording here yet, and why (shown in docs/SOUNDS.md). 0.27: none (the
# purchased Al-Quds Adhan filled the last one).
MISSING = []

# The Adhan recordings bundled until 0.26 and replaced in 0.27 by the purchased ones of the same city (same ids, so a
# choice of "Makkah" plays the new Makkah); listed in docs/SOUNDS.md so their history stays readable.
RETIRED_ADHANS = [
    ("adhan.makkah", "Makkah", "Maghrib at al-Masjid al-Haram, 25 February 2012 (3omar Faruq, Wikimedia Commons, CC BY 3.0)"),
    ("adhan.madinah", "Madinah", "the Prophet's Mosque (ejaz215, Freesound via Wikimedia Commons, CC BY 3.0)"),
    ("adhan.egypt", "Egypt", "a rooftop at Khan el-Khalili, Cairo (3bagbrew, Freesound, CC0)"),
    ("adhan.alquds", "Al-Quds", "no recording until 0.27: the voice waited for the user's own"),
]

# 0.27 (28 November 2026): five alert sounds, each a real recording in a full and a short version. The owner, on
# hearing 0.26's: "I really don't like your options here ... Replace them with actual good sounds that will alert me
# for the prayer time"; "it should be a switch just like the adhan ... the entire alert or ... a short alert"; "choose
# one which has a bird chirping 2 times, like chirp chirp. And of course, the long version would have the bird
# chirping for a longer time." Earlier: "short alerts, like beep beep ... birds chirp chirp"; no AI-made sound, no
# music. Two birds, two bells and one beep; every one was judged without hearing (README: band energy, spectrograms,
# envelope, clipping, the finished files' loudness and true peak).
#   "full"            (start_s, end_s) in the original: the whole alert
#   "short"           (start_s, end_s): the same start, ending in the silence (or the ring's tail) after the first call
#   "fade"            (fade-in, fade-out of the full version) in seconds; "short_fade_out" the short one's fade-out
#   "highpass"        Hz, below the sound itself
#   "replaces"        the ids of earlier sounds whose users get this one (SoundIds.RENAMED in core/prayer must agree):
#                     0.26's and 0.18's, each mapped in one step
EFFECTS = [
    dict(id="sparrow", src="sparrow_crimea", category="bird", replaces=["fx.chickadee", "fx.birds"],
         title_en="Sparrow", title_ar="عصفور الدوري",
         place_en="A house sparrow, Crimea", place_ar="عصفور دوري، القرم",
         full=(0.2, 8.65), short=(0.2, 2.2), fade=(0.05, 0.3), short_fade_out=0.2, highpass=1500,
         note_en="A house sparrow: “chirp, chirp”; the full version keeps chirping.",
         note_ar="عصفور دوري يزقزق مرتين، والنسخة الكاملة تواصل الزقزقة.",
         how=("The owner's “chirp chirp” bird. Single calls, each about 0.3 s with a short natural tail, 1.2–2 s apart "
              "(0.30, 1.52, 3.50, 4.94, 6.34 and 7.90 s), 52–55 dB above the background (the quietest of the 26 house "
              "sparrow recordings examined; a 96 kHz original). Short: the first two calls, ending in the silence "
              "after the second (0.2–2.2 s). Full: the first six, ending 0.4 s after the sixth; the recording goes on "
              "to 16.4 s, but from 8.9 s other birds can be heard faintly behind it (25–30 dB down), so the cut stops "
              "before them.")),
    dict(id="wren", src="wren_romo", category="bird", replaces=["fx.pip_pip", "fx.rooster"],
         title_en="Wren", title_ar="صعو المنازل",
         place_en="A house wren, Rocky Mountain National Park", place_ar="صعو المنازل، متنزه جبال روكي الوطني",
         full=(23.6, 38.4), short=(23.6, 25.35), fade=(0.05, 0.3), short_fade_out=0.15, highpass=1500,
         note_en="A house wren's bubbling song: a short burst, then the full song again and again.",
         note_ar="تغريد صعو المنازل المتدفّق: دفقة قصيرة، ثم الأغنية كاملة مرة بعد مرة.",
         how=("The cleanest songbird of the Rocky Mountain library: the background 66 dB below the songs, no other "
              "bird. Songs at 3.0, 11.3, 17.5, 23.7 (a short one, 1.3 s), 27.3 and 35.0 s. Short: the short song, "
              "23.74–25.08 s, cut 0.14 s before it and 0.27 s after it. Full: from the same start through the songs at "
              "27.3 and 35.0 s, ending 0.3 s after the last one.")),
    dict(id="handbell", src="bell_mini_2", category="bell", replaces=["fx.beeps", "fx.rain"],
         title_en="Hand bell", title_ar="جرس يدوي",
         place_en="A small hand bell, rung", place_ar="جرس يدوي صغير يُقرع",
         full=(0.35, 15.4), short=(0.35, 3.0), fade=(0.02, 0.8), short_fade_out=0.5, highpass=300,
         note_en="A small bell rung by hand, “ting-a-ling”, a few times.",
         note_ar="جرس صغير يُقرع باليد بضع مرات.",
         how=("A miniature bell recorded with a Zoom H1n, rung in short bursts of two to four strikes every 3–4 s "
              "(0.43, 5.38, 8.50 and 12.28 s), the room 60 dB below them. Short: the first burst and the start of "
              "its ring, faded over its last 0.5 s. Full: four bursts, ending in the fourth's ring before the fifth "
              "(15.62 s). Loud strikes with a quiet ring between them: the limiter holds the strikes' first "
              "milliseconds about 4–5 dB down to keep the alert as loud as the others.")),
    dict(id="chime", src="bell_bee_skep", category="bell", replaces=["fx.solitaire", "fx.waves"],
         title_en="Chime", title_ar="رنّة جرس",
         place_en="A bee-skep bell, struck once", place_ar="جرس على هيئة خلية نحل، يُقرع مرة واحدة",
         full=(0.95, 13.5), short=(0.95, 3.2), fade=(0.01, 1.5), short_fade_out=0.8, highpass=300,
         note_en="One soft strike of a bell, left to ring out.",
         note_ar="ضربة واحدة هادئة على جرس، تُترك لترنّ حتى تخفت.",
         how=("A single strike (principal tone 1133 Hz) in a silent room: the background 81 dB below the strike. "
              "Short: the strike and its first 2.2 s of ring, faded out. Full: the ring until it has faded to about "
              "50 dB below the strike. One strike: no tune.")),
    dict(id="digital_alarm", src="alarmclock_bleeps", category="beep", replaces=["fx.alarm_clock", "fx.stream"],
         title_en="Digital alarm", title_ar="منبّه رقمي",
         place_en="A bedside digital alarm clock", place_ar="منبّه رقمي بجانب السرير",
         full=(4.6, 17.45), short=(4.6, 6.15), fade=(0.01, 0.15), short_fade_out=0.08, highpass=300,
         note_en="The beeps of a real digital alarm clock: “beep-beep-beep-beep”, twice, then on and on.",
         note_ar="صفير منبّه رقمي حقيقي: أربع صفّارات، مرتين، ثم يتكرّر.",
         how=("The owner's “beep beep”. A real alarm clock, recorded in a room: groups of four beeps (each group "
              "0.45 s) every 0.92 s, four groups to a cycle, a cycle every 4.7 s; the room's hiss 38 dB below the "
              "beeps. The recording starts in the middle of a beep, so the cut starts with the second cycle "
              "(4.66 s). Short: its first two groups (4.66–6.04 s). Full: three cycles, ending 0.2 s after the "
              "last beep (17.26 s).")),
]

# The alert sounds replaced in 0.27 (0.26's) and in 0.26 (0.18's), listed in docs/SOUNDS.md so their history stays
# readable; each id is mapped to a 0.27 sound in one step (SoundIds.RENAMED).
RETIRED_EFFECTS = [
    ("fx.chickadee", "Chickadee (0.26)", "a Mountain Chickadee, Rocky Mountain National Park (NPS, public domain)"),
    ("fx.pip_pip", "Pip-pip (0.26)", "Pygmy Nuthatches, Rocky Mountain National Park (NPS, public domain)"),
    ("fx.solitaire", "Whistle (0.26)", "a Townsend's Solitaire, Yellowstone National Park (NPS, public domain)"),
    ("fx.beeps", "Three beeps (0.26)", "a microwave oven's three beeps (PDSounds, public domain)"),
    ("fx.alarm_clock", "Alarm clock (0.26)", "a bedside alarm clock, France (Mathieu Kappler, CC BY-SA 4.0)"),
    ("fx.birds", "Birds (0.18)", "Dawn chorus, Yellowstone National Park (National Park Service, public domain)"),
    ("fx.rooster", "Rooster (0.18)", "A farm in Houx, France (Vincent Duseigne, radio aporee, CC BY 3.0)"),
    ("fx.waves", "Sea waves (0.18)", "A rocky shore in Yilan, Taiwan (Wu Tsan-Cheng, radio aporee, CC BY 3.0)"),
    ("fx.rain", "Rain (0.18)", "Steady rain in Taitung, Taiwan (Wu Tsan-Cheng, radio aporee, CC BY 3.0)"),
    ("fx.stream", "Stream (0.18)", "A mountain stream, Rocky Mountain National Park (Jacob Job / NPS, public domain)"),
]

# How the 0.27 set was found (docs/SOUNDS.md, before the sounds).
FX_INTRO = (
    "How the set was found (0.27). Commons' search and file host answer this cloud session “429 Too Many Requests”, "
    "so `tools/sounds/discover_alerts.py` ran on GitHub (the *Discover* workflow, `what: alerts`): it listed 1785 "
    "audio files for device and songbird searches, kept the 1095 whose live licence allows redistribution and "
    "commercial use and that are neither pronunciations nor described as generated, and fetched 119 of them for "
    "review; the US National Park Service's Rocky Mountain and Yellowstone sound libraries (public domain) were read "
    "directly (about 110 recordings of 45 species). Each candidate was measured (band energy in 20 ms frames: "
    "background floor, each call's level above it, gaps, clipping) and the promising ones were looked at as "
    "spectrograms; fifteen bells, chimes and beeps then came through GitHub's fetch-sounds workflow. Nothing was heard: "
    "a person should listen to the five before a release.")

DEFAULT_ADHAN = "makkah"   # its opening is also alerts/res/raw/noor_backup_adhan.ogg
LUFS = -16.0               # the Adhans
TRUE_PEAK = -1.5
FX_LUFS = -17.0            # the alert sounds (since 0.26), each version on its own
FX_TRUE_PEAK = -1.5


def run(args):
    subprocess.run(args, check=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE)


def duration(path):
    out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", path],
                         check=True, capture_output=True, text=True).stdout
    return round(float(out.strip()), 2)


def measure(src, filters, lufs=LUFS, tp=TRUE_PEAK):
    """Integrated loudness and true peak of the edited (but not yet amplified) audio."""
    p = subprocess.run(["ffmpeg", "-hide_banner", "-i", src, "-af",
                        f"{filters},loudnorm=I={lufs}:TP={tp}:LRA=20:print_format=json", "-f", "null", "-"],
                       capture_output=True, text=True, check=True).stderr
    j = json.loads(p[p.rindex("{"):p.rindex("}") + 1])
    return float(j["input_i"]), float(j["input_tp"])


def measured(path):
    """Integrated loudness (LUFS) and true peak (dBTP) of a finished file, for docs/SOUNDS.md."""
    p = subprocess.run(["ffmpeg", "-hide_banner", "-i", path, "-af", "loudnorm=print_format=json", "-f", "null", "-"],
                       capture_output=True, text=True, check=True).stderr
    j = json.loads(p[p.rindex("{"):p.rindex("}") + 1])
    return float(j["input_i"]), float(j["input_tp"])


def channels(path):
    out = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "a:0", "-show_entries", "stream=channels",
                          "-of", "csv=p=0", path], check=True, capture_output=True, text=True).stdout
    return int(out.strip())


def render(src, start, end, out, fade_in, fade_out, highpass, quality, lufs=LUFS, tp=TRUE_PEAK, limit=False,
           gain=None):
    """Cut, fade, high-pass, then one linear gain: to `lufs`, or less if the true peak would pass `tp`. With `limit`
    (the alert sounds), the gain goes to `lufs` and a gentle limiter (oversampled, 5 ms attack) holds the peaks below
    `tp` instead. With `gain` (an alert sound's short cut), that gain is used as it is (the full cut's), so the short
    cut is sample for sample the start of the full one, levelled alike. Returns (gain_db, limited).

    The cut is first written as mono 32-bit float (left and right averaged), so the measuring pass and the final pass
    read exactly the same samples and the gain lands where it was computed."""
    length = end - start
    cut = out + ".cut.wav"
    run(["ffmpeg", "-v", "error", "-y", "-ss", str(start), "-to", str(end), "-i", src, "-vn",
         "-af", "pan=mono|c0=0.5*c0+0.5*c1" if channels(src) == 2 else "anull",
         "-ac", "1", "-c:a", "pcm_f32le", cut])
    base = (f"highpass=f={highpass},afade=t=in:d={fade_in},"
            f"afade=t=out:st={max(0.0, length - fade_out):.3f}:d={fade_out}")
    loudness, peak = measure(cut, base, lufs, tp)
    if gain is None:
        gain = (lufs - loudness) if limit else min(lufs - loudness, tp - peak)
    limited = limit and peak + gain > tp
    chain = f"{base},volume={gain:.2f}dB"
    if limited:
        ceiling = 10 ** ((tp - 0.5) / 20)
        chain += (f",aresample=176400,alimiter=limit={ceiling:.4f}:attack=5:release=60:level=false:asc=1,"
                  f"aresample=44100")
    run(["ffmpeg", "-v", "error", "-y", "-i", cut, "-af", f"{chain},aresample=44100",
         "-c:a", "libvorbis", "-q:a", str(quality), "-map_metadata", "-1", out])
    os.remove(cut)
    return gain, limited


def credit(m, changes, owner=False, purchased=False):
    source = ("owner:tools/sounds/" + m["path"]) if owner else m["page"]
    author = PURCHASED if purchased else m["artist"] + ("; recording supplied by the app's owner" if owner else "")
    c = dict(author=author, licence=m["licence"], licence_url=m.get("licence_url") or "", source=source)
    if owner:
        c["provenance"] = m["provenance"]
    c["changes"] = changes
    if "SA" in m["licence"]:
        c["derivative_licence"] = m["licence"]
    return c


def fmt(t):
    return f"{t:.2f}".rstrip("0").rstrip(".") if t != int(t) else f"{t:.1f}"


def main(sources_dir, root, keep_whole=False, keep_adhans=False, only=None):
    meta = {m["id"]: m for m in json.load(open(os.path.join(sources_dir, "sources.json"), encoding="utf-8"))["fetched"]}
    manifest = {m["id"]: m for m in json.load(open(os.path.join(root, "tools/sounds/adhan_sources.json"),
                                                   encoding="utf-8"))["files"]}
    for k, m in meta.items():   # (owner's files: their path in the repository, for the credit)
        if m.get("kind") == "local":
            m["path"] = manifest[k]["path"]
    phone = os.path.join(root, "app/src/main/assets/sounds")
    watch = os.path.join(root, "wear/src/main/assets/sounds")
    if only:
        unknown = set(only) - {a["id"] for a in ADHANS}
        assert not unknown, f"--only: no such Adhan: {sorted(unknown)}"
    kept = [a for a in ADHANS if a.get("keep") or keep_adhans or (only and a["id"] not in only)]   # (0.27: Dubai's)
    keep = {f"adhan_{a['id']}.ogg" for a in (ADHANS if keep_whole else kept) if a["full"]}
    keep_short = {f"adhan_{a['id']}_short.ogg" for a in kept}
    # (0.30) With --only, the alert sounds stay as they are, files and library entries.
    old_fx = {}
    if only:
        old = json.load(open(os.path.join(phone, "library.json"), encoding="utf-8"))["sounds"]
        old_fx = {e["id"]: e for e in old if e["kind"] != "adhan"}
        keep_short |= {f for x in EFFECTS for f in (f"fx_{x['id']}.ogg", f"fx_{x['id']}_short.ogg")}
    for d in (phone, watch):
        os.makedirs(d, exist_ok=True)
        for f in os.listdir(d):
            if not ((d == phone and f in keep) or f in keep_short):
                os.remove(os.path.join(d, f))

    entries, doc = [], []
    for a in ADHANS:
        m = meta[a["src"]]
        owner = a.get("owner", False)
        src = os.path.join(sources_dir, a["src"] + ".flac")
        e = dict(id="adhan." + a["id"], kind="adhan", title_en=a["title_en"], title_ar=a["title_ar"],
                 place_en=a["place_en"], place_ar=a["place_ar"],
                 categories=a.get("categories") or (["renowned", "traditional"] + (["fajr"] if a["fajr"] else [])),
                 fajr=a["fajr"])
        for k in ("region", "country_en", "country_ar", "year"):
            if a.get(k):
                e[k] = a[k]
        changes = []
        if a["full"]:
            name = f"adhan_{a['id']}.ogg"
            if name not in keep:
                render(src, *a["full"], os.path.join(phone, name), *a.get("full_fade", (0.25, 1.5)), 70, 3)
            e.update(file="sounds/" + name, seconds=duration(os.path.join(phone, name)))
            changes.append(f"full version: {fmt(a['full'][0])}–{fmt(a['full'][1])} s of the original"
                           + (f" ({a['full_detail']})" if a.get("full_detail") else ""))
        sname = f"adhan_{a['id']}_short.ogg"
        fi, fo = a["short_fade"]
        if sname not in keep_short:
            render(src, *a["short"], os.path.join(phone, sname), fi, fo, 70, 3)
            shutil.copyfile(os.path.join(phone, sname), os.path.join(watch, sname))
        e["short"] = dict(file="sounds/" + sname, seconds=duration(os.path.join(phone, sname)))
        changes.append(f"opening (“Allahu Akbar, Allahu Akbar”, the first two takbirs, cut in the pause after the "
                       f"second): {fmt(a['short'][0])}–{fmt(a['short'][1])} s"
                       + ("" if owner else ", changed: cut to the opening"))
        changes_txt = (("Audio only; " if not owner else "") + "; ".join(changes) + "; fade in/out, 70 Hz high-pass, "
                       "loudness normalised to -16 LUFS (less where the peak limit, -1.5 dBTP, requires), mono Ogg "
                       "Vorbis." + (" Includes “As-salatu khayrun min an-nawm”." if a["fajr"] else ""))
        e["credit"] = credit(m, changes_txt, owner, a.get("purchased", False))
        if a.get("note_en"):
            e["note_en"], e["note_ar"] = a["note_en"], a["note_ar"]
        entries.append(e)
        doc.append((e, m, changes_txt, a))
        if a["id"] == DEFAULT_ADHAN and sname not in keep_short:
            shutil.copyfile(os.path.join(phone, sname), os.path.join(root, "alerts/src/main/res/raw/noor_backup_adhan.ogg"))

    effects, fxdoc = [], []
    for x in EFFECTS:
        m = meta[x["src"]]
        src = os.path.join(sources_dir, x["src"] + ".flac")
        assert x["short"][0] == x["full"][0] and x["short"][1] < x["full"][1], x["id"]
        name, sname = f"fx_{x['id']}.ogg", f"fx_{x['id']}_short.ogg"
        if only:   # (kept as they are: see --only)
            e = old_fx["fx." + x["id"]]
            effects.append(e)
            fxdoc.append((e, m, e["credit"]["changes"], x,
                          (measured(os.path.join(phone, name)), measured(os.path.join(phone, sname)))))
            continue
        # Each version levelled to the same loudness on its own (a short cut can hold a softer call than the
        # full one's average): an alert must not be quieter for being short.
        _, limited = render(src, *x["full"], os.path.join(phone, name), *x["fade"], x["highpass"], 5,
                            FX_LUFS, FX_TRUE_PEAK, limit=True)
        _, slimited = render(src, *x["short"], os.path.join(phone, sname), x["fade"][0], x["short_fade_out"],
                             x["highpass"], 5, FX_LUFS, FX_TRUE_PEAK, limit=True)
        for f in (name, sname):
            shutil.copyfile(os.path.join(phone, f), os.path.join(watch, f))
        changes_txt = (f"full version {fmt(x['full'][0])}–{fmt(x['full'][1])} s of the original, short version "
                       f"{fmt(x['short'][0])}–{fmt(x['short'][1])} s (the same start); changed: trimmed, levelled "
                       f"({fmt(x['fade'][0])} s fade-in, {fmt(x['fade'][1])} s fade-out on the full version and "
                       f"{fmt(x['short_fade_out'])} s on the short one, {x['highpass']} Hz high-pass, loudness to "
                       f"{FX_LUFS:.0f} LUFS, each version on its own"
                       + (", a gentle peak limiter" if limited or slimited else "") + "), mono Ogg Vorbis.")
        e = dict(id="fx." + x["id"], kind="alt", title_en=x["title_en"], title_ar=x["title_ar"],
                 place_en=x["place_en"], place_ar=x["place_ar"], categories=[x["category"]],
                 file="sounds/" + name, seconds=duration(os.path.join(phone, name)),
                 short=dict(file="sounds/" + sname, seconds=duration(os.path.join(phone, sname))),
                 credit=credit(m, changes_txt))
        if x.get("note_en"):
            e["note_en"], e["note_ar"] = x["note_en"], x["note_ar"]
        effects.append(e)
        levels = (measured(os.path.join(phone, name)), measured(os.path.join(phone, sname)))
        fxdoc.append((e, m, changes_txt, x, levels))

    for d in (phone, watch):
        with open(os.path.join(d, "library.json"), "w", encoding="utf-8") as f:
            json.dump(dict(version=1, sounds=entries + effects), f, ensure_ascii=False, indent=1)

    write_doc(os.path.join(root, "docs/SOUNDS.md"), doc, fxdoc)
    # (0.35) The ringing screen's light follows each Adhan's voice: its loudness, written beside the files that play.
    import envelope
    envelope.write_all(root)
    print(f"{len(entries)} Adhans, {len(effects)} alert sounds; phone "
          f"{sum(os.path.getsize(os.path.join(phone, x)) for x in os.listdir(phone)) // 1024} KB, watch "
          f"{sum(os.path.getsize(os.path.join(watch, x)) for x in os.listdir(watch)) // 1024} KB")


# (16 December 2026) docs/SOUNDS.md's section on where each Adhan's phrases are, between these markers, is written by
# hand from tools/sounds/phrase_bounds.py's output and kept as it is when this script writes the rest.
PHRASES_BEGIN = "<!-- phrases:begin -->"
PHRASES_END = "<!-- phrases:end -->"


def write_doc(path, doc, fxdoc):
    def section(f, e, m, ch, owner=False, levels=None, purchased=False):
        f.write(f"### {e['title_en']} — {e['place_en']}\n\n")
        if owner:
            f.write(f"- Recording: `{e['credit']['source'].removeprefix('owner:')}` ("
                    + ("bought by the owner, kept in the private repository" if purchased else "the owner's own file")
                    + ")\n")
        else:
            f.write(f"- Recording: [{m['title']}]({m['page']})\n")
        f.write(f"- {'Credit' if purchased else 'Author'}: {e['credit']['author'] if purchased else m['artist']}\n")
        f.write(f"- Licence: {m['licence']}" + (f" ({m['licence_url']})" if m.get('licence_url') else "") + "\n")
        f.write(f"- Provenance: {m['provenance']}\n- Changes made by Minhad: {ch}\n")
        if "SA" in m["licence"]:
            f.write(f"- The edited audio in Minhad is shared under the same licence ({m['licence']}).\n")
        if e.get("note_en"):
            f.write(f"- Note: {e['note_en']}\n")
        if e["kind"] == "adhan":
            f.write("- Lengths in Minhad: " + (f"whole {e['seconds']} s, " if e.get("file") else "") +
                    f"opening {e['short']['seconds']} s\n")
        else:
            f.write(f"- Lengths in Minhad: full {e['seconds']} s, short {e['short']['seconds']} s\n")
        if levels:
            (fi, ft), (si, st) = levels
            f.write(f"- Measured: full {fi:.1f} LUFS, true peak {ft:.1f} dBTP; short {si:.1f} LUFS, {st:.1f} dBTP\n")
        f.write(f"- SHA-1 of the original file: `{m['sha1']}`\n\n")

    kept = ""
    if os.path.exists(path):
        text = open(path, encoding="utf-8").read()
        a, b = text.find(PHRASES_BEGIN), text.find(PHRASES_END)
        if 0 <= a < b:
            kept = text[a:b + len(PHRASES_END)]
    with open(path, "w", encoding="utf-8") as f:
        f.write("# Sounds in Minhad\n\nGenerated by `tools/sounds/build_library.py`; do not edit by hand (change the "
                "script and run it again), except its last section, on where each Adhan's phrases are, which it keeps as it is.\n\n"
                "Minhad bundles the set the owner chose: five Adhan voices (Makkah, Madinah, Al-Quds, Egypt and "
                "Dubai), each with its Fajr version, each whole and as its opening (exactly the first two takbirs, "
                "“Allahu Akbar, Allahu Akbar”, since 0.26), and five alert sounds, each full and short (0.27: two "
                "birds, two bells and a beep, replacing 0.26's, which had replaced 0.18's recordings of nature). The "
                "Adhans of Makkah, Madinah, Al-Quds and Egypt are recordings the owner bought in November 2026 with "
                "the rights to use them in Minhad (0.27; until 0.26 they were freely licensed recordings from "
                "Wikimedia Commons and Freesound); Dubai's are the owner's own. Every alert sound is a real recording "
                "under a licence that allows redistribution and commercial use (public domain, CC0, CC BY or CC "
                "BY-SA); nothing is generated or synthesised. "
                "`tools/sounds/fetch_commons.py` re-checks every source (licence on Commons, SHA-1 everywhere) before "
                "use. The default Adhan's opening is also the backup alert sound "
                "(`alerts/src/main/res/raw/noor_backup_adhan.ogg`, byte for byte the library file).\n\n")
        f.write("## Adhan voices\n\n")
        for e, m, ch, a in doc:
            section(f, e, m, ch, a.get("owner", False), purchased=a.get("purchased", False))
        f.write("Every voice has its Fajr version (with “As-salatu khayrun min an-nawm”), played at Fajr; the other "
                "four prayers never play a Fajr version.\n\n")
        f.write("The purchased recordings (Makkah, Madinah, Al-Quds, Egypt; 0.27): bought by the app's owner in November "
                "2026 with the rights to use them in Minhad (his statement, 28 November 2026). The originals are kept "
                "in `tools/sounds/owner/` so that the library can be rebuilt; the repository was made private before "
                "they were added, and whether the purchase allows publishing the files themselves is the owner's to "
                "confirm before the repository is opened again. The purchase record belongs with the project's "
                "records. The muezzins are not named in the app: the files do not say who sings (the tags some carry "
                "are quoted in the provenance above). The Al-Quds Fajr file's own tags name an Egyptian Fajr Adhan; "
                "its city is the owner's word and waits for his confirmation.\n\n")
        f.write("The owner's recordings (Dubai): supplied on 16 November 2026 by the app's owner, who states that he owns "
                "these recordings and holds all the rights to use them; a licence document, if there is one, should be "
                "kept with the project's records.\n\n")
        f.write("### Replaced in 0.27\n\nThe purchased recordings took the ids of the voices they replaced, so a choice "
                "stored as “Makkah” plays the new Makkah (no renaming needed):\n\n")
        for i, city, what in RETIRED_ADHANS:
            f.write(f"- `{i}` {city}: {what}\n")
        f.write("\n### How the openings were cut (0.26, 27 November 2026; the purchased voices 28 November 2026)\n\n"
                "The owner: “the short Adhan is just the same version as the Adhan you chose, but it just says the "
                "first Allahu Akbar, Allahu Akbar. That's it.” Each opening was found in its original recording from "
                "the voice band's energy (250–2500 Hz, 50 ms frames, `tools/sounds/README.md`), spectrograms that were "
                "looked at, and a speech recogniser (faster-whisper, model “medium”, Arabic, word times; its times are "
                "approximate, the phrase boundaries come from the energy). Each opening starts with a fade of at most "
                "0.2 s just before the voice and ends with a 0.25–0.3 s fade in the pause after the second takbir.\n\n")
        for e, m, ch, a in doc:
            f.write(f"- **{e['title_en']}{' (Fajr)' if a['fajr'] else ''}**: {fmt(a['short'][0])}–{fmt(a['short'][1])} s "
                    f"of the original. {a['how']}\n")
        if MISSING:
            f.write("\n## Places without a recording yet\n\nThese voices are offered as “add your own recording”.\n\n")
            for en, ar, why in MISSING:
                f.write(f"- **{en}** ({ar}): {why}\n")
        f.write("\n## Alert sounds (0.27)\n\nReal recordings to announce the prayer time: songbirds and the beeps or "
                "chimes of real devices. No music, melody or musical instrument, nothing synthesised or generated. "
                "Each comes in two versions, as the Adhans do (the owner, 28 November 2026: “you could have the entire "
                "alert or you could have like a short alert”): the **short** one (about 1.5–3 s: “chirp chirp”, two "
                "beeps) and the **full** one (about 10–20 s: the same recording carried on, the same bird singing for "
                "longer). The full version starts exactly as the short one does (the same cut point in the same "
                "recording); each version is levelled to −17 LUFS on its own, so the short one is not quieter. Each is cut in "
                "silence before the first sound and after the last, so it starts at once and ends cleanly; true peak at "
                "most −1.5 dBTP; mono Ogg Vorbis, on the phone and the watch.\n\n" + FX_INTRO + "\n\n")
        for e, m, ch, x, levels in fxdoc:
            section(f, e, m, ch, levels=levels)
            if x.get("how"):
                f.write(f"  How it was chosen and cut: {x['how']}\n\n")
        f.write("### Replaced in 0.27, and in 0.26\n\nA choice stored with an old id (a prayer's alert, an alarm, a "
                "favourite; on the phone or the watch) plays the sound that replaced it (`SoundIds.RENAMED` in "
                "`core/prayer`, one step, never a chain):\n\n")
        renamed = {old: "fx." + x["id"] for _, _, _, x, _ in fxdoc for old in x.get("replaces", [])}
        for old, title, what in RETIRED_EFFECTS:
            f.write(f"- `{old}` {title}: {what} → `{renamed.get(old, '?')}`\n")
        f.write("\n## Considered and not used\n\n"
                "- *Adhan, Great Mosque of Mecca – 2013* (CC BY 3.0): clearer than the 2012 recording, but it stops "
                "during the 11th of the 12 phrases, so it cannot give the whole Adhan.\n"
                "- *Time of Adhan, Great Mosque of Mecca – Jan 6, 2018*: starts during the first phrase.\n"
                "- *Oración Al-Azzan* (Madinah, public domain): holds the opening only; the Prophet's Mosque "
                "recording is complete and cleaner.\n"
                "- Makkah and Madinah Adhans on the Internet Archive marked “public domain” or CC0 "
                "(HaramainRecordings and similar uploads): captures of television broadcasts whose uploaders do not "
                "hold the rights.\n"
                "- *Adhan/Azaan (Dubai Mall) – Abdulrahman Al-Hindi* on the Internet Archive: a YouTube copy "
                "uploaded by someone who does not hold its rights (the Dubai voice comes from the owner's own files "
                "instead).\n"
                "- Jumeira 3, Dubai (radio aporee, 2011): three mosques calling at once, with waves; not the Dubai "
                "Mall Adhan.\n"
                "- *Call to prayer by Sabah Fakhry.mp3*: tagged public domain, but it is a commercial recording by a "
                "singer who died in 2021; the claim is not credible.\n"
                "- The other Egyptian candidates on Freesound, fetched on GitHub and examined on 16 November 2026 with "
                "band-energy profiles and a speech recogniser: Alexandria (CyWeb, CC BY 4.0, 185 s: begins at the first "
                "shahada, without the opening takbir), Alexandria (nervousneal, CC0, 54 s: stops at \"Hayya 'ala-s-"
                "salah\"), Al-Azhar Park (CC0, 64 s), Maadi (CC BY 4.0, 74 s) and El Quseir (CC0, 127 s): too far away "
                "to be heard clearly (the voice barely 5 to 14 dB above the background; the recogniser heard no "
                "words).\n"
                "- Alert sounds generated from code (`tools/sounds/synthesize.py`, up to 0.16): removed at the "
                "owner's word (“no generated sounds”, “zero music”). 0.26 again: “I don't want any AI generated "
                "sounds.”\n")
        for line in CONSIDERED_FX:
            f.write(f"- {line}\n")
        # (16 December 2026) Where each phrase is (tools/sounds/phrase_bounds.py), written by hand between its markers:
        # kept as it was.
        if kept:
            f.write("\n" + kept + "\n")


# Alert-sound candidates examined in 0.27 and not used, and why (written to docs/SOUNDS.md).
CONSIDERED_FX = [
    "Song Sparrow, Hollowell Park (NPS, public domain): clean (57 dB) and classic, but a two-second song every 7–8 s; "
    "the wren is livelier. Kept in the manifest's history, not bundled.",
    "Western Tanager calls (NPS): clean single “pit-ik” notes, but 2–2.5 s apart (not “chirp chirp”) and dry, almost "
    "a click; Brewer's Blackbird calls (NPS): clicks, not chirps; Red Crossbill calls (NPS): paired “kip kip” but "
    "among other birds; American Robin (NPS): cheerful, but the recordings carry wind or water 40–45 dB down.",
    "Other house sparrows on Commons: *Joseph Sardin – Passer domesticus tschilp call* (CC0) is a plush toy (its "
    "credit: “Moineau domestique en peluche”); the others are flocks chattering, or carry traffic or air "
    "conditioning 20–35 dB down. Bulbuls (Commons, CC BY-SA): busier, and none as clean as the sparrow.",
    "*Striking a bell 15cm large.ogg* (PDSounds, public domain): fine strikes, but the clapper rattles before them "
    "and the strikes come unevenly; *Soothing jingling little bells ambience* (public domain): many bells at once; "
    "bicycle bells (*Classic Bicycle Bell* by Frick & Traa, Xampi8's and marcel_farres's, Leuphana's): lovely single "
    "rings but at most 3 s, too short for a full version; door chimes (*Mechanical doorbel.ogg*, *Electronic "
    "doorbell.ogg*, *Ladenklingel.ogg*): two-note “ding-dong” or “pin-pon”, closer to a tune; *Ding Dong Bicycle "
    "Bell A.ogg*: could not be fetched (connection reset).",
    "*Panasonic NN-E225M microwave.flac* (Andy Mabbett, CC BY-SA 3.0): clean beeps, but another microwave, which the "
    "owner turned down in 0.26. Rejected from their descriptions or measurements: *Heart Monitor Beep* and *Prize "
    "scan supermarket* (digital silence between the beeps: generated or edited), *Beep-09*, *Simple Happy Beep*, "
    "*Alarm 1–8 (Gravity Sound)*, *PC-9801 beep sounds* (two-note tunes), *Sansoen Phra Barami – vintage alarm "
    "clock* (it plays an anthem), *Electronic Alarmclocksound.ogg* (no author or source recorded).",
]


if __name__ == "__main__":
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    only = next((a.split("=", 1)[1].split(",") for a in sys.argv[1:] if a.startswith("--only=")), None)
    main(args[0], args[1], keep_whole="--keep-whole" in sys.argv, keep_adhans="--keep-adhans" in sys.argv, only=only)
