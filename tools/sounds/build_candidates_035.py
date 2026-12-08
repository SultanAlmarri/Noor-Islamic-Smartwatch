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

usage: build_candidates_035.py <selection.json> <ogg_dir> <page_dir> [<storage_key>]

The page (third version, the owner's word of 7 December 2026: "an easier way to choose ... a lot more") opens in
Listen: one sound at a time, its short version playing by itself, with Keep and Next (both go on), Back, Replay and
Play full, a filter per group, and the place and the kept sounds remembered on the device. "All sounds" is the list;
"My picks" lists the kept sounds with Copy my picks. Full versions are 96 kbit/s MP3, short ones 128. The shortlist
(shortlist_035.json, about 30 of the 105, chosen by the owner's word of 7 December 2026) is built with its own
storage key so its picks do not mix with the long list's.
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
    ("clocks", "Alarm clock", "منبّه"),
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


def main(sel_path, ogg_dir, page_dir, key="minhad-sound-picks-035", kbps=128, full_kbps=96):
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
        mp3(full, os.path.join(page_dir, "a", f"{n:03d}_full.mp3"), full_kbps)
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
    write_page(records, page_dir, key)


def secs(s):
    return f"{s:.1f} s" if s < 10 else f"{round(s)} s"


SEARCH_KIND = dict(birds="birds", doves="doves", roosters="roosters", water="water", night="night creatures",
                   wind="wind and leaves", bells="small bells", clocks="an alarm clock")
SHORT = dict(birds="Birds", doves="Doves", roosters="Roosters", water="Water", night="Night", wind="Wind",
             bells="Bells", clocks="Alarm")


def write_page(records, page_dir, key, groups_def=GROUPS, repeat=1, gap_ms=600, lead="Each sound plays by itself.",
               each="each in a short and a full version"):
    """One self-contained page: Listen (one sound at a time, the default), All sounds (the list), My picks. With
    repeat=2 (the single calls, 0.35's fourth page) every short version plays twice with gap_ms between, as an alert
    would."""
    data = [dict(n=r["num"], g=r["group"], name=r["name"], d=r["desc"], c=r["credit_line"],
                 s=secs(r["short_s"]), f=secs(r["full_s"])) for r in records]
    groups = [dict(id=g, name=nm, short=SHORT[g], ar=ar, n=sum(1 for r in records if r["group"] == g))
              for g, nm, ar in groups_def if any(r["group"] == g for r in records)]
    kinds = ", ".join(SEARCH_KIND[g["id"]] for g in groups)
    what = "nature" if all(g["id"] not in ("bells", "clocks") for g in groups) else "nature and everyday"
    page = (TEMPLATE.replace("%%COUNT%%", str(len(records))).replace("%%KINDS%%", kinds).replace("%%WHAT%%", what)
            .replace("%%KEY%%", key).replace("%%REPEAT%%", str(repeat)).replace("%%GAP%%", str(gap_ms))
            .replace("%%LEAD%%", lead).replace("%%EACH%%", each)
            .replace("%%DATA%%", json.dumps(data, ensure_ascii=False).replace("</", "<\\/"))
            .replace("%%GROUPS%%", json.dumps(groups, ensure_ascii=False)))
    open(os.path.join(page_dir, "index.html"), "w", encoding="utf-8").write(page)


TEMPLATE = """<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8">
<meta name="claude:search" content="A listening page of %%COUNT%% real %%WHAT%% recordings (%%KINDS%%), %%EACH%%, for choosing alert sounds. One sound at a time plays automatically; the listener taps Keep or Next, can filter by group, browse the whole list, and copy the kept sounds. Dark, phone-first, like swiping through a sound picker.">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<title>Minhad · Choose your alert sounds</title>
<style>
:root{--bg:#0a0d12;--card:#141a22;--card2:#1b2330;--line:#263042;--text:#eef2f7;--mute:#93a0b4;--gold:#e2bd72;
--pick:#ff5c7a;--dock:calc(152px + env(safe-area-inset-bottom))}
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
html,body{margin:0;background:var(--bg);color:var(--text);font:16px/1.45 -apple-system,BlinkMacSystemFont,"Segoe UI",
Roboto,"Helvetica Neue",Arial,sans-serif}
button{font:inherit;color:inherit;cursor:pointer}
header{position:sticky;top:0;z-index:6;background:rgba(10,13,18,.95);backdrop-filter:blur(10px);
-webkit-backdrop-filter:blur(10px);border-bottom:1px solid var(--line);
padding:calc(10px + env(safe-area-inset-top)) 12px 8px}
.hin{max-width:720px;margin:0 auto}
h1{font-size:17px;margin:0 2px 8px;font-weight:650}
h1 span{color:var(--gold)}
.tabs{display:grid;grid-template-columns:1fr 1fr 1fr;gap:6px;background:var(--card);border:1px solid var(--line);
border-radius:14px;padding:4px}
.tabs button{height:44px;border:0;border-radius:10px;background:none;color:var(--mute);font-weight:650;font-size:15px}
.tabs button[aria-selected=true]{background:var(--card2);color:var(--text)}
.tabs b{color:var(--pick)}
.chips{display:flex;gap:6px;overflow-x:auto;margin:8px -12px 0;padding:0 12px;scrollbar-width:none}
.chips::-webkit-scrollbar{display:none}
.chips button{flex:none;height:38px;padding:0 14px;border-radius:999px;border:1px solid var(--line);background:var(--card);
color:var(--text);font-size:14px}
.chips button[aria-pressed=true]{background:var(--gold);color:#1b1406;border-color:var(--gold);font-weight:700}
main{max-width:720px;margin:0 auto;padding:12px 12px var(--dock)}
.view{display:none}.view.on{display:block}
/* Listen */
.prog{display:flex;justify-content:space-between;color:var(--mute);font-size:14px;margin:2px 4px 8px}
.prog b{color:var(--text)}
.track{height:4px;background:var(--card2);border-radius:4px;overflow:hidden;margin:0 4px 14px}
.track i{display:block;height:100%;width:0;background:var(--gold);transition:width .3s}
.big{background:var(--card);border:1px solid var(--line);border-radius:22px;padding:20px 18px;min-height:300px;
display:flex;flex-direction:column;position:relative}
.big.kept{border-color:var(--pick);background:linear-gradient(180deg,#22161c,var(--card) 70%)}
.big .row{display:flex;align-items:center;gap:10px}
.big .num{font-size:15px;font-weight:700;color:var(--gold);background:var(--card2);border-radius:10px;padding:5px 10px;
font-variant-numeric:tabular-nums}
.big .grp{color:var(--mute);font-size:14px}
.big .kh{margin-left:auto;width:48px;height:48px;border-radius:14px;border:1px solid var(--line);background:var(--card2);
display:flex;align-items:center;justify-content:center;padding:0}
.big h2{font-size:30px;line-height:1.15;margin:18px 0 8px;letter-spacing:-.01em}
.big p.d{color:#c4cdda;font-size:17px;margin:0 0 14px}
.big p.c{color:#6f7b8e;font-size:12px;margin:auto 0 0}
.wave{height:6px;background:var(--card2);border-radius:6px;overflow:hidden;margin:6px 0 14px}
.wave i{display:block;height:100%;width:0;background:var(--gold)}
.small{display:grid;grid-template-columns:1fr 1fr 1.25fr;gap:8px;margin-top:12px}
.small button{height:56px;border-radius:14px;border:1px solid var(--line);background:var(--card2);font-size:15px;font-weight:600}
.small button.on{border-color:var(--gold);color:var(--gold)}
.end{display:none;text-align:center;padding:30px 10px}
.end h2{margin:0 0 8px}.end p{color:var(--mute)}
.end button{height:56px;border-radius:14px;border:1px solid var(--line);background:var(--card2);padding:0 18px;
font-weight:700;margin:6px}
.start{position:absolute;inset:0;border-radius:22px;background:rgba(14,18,25,.96);display:flex;flex-direction:column;
align-items:center;justify-content:center;gap:10px;text-align:center;padding:20px}
.start button{height:64px;padding:0 30px;border-radius:18px;border:0;background:var(--gold);color:#1b1406;font-size:19px;
font-weight:800}
.start p{color:var(--mute);margin:0}
.dock{position:fixed;left:0;right:0;bottom:0;z-index:7;background:rgba(14,18,25,.97);border-top:1px solid var(--line);
backdrop-filter:blur(12px);-webkit-backdrop-filter:blur(12px);padding:10px 12px calc(12px + env(safe-area-inset-bottom))}
.dock .in{max-width:720px;margin:0 auto}
.pair{display:grid;grid-template-columns:1fr 1fr;gap:10px}
.pair button{height:76px;border-radius:20px;font-size:21px;font-weight:800;display:flex;align-items:center;
justify-content:center;gap:10px;border:1px solid var(--line)}
#keep{background:#3a1a24;border-color:var(--pick);color:#ffd5de}
#keep svg{width:28px;height:28px;fill:var(--pick)}
#next{background:var(--gold);color:#1b1406;border-color:var(--gold)}
.hint{color:#6f7b8e;font-size:12px;text-align:center;margin:8px 0 0}
.dock .lst{display:none;align-items:center;gap:10px}
.dock .lst .c{flex:1;font-size:15px}.dock .lst .c b{color:var(--pick);font-size:20px}
.dock .lst button{height:56px;border-radius:14px;border:0;padding:0 18px;font-weight:800;font-size:16px;
background:var(--gold);color:#1b1406}
body.v-all .pair,body.v-all .hint,body.v-picks .pair,body.v-picks .hint{display:none}
body.v-all .dock .lst,body.v-picks .dock .lst{display:flex}
/* list cards */
.card{background:var(--card);border:1px solid var(--line);border-radius:18px;padding:14px 14px 10px;margin:0 0 12px}
.card.kept{border-color:var(--pick)}
.card .top{display:flex;gap:12px;align-items:flex-start}
.card .num{flex:none;min-width:46px;height:30px;border-radius:10px;background:var(--card2);color:var(--gold);font-weight:700;
display:flex;align-items:center;justify-content:center;font-size:15px;font-variant-numeric:tabular-nums}
.card .tt{flex:1;min-width:0}.card h3{margin:2px 0;font-size:17px}.card .d{margin:0;color:var(--mute);font-size:14px}
.hb{flex:none;width:56px;height:56px;border-radius:14px;border:1px solid var(--line);background:var(--card2);
display:flex;align-items:center;justify-content:center;padding:0}
.hb svg,.kh svg{width:26px;height:26px;fill:none;stroke:var(--mute);stroke-width:1.8}
.kept .hb,.big.kept .kh{border-color:var(--pick);background:#3a1a24}
.kept .hb svg,.big.kept .kh svg{fill:var(--pick);stroke:var(--pick)}
.btns{display:grid;grid-template-columns:1fr 1fr;gap:10px;margin:12px 0 8px}
.play{position:relative;overflow:hidden;height:56px;border-radius:14px;border:1px solid var(--line);background:var(--card2);
font-size:16px;font-weight:600;display:flex;align-items:center;justify-content:center;gap:10px;padding:0 10px}
.play i{width:0;height:0;border-left:12px solid var(--gold);border-top:8px solid transparent;border-bottom:8px solid transparent}
.play.on{border-color:var(--gold);color:var(--gold)}
.play.on i{width:12px;height:14px;border:0;border-left:4px solid var(--gold);border-right:4px solid var(--gold)}
.play .bar{position:absolute;left:0;bottom:0;height:3px;width:0;background:var(--gold)}
.rm{height:56px;border-radius:14px;border:1px solid var(--line);background:none;color:var(--mute);padding:0 14px}
.cred{margin:2px;color:#6f7b8e;font-size:11.5px;line-height:1.35}
.gh{font-size:19px;margin:22px 4px 10px;display:flex;gap:10px;align-items:center}
.gh .ar{color:var(--mute);font-weight:500;font-size:16px}.gh .n{margin-left:auto;color:var(--mute);font-size:13px}
.empty{color:var(--mute);text-align:center;padding:40px 10px}
#out{display:none;width:100%;font:13px/1.4 ui-monospace,Menlo,monospace;background:#0d1118;color:var(--text);
border:1px solid var(--line);border-radius:10px;padding:8px;margin:0 0 8px}
#toast{position:fixed;left:50%;bottom:calc(var(--dock) + 8px);transform:translateX(-50%);background:#2a3446;color:#fff;
padding:10px 16px;border-radius:12px;font-size:14px;opacity:0;transition:opacity .25s;pointer-events:none;z-index:10;
max-width:90vw;text-align:center}
#toast.show{opacity:1}
footer{color:#6f7b8e;font-size:12px;margin:18px 4px}
</style></head>
<body class="v-listen">
<header><div class="hin">
<h1><span>Minhad</span> · Choose your alert sounds</h1>
<div class="tabs" role="tablist"><button id="t-listen" aria-selected="true">Listen</button>
<button id="t-all" aria-selected="false">All sounds</button>
<button id="t-picks" aria-selected="false">My picks <b id="pc">0</b></button></div>
<div class="chips" id="chips"></div></div></header>
<main>
<section class="view on" id="v-listen">
<div class="prog"><span id="pos"></span><span id="kc"></span></div>
<div class="track"><i id="trk"></i></div>
<div class="big" id="big">
<div class="row"><span class="num" id="bn"></span><span class="grp" id="bg"></span>
<button class="kh" id="kh" aria-label="Keep this sound">%%HEART%%</button></div>
<h2 id="bt"></h2><p class="d" id="bd"></p>
<div class="wave"><i id="wv"></i></div>
<p class="c" id="bc"></p>
<div class="start" id="start"><button id="go">▶ Start listening</button><p id="sp">%%LEAD%%
Tap <b>Keep</b> to keep it or <b>Next</b> to skip.</p></div>
</div>
<div class="small"><button id="back">◀ Back</button><button id="replay">↻ Replay</button>
<button id="full">▶ Full</button></div>
<div class="end" id="end"><h2>That was every sound here</h2><p id="endp"></p>
<button id="again">Start this group again</button><button id="seepicks">See my picks</button></div>
<footer>Every sound is a real recording (nothing generated) under a licence that allows its use in the app: public
domain, CC0, CC BY or CC BY-SA, credited under each sound. Your place and your picks are kept on this device.
Keys: → Next, ↑ or K Keep, ← Back, Space Replay.</footer>
</section>
<section class="view" id="v-all"></section>
<section class="view" id="v-picks"></section>
</main>
<div id="toast"></div>
<div class="dock"><div class="in"><textarea id="out" rows="3" readonly></textarea>
<div class="pair"><button id="keep">%%HEART%%<span>Keep</span></button><button id="next">Next ▶</button></div>
<p class="hint" id="hint">Keep and Next both go on to the next sound.</p>
<div class="lst"><div class="c"><b id="pc2">0</b> kept</div><button id="copy">Copy my picks</button></div>
</div></div>
<script>
(function(){
var D=%%DATA%%,G=%%GROUPS%%,KEY="%%KEY%%",REP=%%REPEAT%%,GAP=%%GAP%%;
var st={kept:{},pos:{},filter:"all"};
try{var o=JSON.parse(localStorage.getItem(KEY)||"null");if(o&&o.kept)st=o}catch(e){}
if(!st.pos)st.pos={};if(!st.filter)st.filter="all";
function save(){try{localStorage.setItem(KEY,JSON.stringify(st))}catch(e){}}
var $=function(i){return document.getElementById(i)};
var byN={};D.forEach(function(x){byN[x.n]=x});
var gname={};G.forEach(function(g){gname[g.id]=g});
var audio=new Audio(),playing=null,started=false,view="listen";
function list(){return st.filter==="all"?D:D.filter(function(x){return x.g===st.filter})}
function idx(){var l=list(),i=st.pos[st.filter]||0;return Math.max(0,Math.min(i,l.length))}
function keptN(){return Object.keys(st.kept).length}
function toast(t){var e=$("toast");e.textContent=t;e.classList.add("show");clearTimeout(toast.t);
 toast.t=setTimeout(function(){e.classList.remove("show")},2200)}
// audio
function stopA(){audio.pause();if(playing&&playing.timer)clearTimeout(playing.timer);if(playing&&playing.btn){playing.btn.classList.remove("on");
 var b=playing.btn.querySelector(".bar");if(b)b.style.width="0"}playing=null;$("wv").style.width="0";$("full").classList.remove("on")}
function play(src,btn,tag,times){stopA();playing={src:src,btn:btn,tag:tag,left:times||1};if(btn)btn.classList.add("on");audio.src=src;
 audio.currentTime=0;var p=audio.play();if(p&&p.catch)p.catch(function(){if(playing&&playing.src===src)stopA()})}
audio.addEventListener("timeupdate",function(){if(!playing||!audio.duration)return;var w=(100*audio.currentTime/audio.duration)+"%";
 if(playing.btn){var b=playing.btn.querySelector(".bar");if(b)b.style.width=w}if(playing.tag)$("wv").style.width=w});
audio.addEventListener("ended",function(){var p=playing;if(p&&p.left>1){p.left--;p.timer=setTimeout(function(){
 if(playing===p){audio.currentTime=0;var q=audio.play();if(q&&q.catch)q.catch(function(){})}},GAP);return}
 var t=playing&&playing.tag;stopA();if(t)$("wv").style.width="100%"});
function src(n,k){return "a/"+("00"+n).slice(-3)+"_"+k+".mp3"}
// chips
function chips(){var c=$("chips");c.innerHTML="";[{id:"all",short:"All",n:D.length}].concat(G).forEach(function(g){
 var b=document.createElement("button");b.textContent=g.short+" "+g.n;b.setAttribute("aria-pressed",st.filter===g.id);
 b.onclick=function(){st.filter=g.id;save();chips();stopA();if(view==="listen")show(started);else if(view==="all")renderAll()};
 c.appendChild(b)});c.style.display=view==="picks"?"none":"flex"}
// listen
function show(auto){var l=list(),i=idx();$("pc").textContent=$("pc2").textContent=keptN();
 $("kc").textContent=keptN()+" kept";
 if(i>=l.length){$("big").style.display="none";$("end").style.display="block";
  $("endp").textContent="You heard "+(l.length===1?"the one sound":"all "+l.length+" sounds")+(st.filter==="all"?"":" in this group")+". You have kept "+keptN()+" in all.";
  $("pos").innerHTML="<b>"+l.length+"</b> of "+l.length;$("trk").style.width="100%";$("keep").disabled=$("next").disabled=true;return}
 $("keep").disabled=$("next").disabled=false;$("big").style.display="flex";$("end").style.display="none";
 var x=l[i];$("bn").textContent="#"+x.n;$("bg").textContent=gname[x.g].name+(REP>1?(x.g==="water"?" · one drop, ":" · one call, ")+x.s:"");$("bt").textContent=x.name;$("bd").textContent=x.d;
 $("bc").textContent=x.c;$("big").classList.toggle("kept",!!st.kept[x.n]);
 $("full").textContent="▶ Full · "+x.f;
 $("pos").innerHTML="<b>"+(i+1)+"</b> of "+l.length+(st.filter==="all"?"":" "+gname[st.filter].short.toLowerCase());
 $("trk").style.width=(100*i/l.length)+"%";$("start").style.display=started?"none":"flex";
 if(!started&&i>0)$("go").textContent="▶ Continue from #"+x.n;
 if(auto)play(src(x.n,"short"),null,"s",REP)}
function cur(){var l=list(),i=idx();return i<l.length?l[i]:null}
function go(d){var l=list();st.pos[st.filter]=Math.max(0,Math.min(idx()+d,l.length));save();show(started)}
function keep(){var x=cur();if(!x)return;st.kept[x.n]=1;save();toast("Kept #"+x.n+" "+x.name);go(1)}
$("go").onclick=function(){started=true;show(true)};
$("next").onclick=function(){started=true;go(1)};
$("keep").onclick=function(){started=true;keep()};
$("back").onclick=function(){started=true;go(-1)};
$("replay").onclick=function(){var x=cur();if(!x)return;started=true;$("start").style.display="none";play(src(x.n,"short"),null,"s",REP)};
$("full").onclick=function(){var x=cur();if(!x)return;started=true;$("start").style.display="none";
 if(playing&&playing.tag==="f"){stopA();return}play(src(x.n,"full"),$("full"),"f")};
$("kh").onclick=function(){var x=cur();if(!x)return;if(st.kept[x.n])delete st.kept[x.n];else st.kept[x.n]=1;save();show(false)};
$("again").onclick=function(){st.pos[st.filter]=0;save();show(true)};
$("seepicks").onclick=function(){tab("picks")};
document.addEventListener("keydown",function(e){if(view!=="listen"||e.target.tagName==="TEXTAREA")return;
 if(e.key==="ArrowRight"){e.preventDefault();$("next").click()}
 else if(e.key==="ArrowUp"||e.key==="k"||e.key==="K"){e.preventDefault();$("keep").click()}
 else if(e.key==="ArrowLeft"){e.preventDefault();$("back").click()}
 else if(e.key===" "){e.preventDefault();$("replay").click()}});
// cards for All and My picks
var HEART='%%HEART%%';
function card(x,picks){var a=document.createElement("article");a.className="card"+(st.kept[x.n]?" kept":"");
 a.innerHTML='<div class="top"><span class="num">#'+x.n+'</span><div class="tt"><h3></h3><p class="d"></p></div>'+
 (picks?'<button class="rm">Remove</button>':'<button class="hb" aria-label="Keep #'+x.n+'">'+HEART+'</button>')+
 '</div><div class="btns"><button class="play" data-k="short"><i></i><span>Short · '+x.s+'</span><b class="bar"></b></button>'+
 '<button class="play" data-k="full"><i></i><span>Full · '+x.f+'</span><b class="bar"></b></button></div><p class="cred"></p>';
 a.querySelector("h3").textContent=x.name;a.querySelector(".d").textContent=x.d;a.querySelector(".cred").textContent=x.c;
 a.querySelectorAll(".play").forEach(function(b){b.onclick=function(){if(playing&&playing.btn===b){stopA();return}
  play(src(x.n,b.dataset.k),b,null,b.dataset.k==="short"?REP:1)}});
 var h=a.querySelector(".hb");if(h)h.onclick=function(){if(st.kept[x.n])delete st.kept[x.n];else st.kept[x.n]=1;save();
  a.classList.toggle("kept",!!st.kept[x.n]);$("pc").textContent=$("pc2").textContent=keptN()};
 var r=a.querySelector(".rm");if(r)r.onclick=function(){delete st.kept[x.n];save();renderPicks();toast("Removed #"+x.n)};
 return a}
function renderAll(){var v=$("v-all");v.innerHTML="";G.forEach(function(g){if(st.filter!=="all"&&st.filter!==g.id)return;
 var h=document.createElement("h3");h.className="gh";h.innerHTML='<span></span><span class="ar"></span><span class="n"></span>';
 h.children[0].textContent=g.name;h.children[1].textContent=g.ar;h.children[2].textContent=g.n;v.appendChild(h);
 D.forEach(function(x){if(x.g===g.id)v.appendChild(card(x,false))})});$("pc").textContent=$("pc2").textContent=keptN()}
function renderPicks(){var v=$("v-picks");v.innerHTML="";var k=D.filter(function(x){return st.kept[x.n]});
 $("pc").textContent=$("pc2").textContent=k.length;
 if(!k.length){v.innerHTML='<p class="empty">No sounds kept yet. In <b>Listen</b>, tap <b>Keep</b> on the ones you like.</p>';return}
 var h=document.createElement("h3");h.className="gh";h.textContent="Your "+k.length+" kept sounds";v.appendChild(h);
 k.forEach(function(x){v.appendChild(card(x,true))})}
function tab(t){view=t;stopA();["listen","all","picks"].forEach(function(n){$("t-"+n).setAttribute("aria-selected",n===t);
 $("v-"+n).classList.toggle("on",n===t)});document.body.className="v-"+t;$("out").style.display="none";chips();
 if(t==="all")renderAll();if(t==="picks")renderPicks();if(t==="listen")show(false);window.scrollTo(0,0)}
$("t-listen").onclick=function(){tab("listen")};$("t-all").onclick=function(){tab("all")};$("t-picks").onclick=function(){tab("picks")};
$("copy").onclick=function(){var k=D.filter(function(x){return st.kept[x.n]});
 if(!k.length){toast("Keep a sound first");return}
 var t="My picks: "+k.map(function(x){return "#"+x.n+" "+x.name}).join(", "),out=$("out");out.value=t;
 function shown(){out.style.display="block";out.focus();out.select();toast("Copy the text above")}
 if(navigator.clipboard&&navigator.clipboard.writeText){navigator.clipboard.writeText(t).then(function(){
  toast("Copied "+k.length+" picks. Paste them in the chat.")},shown)}else{shown()}};
chips();show(false);
})();
</script>
</body></html>
""".replace("%%HEART%%", '<svg viewBox="0 0 24 24"><path d="M12 21s-7.5-4.6-9.6-9.3C.9 8.2 3 4.5 6.6 4.5c2.1 0 3.6 '
            '1.2 4.4 2.5.8-1.3 2.3-2.5 4.4-2.5 3.6 0 5.7 3.7 4.2 7.2C19.5 16.4 12 21 12 21z"/></svg>')
if __name__ == "__main__":
    main(*sys.argv[1:5])
