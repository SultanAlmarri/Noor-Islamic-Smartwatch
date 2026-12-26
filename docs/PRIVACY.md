# Minhad privacy policy (draft)

> **Notes for the owner. Delete this box before publishing.**
>
> - This is a draft written on 22 November 2026 from a reading of the code at version 0.24.1
>   (`docs/RELEASE_AUDIT.md` gives the place of every fact). It describes what the app does **today**. If the code
>   changes before release (for example: background location removed, another map provider, backup rules, a link
>   changed), the matching paragraph here must change with it. Paragraphs that depend on such a decision are marked
>   **[CHECK]**.
> - The contact address is minhad.app@gmail.com and the publisher is منهاد (Minhad in the English half) (the owner, 28 November 2026). One thing is still to fill in, marked like `[THIS]`:
>   the date. No address has been invented.
> - Google Play needs this text at a public web address (a page anyone can open without signing in), entered in
>   the Play Console, and reachable from inside the app.
> - It is not legal advice. If you publish in countries with their own privacy laws and want certainty, have a
>   lawyer read it.
> - English first, then the same in Arabic.

---

## English

**Minhad (منهاد) — Privacy policy**

Effective: `[DATE]` · Publisher: Minhad · Contact: minhad.app@gmail.com

Minhad is a prayer-time app for Android phones and Wear OS watches. This policy says what the app does with
information about you. It covers the phone app and the watch app.

### The short version

- Minhad has **no accounts, no advertising, no analytics and no tracking**. It contains no advertising or
  analytics software.
- **We, the publisher, receive nothing.** We run no server. Nothing you do in Minhad is sent to us.
- Prayer times, the Qibla, the calendar and the alerts are **calculated on your device** and work without the
  internet.
- Your location is used to calculate prayer times and the Qibla for where you are. It is kept on your device. In a
  few cases, listed below, it or something close to it is sent to a service that is not ours (your phone's own
  place-name service, a map service, your own watch, your own device backup). We list every one.

### Information Minhad uses

**Your location.** If you allow it, Minhad asks your phone for one position when it needs one (when you open the
app, when you ask, when your time zone changes). It does not follow you continuously. You choose precise or
approximate location in Android's own prompt; Minhad works with either. You can refuse and choose a city, a point
on the map or coordinates instead.

**[CHECK] Location in the background.** Only if you turn on "Update in the background" and choose "Allow all the
time", Minhad takes one low-power position about every six hours while the app is closed, so that prayer times
stay right when you travel. This is off unless you turn it on, and you can turn it off at any time.

**Your settings.** The place you chose, your calculation method and adjustments, language, alert choices, widget
choices, watch-face designs and similar preferences.

**Sounds you add.** If you import an audio file to use as an alert, Minhad keeps a copy inside the app.

**Alert history.** A list of the last 40 alerts on the device and what happened to each (played, stopped, late), so
that you can see whether the Adhan sounded.

**Tasbih counts** (watch). Kept on the watch.

Minhad does not ask for your name, e-mail address, phone number, contacts, photos, microphone or camera, and does
not read any device or advertising identifier.

### Where it is kept

All of the above is stored **on your device**, in the app's private storage. Map pictures you have viewed are kept
in the app's temporary storage for up to 30 days (about 150 MB at most) so the map opens faster.

**[CHECK] Device backup.** If Android's backup is turned on for your device, Android may include Minhad's settings
and files, among them your saved place and last position and any sounds you imported, in the backup it keeps in
your own Google account, and may restore them on a new device. That backup is run by Android and Google under
your Google account's settings, not by us. The alert history and the map pictures are not included.

### When information leaves your device

Minhad itself connects to the internet in four situations only. Every connection is encrypted (HTTPS). As with any
internet connection, the service you connect to sees your device's IP address.

1. **[CHECK] The map.** When you open "Choose on the map" or the page that confirms a place, the map pictures for
   the area on screen are fetched from Esri (ArcGIS Online, `server.arcgisonline.com`). The request says which map
   squares are needed, which shows Esri the area you are looking at (usually where you are, or the place you are
   choosing), together with the app's name and version. Nothing is fetched when the map is not on screen.
2. **Searching for a place on a phone that has no built-in place-name service.** The words you type are sent to
   Photon, a public search service run by komoot that uses OpenStreetMap data (`photon.komoot.io`), together with
   the app's name and version. Your position is not sent. On most phones this is never used, because the phone's
   own service (below) is used instead.
3. **The Singapore timetable.** If your prayer times follow MUIS (Singapore), Minhad downloads the public MUIS
   timetable from Singapore's open-data site (`data.gov.sg`) at most once a week. The request contains nothing
   about you beyond what such a request always carries: your IP address and Android's standard description of the
   device (its Android version and model).

