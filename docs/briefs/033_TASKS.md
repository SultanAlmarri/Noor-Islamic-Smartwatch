# The 0.33 helpers' tasks (as given by the lead, 30 November 2026)

Each helper works in `.claude/worktrees/<name>` on its branch, under `033_COMMON_BRIEF.md` (and, for the redesigns,
`033_DESIGN_BRIEF.md`, which overrides it for their screens). Its notes: `docs/<AREA>_033_NOTES.md` on its branch.
If a helper stops (a usage limit, a session's end), a new one continues from its branch: read the briefs, this task,
the branch's notes and `git log release/033..HEAD`, then carry on.

## fix/033-widgets (WIDGETS)
A. Widgets: (1) remove the Arabic-only "Row order" option (old saved widgets: read and ignore); (2) fix the contrast rule
two random mixes failed in `WidgetGalleryTest` ("mix_6_sky_360x176: set 17:40 4.4:1", "mix_33_today_176x372:
row_name_marked Maghrib 4.5:1") so every reachable combination passes, and widen the test's sample so it cannot hide
again; (3) bug hunt and cost of the widgets' drawing (every kind × layout × size, both languages, digits, 12/24 h,
midnight, Friday, Ramadan, polar days, no place, long names, font scale, backgrounds; the editor's state; RemoteViews
bitmap sizes; no rebuild when nothing changed). B. A second, adversarial pass over the alarms and the Adhan (`alerts/`):
Robolectric tests simulating reboot (also before unlock), update, clock set across a prayer, time-zone change, DST days,
a prayer at 00:00, two alerts in one minute, late delivery in Doze (intended rule?), delivered twice, during a playing
Adhan, process death in playback, audio focus loss, silent/vibrate × the app's settings, volume restored after gradual
volume if killed, missing imported sounds, permissions revoked, a year walked for 6 places checking each enabled prayer
rings exactly once. Fix each real defect at its cause, with its test.

## fix/033-uiperf (UIPERF)
Performance of the whole phone app outside the sky renderer and the Sun drag (fix/033-render owns `app/.../sky/*`,
LivingSky, SetClouds, PaintedLand and the drag path): cold start (the 0.32 baseline: 3.3–7.6 s on GitHub's emulator,
58 main-thread disk reads + 4 writes at start through `AppContainer.<init>`, `CustomSounds.<init>`, `DayCache.<init>`,
`NoorApplication.start/onCreate`; see `docs/briefs/smooth-before-032/`), the baseline profile (stale since 0.18?),
Compose stability and recomposition (tests that lock: one second on the home screen recomposes only the countdown; a
scroll frame recomposes no unchanged row; a tab switch composes once; typing in the location search searches off the
main thread), scrolling and tab switches (p50 60–90 ms per frame in the baseline), lists, memory on 1–2 GB phones,
jank outside Compose (runBlocking, binder calls in composition, formatters per call). No visible change: identical
pixels proved with the render tests. Update `tools/devicetest/smooth.sh` where a measurement is missing.

## design/033-welcome (WELCOME)
Redesign the first run (`ui/onboarding/`) to Apple's level: three moments instead of five pages: (1) a cover that shows
the app (a living sky, the Sun along its arc lighting the prayers' marks, following the finger), the logo, one line,
one button; (2) the place: one ask, one line of reassurance, then recognition (the place and the next prayer); (3) the
Adhan: a preview of the default voice, "Turn on the Adhan" walking the system prompts in sequence without a page each;
"Not now" always. Background location leaves the first run (reachable in Settings). A finale into the home screen's sky
(the opening). One sky behind all three, continuity, swipe back, state kept, double-tap safe (`rememberSingleLauncher`),
tablets/landscape. Same permission outcomes and saved data as before.

## design/033-ring (RING)
Redesign the ringing screen (`app/.../adhan/AdhanAlertActivity.kt`, `Screen.ALARM_RING`) for the user's alarms and the
Adhan (and reminders, Shuruq, Jumu'ah): the drawn sky of that moment (instant, cheap, never failing over the lock
screen), the prayer's name or the alarm's label as the hero, the sound made visible (its real progress), a clear
hierarchy of actions safe for a half-asleep hand (slide or hold to stop vs large buttons, with plain TalkBack actions),
a calm end state, every case and state (snoozed, gradual volume, a call, landscape, 200% font, Arabic, 24 h, noon's
bright sky contrast). The alert engine's behaviour unchanged; `alerts/` touched only read-only and minimally. Update
`tools/devicetest` scripts for the new screen (device-alerts.yml).

## design/033-wedit (WEDIT)
Make the widget editor (`app/.../widget/WidgetConfigActivity.kt` with WidgetOffer/WidgetOptions/WidgetSheet; also
Settings → Widgets' defaults) intuitive: the live preview pinned and touchable (tap a part to edit it); a row of 5–7
ready-made styles first; three or four tabs (Layout as pictures, Look, Show — only what the layout can show —, More);
plain words; Undo; Done always reachable; no ghost widget on cancel; state kept. Data model and widget drawing
unchanged (saved options still load; WidgetRender untouched). New code in `widget/editor/`, the old UI removed at the end.
Six everyday tasks counted in taps, old vs new. Siblings with the Studio's redesign.

## design/033-studio (STUDIO)
Make Minhad Studio (`ui/watch/studio/*`, `ui/watch/FaceEditor.kt`) intuitive: two modes — Choose (the five presets and
saved designs as a large gallery, "Set on my watch", "Customise") and Customise (the watch large and pinned, its places
touchable, a bottom sheet of pictured choices, drag between places with haptics and an accessible "Move to…", at most
four tabs: Content, Style, Dial, Always-on); sending to the watch a first-class honest state at one button; Undo/Redo,
reset with confirmation, nothing lost; saved designs manageable. The renderer, the design format, the presets and the
watch side unchanged. Six everyday tasks counted in taps, old vs new. Siblings with the widget editor's redesign.

## fix/033-render, round 2 (RENDER)
The Sun drag is the release's first priority (the owner: "sometimes ... a bit choppy"): hitches (pictures decoded or
uploaded and programs linked in mid-drag, GC, pacing against vsync and 120 Hz, input latency, the drag-scale switch),
per-frame CPU at all three levels, the GPU cost of a High picture pass by pass (cache passes whose inputs change slowly,
skip passes that contribute nothing, identical pixels checked with the WebGL bench), a replay harness locking zero
decodes/uploads/links and bounded allocations per drag frame after warm-up, frame-time logging in the bench build and
`smooth.sh`.

## fix/033-sunhome, round 2 (SUNHOME)
The Sun's curve at rise and set: round 1's straight line at the real Sun's angle still turns within ~3 dp of a drag.
Wanted: the disc leaves the path gently over 5–8 disc radii of sideways travel (lowered by r·u², u by x), tangent at the
departure, the upper edge on the horizon exactly at the true sunset, still descending; ideally its final direction that
of the path's dotted continuation; scaled down on short paths; mirrored at sunrise; all levels and the bench. Tests: a
bound on the track's turning per dp everywhere (the lock against any hook), the 0.31/0.32 invariants kept. Film-strip
renders (one-minute steps, 30 min before to 3 after, cropped at 3×) new vs 0.32 for the lead.
