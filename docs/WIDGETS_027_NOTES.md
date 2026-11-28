# Widgets in 0.27: the preview fixed, the widgets shown as themselves, the same at every size

The owner, 28 November 2026, on his Samsung phone (One UI): the widget editor "is good, but I can't even see the widget
itself ... It doesn't show the widget as I edit it"; "unnecessary text like 'New widgets of each kind start with these
settings. Each can still be changed on its own.'"; in Settings → Widgets "the preview should be their icon. It seems
that you just have 4 squares ... It should be the actual widget"; and "when I resize the widget on my home screen a lot
... it starts changing. I don't like it. I want consistency. No matter how I resize it ... it should remain the same."

## 1. Why the preview was blank and the list showed four squares (one cause)

Both pictures are the home screen's own views (`RemoteViews`) applied inside the app. The page
(`WidgetConfigActivity`) and the app (`MainActivity`) are AppCompatActivities, and both applied the views with their
own context. An AppCompatActivity's inflater makes `AppCompatImageView` in place of `ImageView`, and RemoteViews only
calls methods annotated as remotable on the view's actual class: `AppCompatImageView.setImageBitmap` is an override
without that annotation, so applying failed with "view: androidx.appcompat.widget.AppCompatImageView can't use method
with RemoteViews: setImageBitmap". The page caught the error and showed nothing; Settings → Widgets showed its fallback,
the Material "Widgets" sign (the four squares). The 0.24 design tests drew the page in a plain `ComponentActivity`, where
it worked, so they never saw it.

Fix: the views are applied with the application's context (`plain()` in `WidgetConfigActivity.kt`), whose inflater
makes the platform's own views, as a launcher's does. `WidgetPreviewDrawTest` opens the real `WidgetConfigActivity` in
Robolectric and draws every kind with its context: it failed with exactly the error above before the fix and passes now.

The page's preview is now live: the home screen's views applied in an `AndroidView` at the widget's own size and
scaled to the page, so the seconds wheel turns as on the home screen; rebuilt a moment after each change and at each
new minute. The four-squares fallback is gone from the list (an empty space until the picture is ready).

## 2. Text removed

- Settings → Widgets: the note under the defaults ("New widgets of each kind start with these settings..."), the "No
  Minhad widgets on your home screen yet" line (the section is simply not shown when there are none), the "Adding a
  widget" heading and its paragraph (now shown only as the footer of "Add a widget" on a home screen that cannot be asked
  to place a widget).
- The editor: "The widget as it is now. Your changes reach the home screen as soon as you tap Done." (it was also
  untrue: changes reach the home screen at once), and the size chips "This widget / Small / Wide / Large".
- Strings removed from both languages: `w_widgets_defaults`, `w_widgets_defaults_note`, `w_widgets_none`,
  `w_widgets_how_title`, `widget_preview_note`, `w_size_yours`, `w_size_small`, `w_size_wide`, `w_size_large`. New (at
  the end of both `strings.xml`, `<!-- 0.27 widgets -->`): `w027_add_title` and the layout names `w027_layout_*`.
- Kept: labels, the warnings beside a colour that would not read (they say why the chosen colour is not shown).

## 3. Settings → Widgets: each widget as itself

"On your home screen" (only when there are some): each placed widget drawn as it is there, at its size and with its
options. "Add a widget": every kind drawn as a new one would be (its usual layout, the defaults for new widgets);
tapping one opens its editor, which has "Add to home screen" (asks the launcher to place one, `requestPinAppWidget`)
where the launcher supports it. The pictures are the real renderer's, not icons.