4. **Real weather, only if you turn it on** (off until you open the Weather tab, which turns it on, or turn it on in
   Settings, Home screen, "Real weather", where you can also turn it off at any time). The
   position your prayer times are for, rounded to about 5 km (0.05 degrees), and its time zone are sent to
   Open-Meteo (`api.open-meteo.com` for the forecast, `air-quality-api.open-meteo.com` for the air and dust from
   Copernicus CAMS, `marine-api.open-meteo.com` for the sea), together with the app's name and version, about every
   30 minutes while the home screen is open, and about once an hour in the background while the switch is on (with a
   network and not on a low battery). The answer is kept on your device only. **Weather alerts** (off unless you turn
   them on, under the same switch) are worked out on your device from that same forecast: nothing more is sent for
   them. Turning the switch off stops it, deletes the kept forecast and takes down any weather alert.
   **Other places on the weather page** (only those you add yourself, up to nine): the list is kept on your device
   only. When you look at one of these places' weather, its position, rounded to about 5 km (0.05 degrees), and its
   time zone are sent to the same Open-Meteo services, with the app's name and version, at most about every 30 minutes
   while you look at it. Nothing is sent for a place you do not look at, and these places never change your prayer
   times, your alerts or what the home screen shows.
   **How sure the forecast is** (the faint band and the "Forecasts agree" lines on the weather page): the same rounded
   position and time zone, of the place of your prayer times and of each added place you look at, are sent to
   Open-Meteo's Ensemble service (`ensemble-api.open-meteo.com`, ECMWF's 51-run ensemble), at most once every 6 hours
   for each place, while the weather page is open. Turning the switch off deletes what was kept of the added places'
   weather and of the ensembles (the list of places stays until you remove the places).
   **The weather map** (on the weather page, with the switch on): to draw the weather over the area on screen, the
   corners of that area and a grid of points across it (at least about 10 km apart, farther apart the farther out you
   look, up to the whole world) are sent to the same Open-Meteo services, when the map card is shown and when the map
   comes to rest after you move it, at most once an hour for the same area. The map
   itself (coastlines, borders, roads and place names) is loaded from OpenFreeMap (`tiles.openfreemap.org`), which,
   like any map service, learns which pieces of the map your device asks for (and so the area you look at) and your
   IP address. OpenFreeMap needs no account and sets no identifier. Its own privacy policy says that requests reach it
   through Cloudflare, which delivers its maps; that its access logs hold no IP addresses, though the log of a request
   that failed may; and that these logs are deleted after 7 days (after an attack or abuse, 30 days at most). The map's
   pieces are kept on your device, up to 50 MB, so that they need not be fetched again; turning Real weather off deletes
   them, and the map's weather pictures with them.
   **The rain seen on the map** (its rain layer): the list of the latest pictures, and then the pictures of the area on
   screen, are asked of one service, chosen by where the place of your prayer times lies: in the United States, the
   radar of NOAA's National Weather Service (`opengeo.ncep.noaa.gov`); in Canada, Environment and Climate Change
   Canada's radar (`geo.weather.gc.ca`); in the Gulf, the Middle East, Africa, Europe and South Asia, EUMETSAT's
   satellite estimate of the rain (`view.eumetsat.int`). Each learns, as any map service does, the area you look at and
   your IP address; none needs an account or sets an identifier. Nothing is kept beyond the map's own short cache.
   **The clouds seen on the map** (its clouds layer): the list of the latest pictures, and then the pictures of the area
   on screen, are asked of EUMETSAT (`view.eumetsat.int`): its picture of the whole world from the ring of weather
   satellites, and, where the place of your prayer times lies under Meteosat over the Indian Ocean (the Gulf, the Middle
   East, Africa, Europe and South and Central Asia), that satellite's own pictures. EUMETSAT learns, as any map service
   does, the area you look at and your IP address; it needs no account and sets no identifier. Nothing is kept beyond the
   map's own short cache.
   **The world forecast on the map** (its temperature, wind and rain layers): the list of the latest forecast, and then
   the pictures of the forecast for the area on screen, hour by hour, are asked of the Norwegian Meteorological
   Institute's map service, MET Norway (`tiles.yr.no`, the maps behind Yr). Like any map service, it learns which pieces
   of the map your device asks for (and so the area you look at) and your IP address; each request carries the app's
   name and version and the app's own contact address (minhad.app@gmail.com), as its terms ask, and nothing about you. It needs no account and sets no identifier. Nothing
   is kept beyond the map's own short cache.
   **Fog and visibility** (the weather page's fog line and its Visibility page, with the switch on): Minhad picks, on
   your device, the nearest weather station of the German weather service's MOSMIX forecast (within about 50 km of the
   place your prayer times are for) and the nearest airports (up to three, within about 50 km). It then asks the German
   weather service, Deutscher Wetterdienst (`opendata.dwd.de`), for that station's forecast file, at most about every
   three hours, and NOAA's Aviation Weather Center (`aviationweather.gov`) for those airports' latest reports, at most
   about every 20 minutes, while the weather page is open, together with the app's name and version. No position is
   sent to either, but the station's number and the airport codes show roughly where the place is (within some tens
   of kilometres). Deutscher Wetterdienst says it keeps the IP address of each request for at most 7 days, to run and
   protect its server. The answers are kept on your device only; turning Real weather off deletes them.

   **Official weather warnings** (with the switch on: when the weather page is open, at most every 15 minutes, and in
   the background where Minhad checks for new warnings): Minhad asks the national weather service of the country your
   prayer place is in for its warnings. For Saudi Arabia (the National Center for Meteorology, `ncm.gov.sa`), Kuwait
   (`met.gov.kw`), and Qatar, Bahrain, Oman and Jordan (their feeds as published for the World Meteorological Organization's
   alert hub, `cap-sources.s3.amazonaws.com`), the whole country's list of warnings is downloaded and Minhad works out
   on your device which ones cover your place: **no position is sent**, only the request itself (with the app's name
   and version) and, as always, your IP address. In the United States, the National Weather Service
   (`api.weather.gov`) is asked for the warnings at your place's position rounded to about 1 km (0.01 degrees), because
   it is the service that works out which of its warning zones the place is in. In Canada, Environment and Climate
   Change Canada (`api.weather.gc.ca`) is asked for the warnings in a box about 20 km across around your place's
   position rounded to about 5 km; Minhad then checks your exact place on your device. In the United Arab Emirates no
   warning feed is available: the page only names the National Center of Meteorology's own site, and a tap copies its
   web address for you to open yourself (Minhad opens nothing outside the app). Nothing is sent to any service for other countries. What comes back is kept on
   your device only, and deleted when you turn the switch off.
   **The official forecast**: where your prayer place is within 50 km of a Gulf city of the WMO World Weather
   Information Service (`worldweather.wmo.int`, run for the World Meteorological Organization by the Hong Kong
   Observatory), that city's forecast from its national weather service is downloaded, at most every 3 hours. The
   request names the city, not your position. It is kept on your device only, and deleted when you turn the switch off.

