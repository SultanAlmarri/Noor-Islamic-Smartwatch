## Design brief (read after /tmp/claude-0/brief.md; where the two disagree, THIS one wins for your screens)

The owner (30 Nov 2026), his words: "I want some certain screens to look absolutely professional and just like Apple
would make them. I want these screens to be top-notch ... the first time you install and open the app, the intro screens
... the alarm screen, when an alarm rings, that screen should be absolutely professional and Apple-like and top-notch ...
the welcoming screens should be professional like Apple, and brief, not too long, not too short ... I really care about
the design of them and the appearance. Maybe animations or interactive stuff. Do what you see fit. Ask yourself if Apple
would ship this." He chose this model because he "wanted the best AI in the world. Don't disappoint me."

So for YOUR screens a visible redesign is the task (the rest of 0.33 is invisible optimisation; do not change other
screens). The bar is not "tidy": it is a screen a designer at Apple would be proud of. What that means in practice:

- **One idea per screen, said once.** Few words, each earning its place; a clear hierarchy (one focal element, one
  primary action); generous, consistent spacing on a 4/8 dp rhythm; optical alignment; nothing generic or decorative
  for its own sake. Minhad's identity is the real sky of the moment (docs/DESIGN.md; `ui/theme/Backdrop.kt`, the glass,
  the gold `NoorColors`, IBM Plex Sans / Plex Sans Arabic); use it: these screens should feel like they could belong to
  no other app.
- **Motion with meaning**: entrances staggered by hierarchy, spring physics (no linear tweens for position), shared
  elements that carry over between steps instead of cutting, interruptible, 60/120 fps safe (animate only transform/alpha
  on layers; no per-frame allocation or recomposition of the page; no blur that costs frames on old phones), haptics on
  commitment (confirm/stop), and all of it honours "remove animations"/the app's animations-off setting (then: simple
  cross-fades or none) and stops when the screen is not visible (battery).
- **Interaction that teaches or delights, not gimmicks**: something the hand can do that shows what the app is.
- **Every state designed**: English and Arabic (true RTL: mirrored layout, Arabic typography with its own line heights;
  the sky scene itself is never mirrored), Western and Arabic-Indic digits, 12/24 h, font scale 85–200%, small phones
  (320 dp wide, 568 dp tall), tall phones, foldables' inner screen, landscape, dark surroundings at 4 a.m. (no white
  flash), light theme where the page has one, gesture and 3-button navigation insets, display cutouts, TalkBack (labels,
  order, actions; nothing conveyed by colour or motion alone), contrast (text ≥ 4.5:1, large ≥ 3:1: the app has
  `ThemeContrastTest`; follow it).
- **Rules that stay** (CLAUDE.md): nature-only scenery (no buildings, mosques, people); religious text only what the app
  already carries as verified (docs/DUA_TIMES.md) — do NOT add new religious wording, hadith or du'a; Android's
  permission rules respected (ask in context, explain before the system dialog, never nag, a refusal always leaves a
  working app); honest wording; no outside links; fully offline.

**How to work (design process, not just code):**
1. Study the current screens (renders named in your task; read them with the Read tool) and write down, bluntly, what a
   senior Apple designer would criticise.
2. Sketch 2–3 distinct concepts as real renders (Robolectric design tests write PNGs to app/build/design/...; follow the
   existing design tests' pattern: one @Test per class; include motion frames at several timestamps so animation can
   be judged in stills). Put them side by side, criticise each, choose one, say why in your notes.
3. Build the chosen one fully, then iterate at least three critique rounds on the renders (spacing, type sizes and
   weights, colour, the balance of the composition, what the eye lands on first, Arabic). Compare against the best of
   Apple's own first-run and alarm screens from your knowledge of iOS (Clock's alarm, Sleep's wake-up, Fitness+/Journal/
   Weather onboarding): not to copy, to match the level of restraint and finish.
4. Lock it with tests: layout (nothing clipped/overlapping at every size/language/font scale), contrast, the flow's
   logic (each permission outcome), no text in the other language, animations-off path, and performance (no
   recomposition of the whole page per frame).
5. Update the existing tests and renders that show these screens honestly (ScreenshotTest and the design tests): a
   changed expectation because the design changed is fine; a weakened check is not.

Deliver docs/<AREA>_033_NOTES.md with: the critique of the old screens, the concepts and why this one, every state's
render file name, what was tested, what could not be (no device here: say so), and what you would still improve.
The lead will have an independent reviewer judge your renders ("would Apple ship this?") and will come back with
its findings: expect another round.
