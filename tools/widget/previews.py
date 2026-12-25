#!/usr/bin/env python3
"""
The widget picker's pictures: copies the drawings WidgetPickerPicturesTest writes to app/build/widgets/picker into
app/src/main/res (the same folder names). Run from the repository root after the test, then look at them:

    python3 tools/widget/previews.py [name ...]

With names ("widget_preview_sky"), only those. (25 December 2026: until then WidgetGalleryTest's own drawings, which named
an area finer than a city, were converted here with PIL.)
"""
import os
import shutil
import sys

SRC = os.path.join("app", "build", "widgets", "picker")
DST = os.path.join("app", "src", "main", "res")
only = set(sys.argv[1:])
for folder in sorted(d for d in os.listdir(SRC) if d.startswith("drawable-")):
    os.makedirs(os.path.join(DST, folder), exist_ok=True)
    for f in sorted(os.listdir(os.path.join(SRC, folder))):
        if not f.endswith(".webp") or (only and f[:-5] not in only):
            continue
        shutil.copyfile(os.path.join(SRC, folder, f), os.path.join(DST, folder, f))
        print(folder, f, os.path.getsize(os.path.join(DST, folder, f)))