Minhad also uses services that are part of your phone, which may send information to their own provider:

5. **Your phone's place-name service (Android's "Geocoder"; on most phones it is provided by Google).** To show the
   name of where you are ("Al Karama, Dubai"), Minhad gives your position to this service when your position has
   changed by more than about 300 metres (precise location) or 3 kilometres (approximate), and when you place a pin
   on the map or enter coordinates. While you choose a place on the map, it also gives this service the point under the
   pin each time the map comes to rest, but only where Minhad's own list has no name for that place in the letters of
   your language. When you search for a place by name, the words you type are given to it. How
   that service handles the request is governed by its provider's privacy policy (for Google, Google's).
6. **Your phone's location service** (Google Play services on most phones) provides the position. Whether it sends
   anything to its provider depends on your phone's own location settings, not on Minhad.

Between your own devices:

7. **Your watch.** If you use Minhad on a Wear OS watch paired with your phone, the phone sends the watch what it
   needs to show the same times: your position and place name, time zone, calculation settings, alert choices, the
   coming weeks' prayer times, your chosen watch face or design, and, if you chose them for alerts on the watch,
   Adhan recordings or sounds you imported. With Real weather on, it also sends the weather the phone holds for the
   place of your prayer times (the place's name, its position to a tenth of a degree, and the coming hours' forecast);
   with it off, only that it is off. The watch tells the phone its app version, its Wear OS version, the
   state of the watch face, whether notifications and exact alarms are allowed, and which sounds it holds. This
   travels over Wear OS's own connection between your paired devices (provided by Google Play services). If you set
   the watch up on the watch itself with "Use my location", that position stays on the watch. If you install the
   watch app from the phone over Wi-Fi (Watch screen, when the watch has no Play Store copy), the phone looks for the
   watch's Wireless debugging service on your local network and sends the app to it directly over that network,
   never through the internet; the phone remembers the watch's network address and pairing so the next install
   needs no new code. That pairing is not included in your Android backup.

Only when you choose to:

8. **"Share report"** (Adhan → Alert history) prepares a plain text containing Minhad's version, your phone's
   maker, model and Android version, your alert settings and the alert history, and hands it to the app you pick
   (for example e-mail or a messaging app). It contains no position and no place name. Nothing is sent unless you
   send it.
9. **"Send feedback"** (Settings) writes an e-mail to minhad.app@gmail.com in your own e-mail app, for you to send
   or not: your words, what they are about, and, if you leave "Include app details" on, Minhad's version and
   language, your phone's maker, model and Android version, and the calculation method and the name of the place
   whose times you see (never your position). The page shows exactly what is included. Your e-mail reaches us as any
   e-mail does, with your address; we use it only to read your message and answer it.
10. **Links.** No button in Minhad opens a web page or another app (since 29 November 2026). Where a source has a web
   address (for example the source and licence of a recording, or a weather service), a tap copies the address, and
   what happens on a site you then open yourself is covered by that site's own policy.

We do not sell information, and we do not share it with anyone for advertising, because we never hold it.

### Supporting Minhad

**[CHECK] Payments.** Minhad is free, and nothing in it has to be paid for. If you choose to support its development
(Settings → Support Minhad), the payment is made through Google Play, in Google Play's own window, and handled by
Google under Google's privacy policy. Minhad never sees your card, your account or how you paid, and it asks you for
nothing. Google gives us, as it gives the publisher of every app, a record of each order: its number, date, amount
and product, and the buyer's country (Google's reports may also show the city and postal code of the payment). It
does not give us your name or e-mail address. We use that record only for our accounts and for refunds.

On your device Minhad keeps only the fact that support was given and how many times, so that it can thank you and
never mention support again, and a count of the days on which the app was opened, which decides whether support is
mentioned at all. This never leaves your device.

Google's billing software is part of the app for this purpose only. It starts when you open the Support page, or
to complete a payment you began, and may then send Google technical information about how it worked.

### Permissions, and how to take them back

| Permission | Why Minhad asks | Without it |
|---|---|---|
| Location (precise or approximate) | Prayer times and the Qibla for where you are | Choose your place by hand |
| **[CHECK]** Location "all the time" | The optional refresh while the app is closed | Times update when you open the app |
| Notifications | Prayer alerts with a Stop button, reminders, the countdown notification | No alerts can be shown or heard |
| Alarms & reminders (exact alarms) | The Adhan at the exact minute | Alerts may be late |
| Full-screen notifications | The Adhan screen over the lock screen | A normal notification with Stop |
| Run a foreground service | Playing the Adhan; keeping the countdown notification ticking | Granted with installation |
| Run at start-up, vibrate, keep the device awake while playing | Re-arming alerts after a restart; the alert itself | Granted with installation |
| Internet | The four connections listed above | Granted with installation; everything else works offline |
| On the watch: add and show Minhad's watch face | The watch faces Minhad offers | You are asked on the watch before the face is shown |

You can change any permission at any time: Android **Settings → Apps → Minhad → Permissions** (on the watch:
**Settings → Apps → Minhad → Permissions**). In Minhad, Settings → Location lets you switch to a place chosen by
hand, and "Update in the background" can be switched off there.

### Keeping and deleting

Everything is on your device, so you are in control of it:

- Sounds you imported can be deleted in Adhan → My sounds.
- **Settings → Apps → Minhad → Storage → Clear storage** erases everything Minhad has stored on that device;
  uninstalling the app does the same.
- A backup in your Google account, if you have one, is managed in your Google account's backup settings.

Because we hold nothing about you, there is nothing for us to delete, correct or hand over. If you have a question
all the same, write to us.

