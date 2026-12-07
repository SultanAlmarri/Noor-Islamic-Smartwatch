#!/usr/bin/env python3
"""Renders the 0.35 alert-sound candidates, app-ready, and the owner's listening page.

The owner (7 December 2026) asked for many alert sounds to listen to, each with its short version, to choose five.
For every candidate in the selection file this writes, exactly as build_library.py makes the app's alert sounds
(the same render(): cut in the original, fades, a high-pass below the sound, each version levelled on its own to
-17 LUFS with a gentle limiter only where a peak would pass -1.5 dBTP, mono Ogg Vorbis q5, 44.1 kHz):

  <ogg_dir>/NNN_<slug>.ogg, NNN_<slug>_short.ogg   the app-ready files (not bundled: the owner chooses first)
  <ogg_dir>/candidates.json                       each candidate's source, author, licence, cut and measurements
  <page_dir>/index.html                            one self-contained page (no outside links, fonts or scripts)
  <page_dir>/a/NNN_full.mp3, NNN_short.mp3         the same files as 128 kbit/s MP3 for the browser

usage: build_candidates_035.py <selection.json> <ogg_dir> <page_dir>
"""
import html
import json
import os
import re
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from build_library import FX_LUFS, FX_TRUE_PEAK, measured, render  # noqa: E402

GROUPS = [
    ("birds", "Songbirds", "طيور مغرّدة"),
    ("doves", "Doves and pigeons", "حمام ويمام"),
    ("roosters", "Roosters", "ديكة"),
    ("water", "Water", "ماء"),
    ("night", "Night: crickets, frogs, owls", "الليل"),
    ("wind", "Wind", "ريح"),
    ("bells", "Small bells and chimes", "أجراس صغيرة"),
    ("clocks", "Clocks, alarms and beeps", "ساعات ومنبّهات"),
]


def slug(s):
    return re.sub(r"[^a-z0-9]+", "_", s.lower()).strip("_")[:40]


def mp3(src, dst, kbps):
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", src, "-c:a", "libmp3lame", "-b:a", f"{kbps}k", "-ac", "1",
                    "-map_metadata", "-1", dst], check=True)


def dur(path):
    out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", path],
                         check=True, capture_output=True, text=True).stdout
    return float(out)


def main(sel_path, ogg_dir, page_dir, kbps=128):
    sel = json.load(open(sel_path, encoding="utf-8"))
    os.makedirs(ogg_dir, exist_ok=True)
    os.makedirs(os.path.join(page_dir, "a"), exist_ok=True)
    order = {g[0]: i for i, g in enumerate(GROUPS)}
    sel.sort(key=lambda c: (order[c["group"]], c.get("order", 0)))
    records = []
    for n, c in enumerate(sel, 1):
        base = f"{n:03d}_{slug(c['name'])}"
        full, short = os.path.join(ogg_dir, base + ".ogg"), os.path.join(ogg_dir, base + "_short.ogg")
        fi, fo = c["fade"]
        _, lim = render(c["src"], c["start"], c["full_end"], full, fi, fo, c["highpass"], 5, FX_LUFS, FX_TRUE_PEAK,
                        limit=True)
        _, slim = render(c["src"], c["start"], c["short_end"], short, fi, c["short_fade_out"], c["highpass"], 5,
                         FX_LUFS, FX_TRUE_PEAK, limit=True)
        mp3(full, os.path.join(page_dir, "a", f"{n:03d}_full.mp3"), kbps)
        mp3(short, os.path.join(page_dir, "a", f"{n:03d}_short.mp3"), kbps)
        (li, lt), (si, st) = measured(full), measured(short)
        rec = dict(num=n, file=base, **{k: v for k, v in c.items() if k != "src"}, src_file=os.path.basename(c["src"]),
                   full_s=round(dur(full), 2), short_s=round(dur(short), 2), limited=bool(lim or slim),
                   measured=dict(full_lufs=li, full_tp=lt, short_lufs=si, short_tp=st))
        rec["changes"] = (f"full version {c['start']:.2f}–{c['full_end']:.2f} s of the original, short version "
                          f"{c['start']:.2f}–{c['short_end']:.2f} s (the same start); trimmed, {fi} s fade-in, {fo} s "
                          f"fade-out on the full version and {c['short_fade_out']} s on the short one, "
                          f"{c['highpass']} Hz high-pass, loudness to {FX_LUFS:.0f} LUFS, each version on its own"
                          + (", a gentle peak limiter" if lim or slim else "") + ", mono Ogg Vorbis")
        records.append(rec)
        print(f"#{n} {c['name']}: full {rec['full_s']} s ({li:.1f} LUFS, {lt:.1f} dBTP), short {rec['short_s']} s "
              f"({si:.1f} LUFS, {st:.1f} dBTP)", flush=True)
    json.dump(records, open(os.path.join(ogg_dir, "candidates.json"), "w", encoding="utf-8"), ensure_ascii=False,
              indent=1)
    write_page(records, page_dir)


