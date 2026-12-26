# Users' feedback (0.35): how it reaches you, and how to sort it

## What users see

Settings → **Send feedback** (in the "Minhad" section), and the Language page's **Suggest a better wording**, open one page:
what the message is about (An idea, A problem, Prayer times, Translation, Something I like, Other), a box to write in,
a switch "Include app details" (on by default; the page lists every detail that goes with the message), and
**Continue in e-mail**. The phone's own e-mail app then opens with everything written, addressed to
**minhad.app@gmail.com**; the user taps Send there. Minhad itself sends nothing and has no server (docs/PRIVACY.md, item 8).

## What arrives

The subject always starts with tags in the same order, in English whatever the user's language:

```
[Minhad] [Problem] [ar] 0.35.0 · الأذان لم يعمل اليوم
 app      topic     language  version  the message's first words
```

The topic tag is one of `[Idea]`, `[Problem]`, `[Prayer times]`, `[Translation]`, `[Praise]`, `[Other]`. The language
tag is the app's language (`en`, `ar`, `in`, `ms`, `tr`, `fr`, `de`, `es`, `ru`, `ur`, `bn`, or the phone's own tag).

The body is the user's words, then, if they left the details on:

```
— — —
App: Minhad 0.35.0 (59)
Language: ar · western digits · h12
Phone: samsung SM-S928B · Android 16 (API 36)
Times for: Dubai, AE
Method: DUBAI_IACAD (automatic)
```

Never a position: only the name of the place whose times they see.

## Sorting it in Gmail (once, about five minutes, on a computer)

1. Open Gmail (signed in as minhad.app@gmail.com). In the search box type `subject:"[Minhad] [Problem]"` and press
   Enter.
2. Click the small "Show search options" button at the right end of the search box, then **Create filter**.
3. Tick **Apply the label**, choose **New label…**, name it `Minhad/Problems`, tick **Also apply filter to matching
   conversations**, then **Create filter**.
4. Do the same for the other topics: `[Idea]` → `Minhad/Ideas`, `[Prayer times]` → `Minhad/Prayer times`,
   `[Translation]` → `Minhad/Translations`, `[Praise]` → `Minhad/Praise`, `[Other]` → `Minhad/Other`.
5. Optional, by language: `subject:"[ar]"` → `Minhad/Arabic`, and so on.

Every new message then lands in its label on its own, on the phone's Gmail app too (the labels are in its menu).
Within a label, search narrows further: `label:minhad-problems 0.35.0` shows the problems reported on 0.35.0;
`label:minhad-problems samsung` those from Samsung phones.

## Why e-mail, and not a form inside the app

A form that sends from inside the app would need a server (or a Google Form that the app posts to) and would change
the privacy policy and Google Play's data-safety form: Minhad would then collect data. With e-mail the user sees
exactly what is sent and sends it themselves, and the policy stays as it is. If the number of messages grows past what
labels can handle, a Google Form whose answers go to a Google Sheet is the next step; it needs a form made with your
account and a new line in the privacy policy.