### Children

Minhad is a general-audience app and is not directed at children under 13. We do not knowingly collect personal
information from anyone, children included, since the app sends nothing to us.

### Changes

If the app changes in a way that affects this policy, we will update this page and its date before the change is
released.

### Contact

Minhad · minhad.app@gmail.com

---

## العربية

**منهاد (Minhad) — سياسة الخصوصية**

تاريخ السريان: `[التاريخ]` · الناشر: منهاد · للتواصل: minhad.app@gmail.com

منهاد تطبيق لمواقيت الصلاة لهواتف أندرويد وساعات Wear OS. تبيّن هذه السياسة ما يفعله التطبيق بالمعلومات المتعلقة
بك، وهي تشمل تطبيق الهاتف وتطبيق الساعة.

### الخلاصة

- ليس في منهاد **حسابات ولا إعلانات ولا تحليلات ولا تتبّع**، ولا يحتوي على أي برمجيات إعلانية أو تحليلية.
- **نحن، الناشر، لا يصلنا شيء.** لا نشغّل أي خادم، ولا يُرسَل إلينا شيء مما تفعله في منهاد.
- مواقيت الصلاة والقبلة والتقويم والتنبيهات **تُحسب على جهازك** وتعمل من دون إنترنت.
- يُستخدم موقعك لحساب مواقيت الصلاة واتجاه القبلة للمكان الذي أنت فيه، ويُحفظ على جهازك. وفي حالات قليلة مذكورة
  أدناه يُرسَل الموقع، أو ما يدلّ عليه، إلى خدمة ليست لنا (خدمة أسماء الأماكن في هاتفك، خدمة الخرائط، ساعتك،
  النسخة الاحتياطية لجهازك). وقد ذكرناها كلها.

### المعلومات التي يستخدمها منهاد

**موقعك.** إذا سمحت بذلك، يطلب منهاد من هاتفك موقعًا واحدًا عند الحاجة (عند فتح التطبيق، أو عند طلبك، أو عند تغيّر
المنطقة الزمنية). لا يتتبّعك باستمرار. تختار أنت الموقع الدقيق أو التقريبي في نافذة أندرويد نفسها، ومنهاد يعمل
بأيٍّ منهما. ويمكنك أن ترفض وتختار مدينة أو نقطة على الخريطة أو إحداثيات بدلًا من ذلك.

**[للمراجعة] الموقع في الخلفية.** فقط إذا فعّلت «التحديث في الخلفية» واخترت «السماح طوال الوقت»، يأخذ منهاد موقعًا
واحدًا منخفض استهلاك الطاقة كل ست ساعات تقريبًا والتطبيق مغلق، لتبقى المواقيت صحيحة أثناء السفر. هذا الخيار
متوقف ما لم تفعّله، ويمكنك إيقافه في أي وقت.

**إعداداتك.** المكان الذي اخترته، وطريقة الحساب والتعديلات، واللغة، وخيارات التنبيهات والأدوات (الويدجت)
وتصاميم واجهة الساعة وما شابهها.

**الأصوات التي تضيفها.** إذا استوردت ملفًا صوتيًا لاستخدامه تنبيهًا، يحتفظ منهاد بنسخة منه داخل التطبيق.

**سجلّ التنبيهات.** قائمة بآخر 40 تنبيهًا على الجهاز وما جرى لكلٍّ منها (شُغّل، أُوقف، تأخّر)، لتعرف هل رُفع الأذان.

**عدّاد التسبيح** (الساعة). يبقى على الساعة.

لا يطلب منهاد اسمك ولا بريدك الإلكتروني ولا رقم هاتفك ولا جهات اتصالك ولا صورك ولا الميكروفون ولا الكاميرا، ولا
يقرأ أي معرّف للجهاز أو للإعلانات.

### أين تُحفظ

كل ما سبق محفوظ **على جهازك**، في مساحة التخزين الخاصة بالتطبيق. وتُحفظ صور الخرائط التي شاهدتها في التخزين المؤقت
للتطبيق مدة أقصاها 30 يومًا (نحو 150 ميغابايت على الأكثر) ليُفتح عرض الخريطة أسرع.

**[للمراجعة] النسخ الاحتياطي للجهاز.** إذا كان النسخ الاحتياطي في أندرويد مفعّلًا على جهازك، فقد يضمّ أندرويد إعدادات
منهاد وملفاته، ومنها المكان المحفوظ وآخر موقع وأي أصوات استوردتها، إلى النسخة الاحتياطية التي يحفظها في حسابك
أنت على Google، وقد يستعيدها على جهاز جديد. هذا النسخ يجريه أندرويد وGoogle بحسب إعدادات حسابك، لا نحن. ولا يشمل
سجلّ التنبيهات ولا صور الخرائط.

### متى تغادر المعلومات جهازك

يتصل منهاد نفسه بالإنترنت في أربع حالات فقط، وكل اتصال مشفَّر (HTTPS). وكما في أي اتصال بالإنترنت، ترى الخدمة التي
تتصل بها عنوان IP لجهازك.

1. **[للمراجعة] الخريطة.** عند فتح «الاختيار من الخريطة» أو صفحة تأكيد المكان، تُجلب صور الخريطة للمنطقة المعروضة من
   شركة Esri (خدمة ArcGIS Online، ‏`server.arcgisonline.com`). يذكر الطلب مربعات الخريطة المطلوبة، وهذا يُظهر لـ Esri
   المنطقة التي تنظر إليها (وهي غالبًا مكانك أو المكان الذي تختاره)، مع اسم التطبيق وإصداره. ولا يُجلب شيء ما دامت
   الخريطة غير معروضة.
