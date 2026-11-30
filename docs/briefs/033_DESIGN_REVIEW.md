# 0.33: the independent "would Apple ship this?" review of the redesigned screens (30 November 2026)

Renders reviewed: the helpers' build outputs (welcome, ring, studio, wedit, notify worktrees). The lead's decisions on it follow at the end.

I'd ship two of the five screens after small fixes: the welcome and the ringing screen. The widget editor and the notification need a little more work. The watch-face editor is not ready.

## 1. Welcome: ship after fixes
**Excellent:** one real sky carries the story through four short steps. It is far better than the old stack of icon pages, and the wording is clear and honest.

**MUST**
- **`1_place_found_phone_en/ar`, sky:** the chip says "Asr · 3:09 PM", but the Sun sits low on the morning side of the arc. On `2_adhan_*` it sits near sunset instead. In a prayer app, a sky that contradicts the time it shows costs trust. **Fix:** place the Sun on the arc at the time the chip shows.
- **`1_place_found_*`, bottom third:** both buttons disappear and nothing replaces them, so the user sees an empty panel. **Fix:** show "Continue", or a short "Found Dubai ✓" while the screen moves on.

**SHOULD**
- **`0_cover_*`, the "Shuruq" chip:** it floats in the middle of the sky, far from the Sun at the left end of the arc (worst in `0_cover_landscape_en`). **Fix:** anchor it next to the Sun.
- **`2_adhan_volume_off_phone_en`:** the "Alarm volume is off" warning is a small chip sitting on the horizon, easy to miss. **Fix:** put it in the body text, with a "Turn up" action.
- **Arabic cover vs place screens:** the cover says "أوقات الصلاة" and the place screen says "مواقيت الصلاة". **Fix:** use one term.

**NIT**
- **`1_place_phone_ar` and the other Arabic place/Adhan screens, time line:** "م3:09" has no space before the م. **Fix:** a thin space.
- **`2_adhan_tablet_en`:** the content column is small on a large canvas. **Fix:** scale the type up on tablets.

## 2. Ringing screen: ship after fixes
**Excellent:** it is calm and legible, the sky follows the prayer, the slide control mirrors correctly in Arabic, and it holds up at 200% text.

**MUST**
- **`ended_fajr_en/ar`, centre:** nothing says the Adhan has finished, and "Makkah" floats alone above "Done". **Fix:** write "Adhan finished · Makkah".
- **`snoozed_en/ar`:** there is no control at all, so the user cannot cancel the snooze. The large time still reads 4:47 while the snooze runs until 4:57. **Fix:** add "Stop alarm", and make 4:57 the large time.

**SHOULD**
- **`adhan_*`, the "Makkah · −2:52" line:** "Makkah" reads as a place, right under "Dubai". **Fix:** write "Makkah Adhan · 2:52 left".
- **`shuruq_en`:** the title says "Sunrise", while the welcome screen says "Shuruq". **Fix:** use one name across the app.
- **`small_alarm_text_200_en`:** the title touches the status bar. **Fix:** a minimum top inset.
- **`alarm_no_snooze_en`:** the title block sits lower than in the other alarm screens. **Fix:** keep the same top anchor.

**NIT**
- **`alarm_fajr_ar`:** "غفوة 10 د" is clipped. **Fix:** "غفوة ١٠ دقائق".

## 3. Watch-face editor (Minhad Studio): not yet
**Excellent:** the live watch at the centre, "tap anything to change it", and the picker sheet with real previews are good ideas.

**MUST**
- **`fit_small_200_en/ar` (choose and mine):** the description overlaps "Galaxy Watch5 Pro is connected" and the "Customise" button, and "Rename" collides with the connection line. **Fix:** make the middle scroll and the buttons a fixed footer.
- **`fit_small_200_*`:** sentences are cut short with an ellipsis ("Drag to move it. Dr…", "while your watch slee…", "Always-…"), and the title reads "Minhad S…". **Fix:** let hint lines wrap, and use icon-only tabs when they don't fit.
- **`94_studio_dial_en`, watch:** with Classic hands on the digital Horizon face, the hands cover "3:03" and cut off "Fajr", and the numerals 10, 11, 1, 2 collide with the dates. **Fix:** disable hands and numbers on digital layouts, or move the content aside automatically.

