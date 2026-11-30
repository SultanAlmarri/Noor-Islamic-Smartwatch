## Common brief (read first)

Minhad (formerly Noor): an Islamic prayer-time app for Android phones (`app`) and Wear OS / Galaxy Watch (`wear`), with
shared modules `core/prayer` (pure Kotlin engine), `alerts`, `shared`, `face`. Repo root /home/user/Noor-Islamic-Smartwatch;
read its CLAUDE.md first (rules: prayer accuracy first; never edit `legacy/`; never weaken or delete tests to pass; never
fabricate results; Android permissions respected), then the parts of docs/HANDOVER.md and docs/ that concern your area.

**Release 0.33, the owner's words (30 Nov 2026):** "the next update totally focused on optimization and bug finding ...
make it run way better without reducing any of the quality and I don't want to see any changes, visible changes or anything
in the app ... Allow it to run on a potato with no problem and while using almost no battery life ... the size of the app,
70 megabytes, it's a bit much, optimize that without having any effect on the app ... the most thorough bug hunt yet ...
find every single bug ... run like butter even on the highest settings ... this app must be able to work fully offline."

So: **NO visible or behavioural change** to anything that works (same pixels, same layout, same sounds, same features).
Optimisations must be provably equivalent (same output) or invisible (e.g. not redrawing when nothing changed by a
visible amount, work moved off the main thread, caching). Bug fixes change only the buggy behaviour. If a fix or
optimisation would be visible, don't do it; list it in your report for the owner instead.

**Your worktree:** you work ONLY in the git worktree and branch named in your task (already created from `release/033`,
with local.properties). Other helpers work on other branches at the same time in other areas; stay in your area's files
where you can, and keep edits to shared files (e.g. TodayScreen.kt, strings.xml, build.gradle.kts) small and surgical
so the lead can merge.

**Machine:** 4 cores, 15 GB shared by 7 helpers. Gradle ONLY like this (one build at a time, machine-wide lock):
`flock /tmp/noor-gradle.lock ./gradlew --no-parallel -Dorg.gradle.jvmargs=-Xmx3g <tasks> -Probolectric.repo=https://maven-central.storage-download.googleapis.com/maven2/`
Run targeted tests (`--tests ...`) for what you touch; batch several test classes into one Gradle call (each call waits
for the lock). Do NOT run `./gradlew --stop` (it kills other helpers' builds). Start long builds with `run_in_background`
and wait with Monitor, not chained sleeps. Toolchain is in /opt/noortools (JDK 17, Android SDK incl. build-tools 36.0.0
with aapt2/apkanalyzer-like tools, Blender). Python 3 is available. No phone or emulator in this session (no KVM);
GitHub workflows exist but don't trigger them yourself — tell the lead if one is needed (e.g. smooth.yml measures frame
times on an emulator).

**Every bug you fix**: add a test that fails without the fix where one can hold it. **Every optimisation**: show why
output is identical (a test comparing before/after output, pixels, bytes, or a measurement).

**Deliver:** a notes file `docs/<AREA>_033_NOTES.md` (your area name) listing: each bug found (symptom, cause, fix,
test), each optimisation (what, measured gain, why invisible), what you looked at and found fine, what you could not
test (be honest: unit tests and software renders are not device tests), and anything left for the owner. Commit on your
branch with named files / `git add -u` (never `git add -A`), message ending with
`Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` and
`Claude-Session: https://claude.ai/code/session_013HPdtgteqdPAJD1cFxW8W7`, commit and push (`git push -u origin <branch>`)
often. Final report to the lead: bugs fixed, optimisations with numbers, tests run with pass counts, anything left.