The widget picker's pictures (`previewImage`, `res/drawable-nodpi/widget_preview_*.webp`) were already renders of the
real widgets (0.24, `tools/widget/previews.py` from `WidgetGalleryTest`); they are regenerated from this version (the
Date's is now its usual 2×1, not the 2×2). They are English only: an Arabic set in `drawable-ar-nodpi` would follow the
phone's language, and the owner's phone is in Arabic with Minhad in English, so it would show him the wrong language.

## 4. The same at every size

0.24 chose one of several compositions by the widget's size class (2×1, 2×2, 4×1, 4×2, tall) and re-laid it out for the
exact size, so a widget resized past a class boundary turned into a different arrangement. Now:

- Each widget has a **layout** (`WidgetLayout`, a new option `ly` in `WidgetOptions`), composed once at the layout's
  base size (the 0.24 design's own: 176×84, 176×176, 360×84, 360×176, 360×372) and shown at the widget's size **scaled
  as a whole**: s = min(w / base w, h / base h), centred, the background filling the whole widget
  (`WidgetRender.design`, `Design.placed`). The pictures are drawn at the scale they are shown at (sharp at any size).
  The same texts in the same places at every size; only larger or smaller.
- Layouts per kind: Next prayer: Compact (2×1), Square, Banner, Wide (with "Later today"), Tall. Today's prayers:
  Columns, Compact, List, Row, Full. Minhad sky: Arc, Compact, Square, Banner. Countdown ring: Ring. Prayer strip:
  Row, List. Hijri date: Compact, Square, Banner. These are 0.24's compositions, unchanged except the Date's Compact
  (its day's number 34 dp instead of 40, so the words beside it keep 13 dp).
- **Which layout**: chosen in the editor (chips under the preview). A widget with none chosen (every widget placed
  before 0.27, and new ones) takes, at its first update, the one 0.24 drew at the size the home screen reports for it
  (`WidgetRender.autoLayout`; if that one would not read at that size, the one that reads largest) and **keeps it**,
  saved with its options (`Widgets.withLayout`). So the owner's widgets look as they did at their current size, and
  stay so when resized. The defaults page offers "Automatic" (as the size it is placed at) or a fixed layout.
- **Extra space**: a widget made wider or taller than its layout's shape shows the layout as large as fits, centred,
  over its background. It never adds or drops elements.
- **The seconds**: the wheel's drawables are made for 40 dp text (larger would be a picture thousands of pixels across).
  Where a widget is scaled so much that its seconds would pass 40 dp, they stay at 40 dp (the only proportion that can
  change, and only on very large widgets), the countdown held at its alignment edge.
- **Legibility**: each kind's smallest size (`minResizeWidth/Height`, and `minWidth/Height`, in `res/xml/widget_*_info.xml`)
  is now the smallest at which its layout for that size keeps every text at 11 dp or more (the countdown and the marked
  time 12): Next and Today 116×56 (were 110×40), Ring 140×140 (110×110), Strip 312×74 (250×40), Date 150×72 (110×40),
  Sky unchanged 180×90. A text size under 100 % never takes text under 11 dp: near a widget's smallest size the 80 %
  option gives way as far as it must (`WidgetDesigns.minK`).
- Removed: 0.24's rule that dropped the seconds on the smallest widgets (the smallest are no longer allowed).
- "Apply to all my widgets" keeps each widget's own layout (an arrangement is not a look).

**Trade-offs, honestly**: a layout in a widget of a very different shape is small, with sky around it (a Columns
Today's prayers made 2×2 shows the row of six small, centred). That is what "the same at every size" means; the editor's
layout chips change it. A widget placed before 0.27 at a size below the new minimums keeps its size until resized (a
launcher does not re-apply minimums to placed widgets): its text may be under 11 dp there.

## Tests (software renders and Robolectric, not a phone)

- `WidgetScaleTest` (new): every layout of every kind, English and Arabic, over the sky and light, at every size from
  1×1 to 5×5 cells (a cell 90×110 dp, 8 dp apart) and 7 others: the same texts as at its base size, each in its scaled
  place (0.75 dp), nothing outside; each kind at its smallest sizes reads (11/12 dp); a widget with no layout takes the
  one for its size and keeps it when resized. Renders in `app/build/widgets027`.
- `WidgetPreviewDrawTest` (new): the preview drawn inside the real AppCompat page (the cause above).
- `WidgetGalleryTest`: the sizes below the new minimums replaced by the new minimums (the launcher no longer gives the
  old ones); the Date's picker picture at 2×1. Every other check unchanged (floors, overlaps, contrast, digits, the same
  content in both languages and on every background, Samsung's shorter sizes).
- `WidgetsTest`: lays the widgets out at the kinds' usual sizes (`previewDp`, now the usual layout's base size), as
  they are built for.
- `WidgetOptionsTest`: the layout kept and read back; 0.24's saved options read with no layout.
- `WidgetSettingsDesignTest`: the page with its live preview and layout chips; Settings → Widgets.

## On a phone (not done here)

Run `.github/workflows/widgets.yml` on the branch (Actions → "Widgets on real Android (emulator)", defaults) and look
in `widgets-<branch>-api<N>.zip` (the repository is private: fetch it through the API, see HANDOVER section 39): every
widget bound and drawn, no error views; the same widget at its target cells, smallest resize, the whole width and one
row more should show the same arrangement scaled. Then on the owner's Galaxy: open a widget's settings (long press →
Settings) and Settings → Widgets: the widget itself must show, its seconds turning in the editor.