**SHOULD**
- **`91_studio_customise_en`, watch:** the outlines of the date, Hijri date and time slots overlap each other, and the Hijri text touches its outline. **Fix:** pad the outlines and stop them overlapping.
- **`91` list:** rows titled "Add / Left" read as an action, not a slot. **Fix:** "Left · Empty" with a + sign, and give each slot its own icon instead of one generic glyph.
- **Undo/Redo/Asleep/Reset (`91`):** four small labelled circles flank the watch, and the disabled ones are barely visible. Undo and redo sit in a different place from the widget editor's. **Fix:** see "both editors" below.
- **`light_*`:** the selected Medium segment uses dark gold with white text, while dark mode uses gold with dark text. **Fix:** one selected style.
- **`92_studio_place_en`:** the "Today's times" and "Next prayer" thumbnails are too small to read. **Fix:** draw simplified glyphs instead.

## 4. Widget editor: ship after fixes
**Excellent:** the live preview, the four tabs, "Make all my widgets like this", and correct right-to-left mirroring.

**MUST**
- **`today_colours_warning_en`, Hue and Saturation sliders:** the tracks are plain gold, so the user cannot see the colour they are choosing. **Fix:** a rainbow track for Hue and a grey-to-colour track for Saturation.

**SHOULD**
- **`next_wide_show_en`:** each row has a chevron right after its label and a switch at the end: two tap targets that look alike. **Fix:** tapping the row opens the detail, and the chevron moves to the end, or into the switch's row action.
- **Text size slider (`next_wide_style_en`):** 100% sits about a quarter along, and the stop dot at the end looks like a second handle. **Fix:** mark 100%, or centre it, and drop the dot.
- **Clipped chips:** "Nigh…" in the colours tab and "Custom" at the edge (`next_wide_colours_en`). **Fix:** fade the edge, or wrap the chips.
- **Countdown "−1:04:09":** a leading minus reads as time already past. **Fix:** "in 1:04" or a timer glyph. The same applies on the ringing screen and in the notification.

**Both editors:** the tabs, undo/redo and the confirm button differ. The selected tab is a gold pill here and a grey segment in Studio. Undo/redo are top-left icons here and labelled circles beside the watch in Studio. The confirm button says "Done" here and "Save" in Studio. **Fix:** pick one system for all three.

## 5. Notification: ship after fixes
**Excellent:** the owner's layout reads in one glance, and Arabic-Indic digits and the Arabic comma are right.

**MUST**
- **`owner_layout_live_update_cards.jpg`, every English card:** all lines are right-aligned, which is wrong for English. **Fix:** align to the start; confirm on a device that this isn't just the mock-up.
- **`owner_layout_custom_views.jpg`, collapsed rows:** they show date before place, the opposite of the owner's order. Some sizes drop the place entirely (English Fajr at 411 dp, English Asr at 360 dp). **Fix:** place, then date, on every size.

**SHOULD**
- **Both images:** the place and date lines are almost as big as the first line, so there is little hierarchy. **Fix:** make them about 85% size in a secondary colour.
- **360 dp English:** "1448 AH" wraps onto a fourth line. **Fix:** drop "AH" when space is short.
- **Arabic Fajr at 360 dp, narrow version:** the AM/PM marker (ص) is dropped. **Fix:** keep it.

**NIT**
- The narrow English Fajr card prints "5:25AM" with no space (Asr shows "3:09PM" the same way).
- "Zaa'beel" uses a straight apostrophe; use the curly one, as "Jumu’ah" does.
- The minus sign is a short hyphen in the cards and a longer minus in the custom views; use one.

Everything above comes from software renders; nothing was checked on a phone. My contact sheets are in `/tmp/claude-0/review/`.

## The lead's decisions

- Kept as they are (not changed): the countdown's leading minus (−1:04:09: the app's established form, the owner's
  notification layout uses it); the watch face's own drawing (hands over a digital layout are what the user chose;
  the editor may warn or steer, the renderer is not changed).
- Everything else above is to be acted on in a fix round: `fix/033-review-welcome`, `fix/033-review-ring`,
  `fix/033-review-editors` (Studio and the widget editor together, for one system), `fix/033-review-notify`.