def secs(s):
    return f"{s:.1f} s" if s < 10 else f"{round(s)} s"


def write_page(records, page_dir):
    cards = []
    for gid, gname, gar in GROUPS:
        rs = [r for r in records if r["group"] == gid]
        if not rs:
            continue
        cards.append(f'<section id="g-{gid}"><h2>{html.escape(gname)} <span class="ar">{gar}</span>'
                     f' <span class="cnt">{len(rs)}</span></h2>')
        for r in rs:
            n = r["num"]
            cards.append(
                f'<article class="card" data-n="{n}" data-name="{html.escape(r["name"])}">'
                f'<div class="top"><span class="num">#{n}</span><div class="tt"><h3>{html.escape(r["name"])}</h3>'
                f'<p class="desc">{html.escape(r["desc"])}</p></div>'
                f'<button class="heart" aria-label="Pick #{n}" aria-pressed="false">'
                f'<svg viewBox="0 0 24 24"><path d="M12 21s-7.5-4.6-9.6-9.3C.9 8.2 3 4.5 6.6 4.5c2.1 0 3.6 1.2 4.4 '
                f'2.5.8-1.3 2.3-2.5 4.4-2.5 3.6 0 5.7 3.7 4.2 7.2C19.5 16.4 12 21 12 21z"/></svg></button></div>'
                f'<div class="btns"><button class="play" data-src="a/{n:03d}_short.mp3"><i></i>'
                f'<span>Short · {secs(r["short_s"])}</span><b class="bar"></b></button>'
                f'<button class="play" data-src="a/{n:03d}_full.mp3"><i></i>'
                f'<span>Full · {secs(r["full_s"])}</span><b class="bar"></b></button></div>'
                f'<p class="cred">{html.escape(r["credit_line"])}</p></article>')
        cards.append("</section>")
    nav = "".join(f'<a href="#g-{g}">{html.escape(nm)}</a>' for g, nm, _ in GROUPS
                  if any(r["group"] == g for r in records))
    page = TEMPLATE.replace("%%COUNT%%", str(len(records))).replace("%%NAV%%", nav).replace("%%CARDS%%",
                                                                                           "\n".join(cards))
    open(os.path.join(page_dir, "index.html"), "w", encoding="utf-8").write(page)