2. **البحث عن مكان في هاتف ليست فيه خدمة لأسماء الأماكن.** تُرسَل الكلمات التي تكتبها إلى Photon، وهي خدمة بحث عامة
   تديرها komoot وتعتمد على بيانات OpenStreetMap ‏(`photon.komoot.io`)، مع اسم التطبيق وإصداره. لا يُرسَل موقعك. وفي
   معظم الهواتف لا تُستخدم هذه الخدمة أبدًا، لأن خدمة الهاتف نفسها (أدناه) تُستخدم بدلًا منها.
3. **جدول سنغافورة.** إذا كانت مواقيتك على جدول المجلس الإسلامي في سنغافورة (MUIS)، ينزّل منهاد الجدول العام من موقع
   البيانات المفتوحة في سنغافورة (`data.gov.sg`) مرة في الأسبوع على الأكثر. لا يتضمن الطلب شيئًا عنك سوى ما يحمله أي طلب من هذا النوع: عنوان IP، ووصف أندرويد
   المعتاد للجهاز (إصدار أندرويد وطراز الهاتف).

4. **الطقس الحقيقي، إن شغّلته فقط** (متوقف حتى تفتح تبويب «الطقس» فيشغّله، أو تشغّله من الإعدادات، الشاشة الرئيسية،
   «الطقس الحقيقي»، وهناك تستطيع إيقافه في أي وقت). يُرسَل الموقع
   الذي تُحسب له مواقيت صلاتك، مقرّبًا إلى نحو 5 كيلومترات (0.05 درجة)، ومنطقته الزمنية إلى Open-Meteo
   (‏`api.open-meteo.com` للتوقعات، و‏`air-quality-api.open-meteo.com` لجودة الهواء والغبار من Copernicus CAMS،
   و‏`marine-api.open-meteo.com` للبحر)، مع اسم التطبيق وإصداره، كل 30 دقيقة تقريبًا ما دامت الشاشة الرئيسية مفتوحة،
   ونحو مرة كل ساعة في الخلفية ما دام المفتاح مشغّلًا (مع وجود اتصال بالشبكة وألّا تكون البطارية منخفضة). ويُحفظ الرد على
   جهازك فقط. أما **تنبيهات الطقس** (متوقفة ما لم تشغّلها، تحت المفتاح نفسه) فتُحسب على جهازك من التوقعات نفسها، ولا يُرسَل
   لأجلها شيء إضافي. وإيقاف المفتاح يوقف ذلك ويحذف التوقعات المحفوظة ويزيل أي تنبيه طقس.
   **أماكن أخرى في صفحة الطقس** (التي تضيفها أنت فقط، حتى تسعة أماكن): تُحفظ قائمتها على جهازك فقط. وحين تنظر إلى طقس
   أحد هذه الأماكن يُرسَل موقعه، مقرّبًا إلى نحو 5 كيلومترات (0.05 درجة)، ومنطقته الزمنية إلى خدمات Open-Meteo نفسها،
   مع اسم التطبيق وإصداره، مرة كل 30 دقيقة تقريبًا على الأكثر ما دمت تنظر إليه. ولا يُرسَل شيء عن مكان لا تنظر إليه،
   ولا تغيّر هذه الأماكن مواقيت صلاتك ولا تنبيهاتك ولا ما تعرضه الشاشة الرئيسية.
   **مدى يقين التوقعات** (الشريط الباهت وعبارات «التوقعات متفقة» في صفحة الطقس): يُرسَل الموقع المقرّب نفسه ومنطقته
   الزمنية، للمكان الذي تُحسب له مواقيت صلاتك ولكل مكان مضاف تنظر إليه، إلى خدمة المجموعات في Open-Meteo
   (‏`ensemble-api.open-meteo.com`، مجموعة المركز الأوروبي ECMWF ذات الـ51 نسخة)، مرة كل 6 ساعات على الأكثر لكل مكان،
   ما دامت صفحة الطقس مفتوحة. وإيقاف المفتاح يحذف ما حُفظ من طقس الأماكن المضافة ومن المجموعات (وتبقى قائمة الأماكن
   حتى تحذفها).
   **خريطة الطقس** (في صفحة الطقس، والمفتاح مشغّل): لرسم الطقس فوق المنطقة الظاهرة على الشاشة تُرسَل حدود تلك المنطقة
   وشبكة من النقاط فيها (يفصل بينها 10 كيلومترات على الأقل تقريبًا، وتتباعد كلما ابتعدت بالنظر حتى العالم كله) إلى خدمات
   Open-Meteo نفسها، عند ظهور بطاقة الخريطة وعندما تستقر الخريطة بعد تحريكها، ومرة في الساعة على الأكثر للمنطقة نفسها. وتُحمَّل الخريطة نفسها (السواحل والحدود والطرق وأسماء
   الأماكن) من OpenFreeMap (‏`tiles.openfreemap.org`)، وهي كأي خدمة خرائط تعرف أجزاء الخريطة التي يطلبها جهازك (ومن ثمّ
   المنطقة التي تنظر إليها) وعنوان IP لجهازك. ولا تتطلب OpenFreeMap حسابًا ولا تضع معرّفًا. وتقول
   سياسة الخصوصية لديها إن الطلبات تصل إليها عبر الشبكة التي توصل خرائطها (‏`cloudflare.com`)، وإن سجلات الوصول لديها
   لا تحوي عناوين IP، وإن سجل الطلب الذي يفشل قد يحويه، وإن هذه السجلات تُحذف بعد 7 أيام (وبعد 30 يومًا على الأكثر عند
   هجوم أو إساءة استخدام). وتبقى أجزاء الخريطة محفوظة على جهازك، حتى 50 ميغابايت، كي لا تُجلب من جديد، وإيقاف «الطقس
   الحقيقي» يحذفها ومعها صور الطقس على الخريطة.
   **المطر المرصود على الخريطة** (طبقة المطر): تُطلب قائمة أحدث الصور ثم صور المنطقة الظاهرة على الشاشة من خدمة واحدة
   تُختار بحسب موقع المكان الذي تُحسب له مواقيت صلاتك: في الولايات المتحدة رادار هيئة الأرصاد الجوية الوطنية التابعة
   لـ NOAA (‏`opengeo.ncep.noaa.gov`)، وفي كندا رادار وزارة البيئة والتغير المناخي الكندية (‏`geo.weather.gc.ca`)، وفي
   الخليج والشرق الأوسط وأفريقيا وأوروبا وجنوب آسيا تقدير المطر من الأقمار الصناعية لدى EUMETSAT (‏`view.eumetsat.int`).
   وكل منها، كأي خدمة خرائط، يعرف المنطقة التي تنظر إليها وعنوان IP لجهازك، ولا يتطلب أيٌّ منها حسابًا ولا يضع معرّفًا.
   ولا يُحفظ شيء بعد ذاكرة الخريطة المؤقتة القصيرة.
   **السحب المرصودة على الخريطة** (طبقة السحب): تُطلب قائمة أحدث الصور ثم صور المنطقة الظاهرة على الشاشة من EUMETSAT
   (‏`view.eumetsat.int`): صورتها للعالم كله من حلقة أقمار الطقس الصناعية، وصور القمر ميتيوسات فوق المحيط الهندي نفسه حيث
   يقع المكان الذي تُحسب له مواقيت صلاتك تحته (الخليج والشرق الأوسط وأفريقيا وأوروبا وجنوب آسيا ووسطها). وتعرف EUMETSAT،
   كأي خدمة خرائط، المنطقة التي تنظر إليها وعنوان IP لجهازك، ولا تتطلب حسابًا ولا تضع معرّفًا. ولا يُحفظ شيء بعد ذاكرة
   الخريطة المؤقتة القصيرة.
   **توقعات العالم على الخريطة** (طبقات الحرارة والرياح والمطر): تُطلب قائمة أحدث التوقعات ثم صور توقعات المنطقة الظاهرة
   على الشاشة، ساعة بساعة، من خدمة الخرائط لدى معهد الأرصاد الجوية النرويجي (‏`tiles.yr.no`). وهي، كأي خدمة خرائط، تعرف
   أجزاء الخريطة التي يطلبها جهازك (ومن ثمّ المنطقة التي تنظر إليها) وعنوان IP لجهازك، ويحمل كل طلب اسم التطبيق وإصداره
   وعنوان التطبيق للتواصل (‏`minhad.app@gmail.com`) كما تطلب شروطها، ولا شيء عنك. ولا تتطلب حسابًا ولا تضع معرّفًا. ولا يُحفظ شيء بعد ذاكرة الخريطة المؤقتة القصيرة.
   **الضباب ومدى الرؤية** (سطر الضباب في صفحة الطقس وصفحة «مدى الرؤية»، والمفتاح مشغّل): يختار منهاد على جهازك أقرب محطة
   أرصاد من محطات توقعات MOSMIX لهيئة الأرصاد الألمانية (في نطاق 50 كيلومترًا تقريبًا من المكان الذي تُحسب له مواقيت صلاتك)،
   وأقرب المطارات (حتى ثلاثة، في نطاق 50 كيلومترًا تقريبًا). ثم يطلب من هيئة الأرصاد الألمانية Deutscher Wetterdienst
   ‏(`opendata.dwd.de`) ملف توقعات تلك المحطة، مرة كل ثلاث ساعات تقريبًا على الأكثر، ومن مركز طقس الطيران التابع لـ NOAA
   ‏(`aviationweather.gov`) أحدث تقارير تلك المطارات، مرة كل 20 دقيقة تقريبًا على الأكثر، ما دامت صفحة الطقس مفتوحة، مع اسم
   التطبيق وإصداره. ولا يُرسَل موقع إلى أيٍّ منهما، لكن رقم المحطة ورموز المطارات تدل على المنطقة التقريبية للمكان (في حدود
   عشرات الكيلومترات). وتذكر هيئة الأرصاد الألمانية أنها تحفظ عنوان IP لكل طلب سبعة أيام على الأكثر لتشغيل خادمها وحمايته.
   ويُحفظ ما يصل على جهازك فقط، وإيقاف «الطقس الحقيقي» يحذفه.

   **التحذيرات الجوية الرسمية** (والمفتاح مشغّل: عند فتح صفحة الطقس، مرة كل 15 دقيقة على الأكثر، وفي الخلفية حيث يتحقق
   منهاد من التحذيرات الجديدة): يسأل منهاد هيئة الأرصاد الوطنية في البلد الذي يقع فيه مكان صلاتك عن تحذيراتها. ففي
   السعودية (المركز الوطني للأرصاد، ‏`ncm.gov.sa`) والكويت (‏`met.gov.kw`) وقطر والبحرين وعُمان والأردن (نشراتها كما تُنشر لمركز
   التنبيهات التابع للمنظمة العالمية للأرصاد الجوية، ‏`cap-sources.s3.amazonaws.com`) تُنزَّل قائمة تحذيرات البلد كلها،
   ويحدد منهاد على جهازك ما يشمل مكانك منها: **لا يُرسَل أي موقع**، بل الطلب نفسه فقط (مع اسم التطبيق وإصداره) وعنوان IP
   لجهازك كالعادة. وفي الولايات المتحدة تُطلب من هيئة الأرصاد الجوية الوطنية (‏`api.weather.gov`) التحذيرات عند موقع
   مكانك مقرّبًا إلى نحو كيلومتر واحد (0.01 درجة)، لأنها هي التي تحدد منطقة التحذير التي يقع فيها المكان. وفي كندا
   تُطلب من وزارة البيئة والتغير المناخي الكندية (‏`api.weather.gc.ca`) التحذيرات داخل مربع عرضه نحو 20 كيلومترًا حول
   موقع مكانك مقرّبًا إلى نحو 5 كيلومترات، ثم يتحقق منهاد من مكانك بدقة على جهازك. أما في الإمارات فلا تتوفر نشرة
   للتحذيرات، فلا تذكر الصفحة إلا موقع المركز الوطني للأرصاد، وتنسخ لمستُه عنوانه لتفتحه بنفسك (لا يفتح منهاد شيئًا خارجه). ولا يُرسَل شيء إلى
   أي جهة في البلدان الأخرى. ويُحفظ ما يصل على جهازك فقط، ويُحذف عند إيقاف المفتاح.
   **التوقعات الرسمية**: إن كان مكان صلاتك على بعد 50 كيلومترًا أو أقل من مدينة خليجية في الخدمة العالمية لمعلومات
   الطقس (‏`worldweather.wmo.int`، ويديرها مرصد هونغ كونغ للمنظمة العالمية للأرصاد الجوية)، تُنزَّل توقعات تلك المدينة
   الصادرة عن هيئة الأرصاد الوطنية فيها، مرة كل 3 ساعات على الأكثر. ويذكر الطلب اسم المدينة لا موقعك. وتُحفظ على جهازك
   فقط، وتُحذف عند إيقاف المفتاح.