TEMPLATE = """<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<title>Minhad · Choose your alert sounds</title>
<style>
:root{--bg:#0a0d12;--card:#141a22;--card2:#1b2330;--line:#263042;--text:#eef2f7;--mute:#93a0b4;--gold:#e2bd72;
--gold2:#b8914a;--pick:#ff5c7a}
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
html{scroll-behavior:smooth;scroll-padding-top:64px}
body{margin:0;background:var(--bg);color:var(--text);font:16px/1.45 -apple-system,BlinkMacSystemFont,"Segoe UI",
Roboto,"Helvetica Neue",Arial,sans-serif;padding-bottom:calc(96px + env(safe-area-inset-bottom))}
header{padding:28px 18px 8px;max-width:760px;margin:0 auto}
header h1{font-size:26px;margin:0 0 6px;letter-spacing:-.01em}
header h1 span{color:var(--gold)}
header p{color:var(--mute);margin:6px 0}
ol.how{color:var(--mute);margin:10px 0 0;padding-left:20px}
ol.how li{margin:3px 0}
nav{position:sticky;top:0;z-index:5;background:rgba(10,13,18,.92);backdrop-filter:blur(10px);
-webkit-backdrop-filter:blur(10px);border-bottom:1px solid var(--line);overflow-x:auto;white-space:nowrap;
padding:10px 12px;scrollbar-width:none}
nav::-webkit-scrollbar{display:none}
nav a{display:inline-block;color:var(--text);text-decoration:none;font-size:14px;padding:7px 12px;margin-right:6px;
border:1px solid var(--line);border-radius:999px;background:var(--card)}
main{max-width:760px;margin:0 auto;padding:0 12px}
h2{font-size:20px;margin:28px 6px 12px;display:flex;align-items:center;gap:10px}
h2 .ar{color:var(--mute);font-weight:500;font-size:17px}
h2 .cnt{margin-left:auto;font-size:13px;color:var(--mute);font-weight:500;border:1px solid var(--line);
border-radius:999px;padding:2px 9px}
.card{background:var(--card);border:1px solid var(--line);border-radius:18px;padding:14px 14px 10px;margin:0 0 12px;
transition:border-color .2s,background .2s}
.card.picked{border-color:var(--pick);background:linear-gradient(180deg,#22161c,var(--card) 70%)}
.top{display:flex;gap:12px;align-items:flex-start}
.num{flex:none;min-width:46px;height:30px;border-radius:10px;background:var(--card2);color:var(--gold);font-weight:700;
display:flex;align-items:center;justify-content:center;font-size:15px;font-variant-numeric:tabular-nums}
.tt{flex:1;min-width:0}
h3{margin:2px 0 2px;font-size:17px}
.desc{margin:0;color:var(--mute);font-size:14px}
.heart{flex:none;width:48px;height:48px;border-radius:14px;border:1px solid var(--line);background:var(--card2);
display:flex;align-items:center;justify-content:center;cursor:pointer;padding:0}
.heart svg{width:26px;height:26px;fill:none;stroke:var(--mute);stroke-width:1.8}
.picked .heart{border-color:var(--pick);background:#3a1a24}
.picked .heart svg{fill:var(--pick);stroke:var(--pick)}
.btns{display:grid;grid-template-columns:1fr 1fr;gap:10px;margin:12px 0 8px}
.play{position:relative;overflow:hidden;height:54px;border-radius:14px;border:1px solid var(--line);
background:var(--card2);color:var(--text);font-size:16px;font-weight:600;display:flex;align-items:center;
justify-content:center;gap:10px;cursor:pointer;padding:0 10px}
.play i{width:0;height:0;border-left:12px solid var(--gold);border-top:8px solid transparent;
border-bottom:8px solid transparent}
.play.on{border-color:var(--gold);color:var(--gold)}
.play.on i{width:12px;height:14px;border:0;border-left:4px solid var(--gold);border-right:4px solid var(--gold)}
.play .bar{position:absolute;left:0;bottom:0;height:3px;width:0;background:var(--gold)}
.cred{margin:2px 2px 0;color:#6f7b8e;font-size:11.5px;line-height:1.35}
footer{max-width:760px;margin:20px auto 0;padding:0 18px;color:#6f7b8e;font-size:12px}
.dock{position:fixed;left:0;right:0;bottom:0;z-index:9;background:rgba(14,18,25,.96);backdrop-filter:blur(12px);
-webkit-backdrop-filter:blur(12px);border-top:1px solid var(--line);padding:10px 14px calc(10px + env(safe-area-inset-bottom))}
.dock .in{max-width:760px;margin:0 auto;display:flex;align-items:center;gap:10px}
.dock .c{flex:1;font-size:15px;min-width:0}
.dock .c b{color:var(--pick);font-size:20px;font-variant-numeric:tabular-nums}
.dock .c small{display:block;color:var(--mute);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.dock button{height:46px;border-radius:13px;border:0;font-size:15px;font-weight:700;padding:0 14px;cursor:pointer}
#only{background:var(--card2);color:var(--text);border:1px solid var(--line)}
#only[aria-pressed=true]{border-color:var(--pick);color:var(--pick)}
#copy{background:var(--gold);color:#1b1406}
body.only .card:not(.picked){display:none}
body.only section:not(:has(.picked)){display:none}
#out{display:none;max-width:760px;margin:0 auto 8px;width:100%;font:13px/1.4 ui-monospace,Menlo,monospace;
background:#0d1118;color:var(--text);border:1px solid var(--line);border-radius:10px;padding:8px}
#toast{position:fixed;left:50%;bottom:calc(84px + env(safe-area-inset-bottom));transform:translateX(-50%);
background:#2a3446;color:#fff;padding:10px 16px;border-radius:12px;font-size:14px;opacity:0;transition:opacity .25s;
pointer-events:none;z-index:10}
#toast.show{opacity:1}
</style></head>
<body>
<header>
<h1><span>Minhad</span> · Choose your alert sounds</h1>
<p>%%COUNT%% real recordings, each in its <b>short</b> version and its <b>full</b> version, made exactly as the app
plays them (the same cut, the same loudness). Pick the ones you like; you can pick more than five.</p>
<ol class="how"><li>Tap <b>Short</b> or <b>Full</b> to listen. Tap again to stop.</li>
<li>Tap the heart on every sound you like.</li>
<li>Tap <b>Copy my picks</b> and paste it in the chat.</li></ol>
</header>
<nav>%%NAV%%</nav>
<main>
%%CARDS%%
</main>
<footer>Every sound is a real recording (nothing generated) under a licence that allows its use in the app: public
domain, CC0, CC BY or CC BY-SA; the authors are credited under each sound. Your picks are kept on this device.</footer>
<div id="toast"></div>
<div class="dock"><textarea id="out" rows="3" readonly></textarea><div class="in">
<div class="c"><b id="n">0</b> picked<small id="list">Tap a heart to pick a sound</small></div>
<button id="only" aria-pressed="false">Picked only</button>
<button id="copy">Copy my picks</button></div></div>
<script>
(function(){
var audio=new Audio(),cur=null,KEY="minhad-sound-picks-035",picks={};
try{picks=JSON.parse(localStorage.getItem(KEY)||"{}")}catch(e){}
function save(){try{localStorage.setItem(KEY,JSON.stringify(picks))}catch(e){}}
function stop(){audio.pause();if(cur){cur.classList.remove("on");cur.querySelector(".bar").style.width="0"}cur=null}
document.querySelectorAll(".play").forEach(function(b){b.addEventListener("click",function(){
 if(cur===b){stop();return}stop();cur=b;b.classList.add("on");audio.src=b.dataset.src;audio.currentTime=0;
 var p=audio.play();if(p&&p.catch)p.catch(function(){stop()});});});
audio.addEventListener("timeupdate",function(){if(cur&&audio.duration)cur.querySelector(".bar").style.width=
 (100*audio.currentTime/audio.duration)+"%"});
audio.addEventListener("ended",stop);
var cards=[].slice.call(document.querySelectorAll(".card"));
function line(){var a=cards.filter(function(c){return picks[c.dataset.n]}).map(function(c){
 return "#"+c.dataset.n+" "+c.dataset.name});return a}
function refresh(){var a=line();document.getElementById("n").textContent=a.length;
 document.getElementById("list").textContent=a.length?a.map(function(s){return s.split(" ")[0]}).join(" "):
 "Tap a heart to pick a sound";
 cards.forEach(function(c){var on=!!picks[c.dataset.n];c.classList.toggle("picked",on);
 c.querySelector(".heart").setAttribute("aria-pressed",on)})}
cards.forEach(function(c){c.querySelector(".heart").addEventListener("click",function(){
 if(picks[c.dataset.n])delete picks[c.dataset.n];else picks[c.dataset.n]=1;save();refresh()})});
var only=document.getElementById("only");
only.addEventListener("click",function(){var on=!document.body.classList.contains("only");
 document.body.classList.toggle("only",on);only.setAttribute("aria-pressed",on)});
function toast(t){var e=document.getElementById("toast");e.textContent=t;e.classList.add("show");
 setTimeout(function(){e.classList.remove("show")},2200)}
document.getElementById("copy").addEventListener("click",function(){var a=line();
 if(!a.length){toast("Pick a sound first (tap a heart)");return}
 var t="My picks: "+a.join(", "),out=document.getElementById("out");out.value=t;
 function shown(){out.style.display="block";out.focus();out.select();toast("Copy the text above")}
 if(navigator.clipboard&&navigator.clipboard.writeText){navigator.clipboard.writeText(t).then(function(){
  toast("Copied "+a.length+" picks. Paste them in the chat.")},shown)}else{shown()}});
refresh();
})();
</script>
</body></html>
"""

if __name__ == "__main__":
    main(*sys.argv[1:4])