ويستخدم منهاد كذلك خدمات هي جزء من هاتفك، وقد ترسل معلومات إلى مزوّدها:

5. **خدمة أسماء الأماكن في هاتفك (‏Geocoder في أندرويد، ومزوّدها في معظم الهواتف Google).** ليعرض منهاد اسم مكانك
   («الكرامة، دبي») يعطي موقعك لهذه الخدمة كلما تغيّر موقعك أكثر من 300 متر تقريبًا (الموقع الدقيق) أو 3 كيلومترات
   (التقريبي)، وكذلك عندما تضع دبوسًا على الخريطة أو تُدخل إحداثيات. وأثناء اختيارك مكانًا من الخريطة يعطيها أيضًا النقطة
   التي تحت الدبوس كلما توقفت الخريطة، وذلك فقط إذا لم يكن في قائمة منهاد اسم لذلك المكان بحروف لغتك. وعند البحث عن مكان باسمه تُعطى الكلمات التي
   تكتبها لهذه الخدمة. وتعامُل الخدمة مع الطلب تحكمه سياسة الخصوصية لمزوّدها (سياسة Google إن كانت هي المزوّد).
6. **خدمة الموقع في هاتفك** (خدمات Google Play في معظم الهواتف) هي التي تعطي الموقع. وإرسالها شيئًا إلى مزوّدها
   يتوقف على إعدادات الموقع في هاتفك، لا على منهاد.

بين أجهزتك أنت:

7. **ساعتك.** إذا استخدمت منهاد على ساعة Wear OS مقترنة بهاتفك، يرسل الهاتف إلى الساعة ما تحتاج إليه لعرض المواقيت
   نفسها: موقعك واسم المكان، والمنطقة الزمنية، وإعدادات الحساب، وخيارات التنبيهات، ومواقيت الأسابيع القادمة،
   وواجهة الساعة أو التصميم الذي اخترته، وكذلك تسجيلات الأذان أو الأصوات التي استوردتها إذا اخترتها لتنبيهات
   الساعة. وإذا كان «الطقس الحقيقي» مفعّلًا يرسل إليها أيضًا الطقس الذي يحفظه الهاتف لمكان مواقيتك (اسم المكان، وموقعه
   بدقة عُشر درجة، وتوقعات الساعات القادمة)، وإذا كان متوقفًا فلا يرسل إلا أنه متوقف. وتخبر الساعةُ الهاتفَ بإصدار تطبيقها وإصدار Wear OS وحالة واجهة الساعة، وهل الإشعارات والمنبّهات
   الدقيقة مسموحة، وأي الأصوات لديها. يجري ذلك عبر اتصال Wear OS نفسه بين جهازيك المقترنين (توفّره خدمات
   Google Play). وإذا أعددت الساعة من الساعة نفسها بخيار «استخدام موقعي» فذلك الموقع يبقى على الساعة. وإذا ثبّتَّ
   تطبيق الساعة من الهاتف عبر الواي فاي (من شاشة الساعة، حين لا تكون نسخة المتجر على الساعة)، يبحث الهاتف في شبكتك
   المحلية عن خدمة «تصحيح الأخطاء اللاسلكي» في الساعة ويرسل التطبيق إليها مباشرة عبر تلك الشبكة، لا عبر الإنترنت؛
   ويحفظ الهاتف عنوان الساعة في الشبكة واقترانها كي لا يحتاج التثبيت التالي إلى رمز جديد. ولا يدخل هذا الاقتران في
   نسختك الاحتياطية على أندرويد.

وفقط عندما تختار أنت:

8. **«مشاركة التقرير»** (الأذان ← سجل التنبيهات) يجهّز نصًّا عاديًّا فيه إصدار منهاد، وصانع هاتفك وطرازه وإصدار
   أندرويد، وإعدادات التنبيهات وسجلّها، ويسلّمه إلى التطبيق الذي تختاره (البريد أو تطبيق مراسلة مثلًا). لا يتضمن
   موقعًا ولا اسم مكان، ولا يُرسَل شيء إلا إذا أرسلته أنت.
9. **«أرسل ملاحظاتك»** (الإعدادات) يكتب رسالة بريد إلى minhad.app@gmail.com في تطبيق البريد لديك، لترسلها أو لا:
   كلماتك، وموضوعها، وإن أبقيت «تضمين تفاصيل التطبيق» مفعّلًا: إصدار منهاد ولغته، وصانع هاتفك وطرازه وإصدار
   أندرويد، وطريقة الحساب واسم المكان الذي تعرض مواقيته (لا موقعك أبدًا). وتعرض الصفحة بالضبط ما يُضمَّن. وتصلنا
   رسالتك كما يصل أي بريد، مع عنوانك، ولا نستعملها إلا لقراءتها والرد عليك.
10. **الروابط.** لا يفتح أي زر في منهاد صفحة ويب أو تطبيقًا آخر (منذ 29 نوفمبر 2026). وحيث يكون لمصدرٍ عنوان على الويب (مثل
   مصدر تسجيلٍ ورخصته، أو هيئة أرصاد)، تنسخ اللمسة العنوان، وما يجري في موقعٍ تفتحه بنفسك بعد ذلك تحكمه سياسته.

لا نبيع المعلومات ولا نشاركها مع أحد لأغراض الإعلان، لأنها لا تصل إلينا أصلًا.

### ادعم منهاد

**[للمراجعة] المدفوعات.** منهاد مجاني، وليس فيه ما يجب دفع ثمنه. إذا اخترت أن تدعم تطويره (الإعدادات ← ادعم منهاد)
فالدفع يجري عبر Google Play وفي نافذته هو، وتعالجه Google وفق سياسة الخصوصية الخاصة بها. لا يرى منهاد بطاقتك ولا
حسابك ولا طريقة دفعك، ولا يطلب منك شيئًا. وتعطينا Google، كما تعطي ناشر كل تطبيق، سجلًّا بكل طلب: رقمه وتاريخه
ومبلغه والمنتج، وبلد المشتري (وقد تُظهر تقارير Google المدينة والرمز البريدي للدفع). ولا تعطينا اسمك ولا بريدك
الإلكتروني. نستخدم ذلك السجل لحساباتنا ولردّ المبالغ فقط.

وعلى جهازك لا يحفظ منهاد إلا أن الدعم قد قُدِّم وعدد مراته، ليشكرك ولا يذكر الدعم بعد ذلك، وعدد الأيام التي فُتح
فيها التطبيق، وهو ما يحدد هل يُذكر الدعم أصلًا. وهذا لا يغادر جهازك أبدًا.

برمجيات الفوترة من Google جزء من التطبيق لهذا الغرض وحده. تبدأ عملها عندما تفتح صفحة الدعم، أو لإتمام دفعة بدأتها،
وقد ترسل حينها إلى Google معلومات تقنية عن عملها.

### الأذونات وكيف تسحبها

| الإذن | لماذا يطلبه منهاد | من دونه |
|---|---|---|
| الموقع (الدقيق أو التقريبي) | مواقيت الصلاة والقبلة لمكانك | تختار مكانك يدويًّا |
| **[للمراجعة]** الموقع «طوال الوقت» | التحديث الاختياري والتطبيق مغلق | تُحدَّث المواقيت عند فتح التطبيق |
| الإشعارات | تنبيهات الصلاة مع زر الإيقاف، والتذكيرات، وإشعار العدّ التنازلي | لا يظهر أي تنبيه ولا يُسمع |
| المنبّهات والتذكيرات (المنبّهات الدقيقة) | الأذان في دقيقته تمامًا | قد تتأخر التنبيهات |
| إشعارات ملء الشاشة | شاشة الأذان فوق شاشة القفل | إشعار عادي فيه زر الإيقاف |
| تشغيل خدمة في الواجهة | تشغيل الأذان، وإبقاء إشعار العدّ التنازلي يعمل | يُمنح عند التثبيت |
| التشغيل عند بدء الجهاز، والاهتزاز، وإبقاء الجهاز مستيقظًا أثناء التشغيل | إعادة ضبط التنبيهات بعد إعادة التشغيل، والتنبيه نفسه | يُمنح عند التثبيت |
| الإنترنت | الاتصالات الأربعة المذكورة أعلاه | يُمنح عند التثبيت، وكل ما عداها يعمل دون اتصال |
| على الساعة: إضافة واجهة منهاد وعرضها | واجهات الساعة التي يقدّمها منهاد | تُسأل على الساعة قبل عرض الواجهة |

يمكنك تغيير أي إذن في أي وقت: **الإعدادات ← التطبيقات ← منهاد ← الأذونات** في أندرويد (وعلى الساعة: **الإعدادات ←
التطبيقات ← منهاد ← الأذونات**). وفي منهاد نفسه: الإعدادات ← الموقع، حيث يمكنك اختيار المكان يدويًّا وإيقاف
«التحديث في الخلفية».

### الحفظ والحذف

كل شيء على جهازك، فالأمر بيدك:

- الأصوات التي استوردتها تُحذف من: الأذان ← أصواتي.
- **الإعدادات ← التطبيقات ← منهاد ← مساحة التخزين ← محو البيانات** يمحو كل ما خزّنه منهاد على ذلك الجهاز، وكذلك
  إلغاء تثبيت التطبيق.
- النسخة الاحتياطية في حسابك على Google، إن وُجدت، تُدار من إعدادات النسخ الاحتياطي في حسابك.

ولأننا لا نحتفظ بأي شيء عنك، فليس عندنا ما نحذفه أو نصحّحه أو نسلّمه. وإن كان لديك سؤال مع ذلك فراسلنا.

### الأطفال

منهاد تطبيق لعموم المستخدمين وليس موجَّهًا إلى الأطفال دون 13 سنة. ولا نجمع عن علمٍ معلومات شخصية من أحد، ومنهم
الأطفال، لأن التطبيق لا يرسل إلينا شيئًا.

### التغييرات

إذا تغيّر التطبيق بما يمسّ هذه السياسة، فسنحدّث هذه الصفحة وتاريخها قبل إصدار ذلك التغيير.

### للتواصل

منهاد · minhad.app@gmail.com
