# The owner's weather idea (for 0.36 or later): the temperature on the home screen, and Minhad's own weather app behind it

**Status: an idea, not started.** The owner, 7 December 2026: "I am not telling you to work on it right now. Don't work
on it right now." He will start it himself, probably once his gaming PC is on, and may give it to Fable 5.2 or to
Claude. Whoever builds it reads this file, `docs/briefs/035_OWNER_REQUEST.md` (request 24, the real-weather sky) and
`docs/research/036_WEATHER.md` (sources, terms, privacy, how it fits the renderer) first, then
`docs/research/036_WEATHER_SOURCES.md` (9 December 2026: every free source for the weather app without a server, by feature
and region, the Gulf, what stays impossible, and what only the owner can do; its notes in `docs/research/036_weather_sources/`).

## His words (7 December 2026, verbatim)

> You know, you're really giving me ideas. Listen, I feel like if the user turns on the use real weather feature in the
> settings, you should just use, a small just degrees. It shows your temperature in degrees Celsius or Fahrenheit,
> whatever you choose, and that's it. That's the only thing you would see on the home screen, just the degrees of your
> current place and time. Of course, the scenery would be 100% accurate to your weather and everything I described
> before, including the clouds and everything. But as soon as you click that degrees icon, it opens up basically
> another app. It's still Minhat, still the same app, but it opens up another app, and that app is the world's best
> weather app. That is, made for prayer times instead. Like, I want that app to look better than the Samsung weather
> app and the Apple weather app and all of the paid top world-class weather apps. I want it to look absolutely
> amazing, and it is customized for the prayer times. It will look absolutely breathtaking. All the features you could
> think of in the best weather apps. Just the absolute best features, everything. And I want it to be totally free,
> 100% free. I don't have to pay a single dime. And the data should be very accurate. And it should work anywhere in
> the world. You should get all the data you would get for the top tier weather apps. And that data will be displayed
> in the most aesthetic and beautiful way possible. I'm not saying it would just compete with the best weather apps in
> the world. I'm saying it will far surpass them. This is a great idea, Claude. I really like it. The user would not
> even know about this feature unless he turns that use real weather app in the settings and he clicks on the
> degrees. That's pretty cool. It should be the absolute best. I am not telling you to work on it right now. Don't
> work on it right now. I might have Fable 5.2 work on it. But I just want to keep talking to you about this. I want
> you to give me proposals and tell me what you think. And one thing I wanted to mention is right now we have the moon
> feature. Like when I see the moon and I click it, it would show me the moon menu. There's a problem currently. I
> can't open that moon menu unless I can see the moon on the home screen. There's no other way to turn it to open that
> moon menu. And right now, don't worry about it. That moon menu will be available on the home screen. Like when you
> click the moon, and just the way it is right now. Okay? Don't change anything. I don't want to change that. So I
> would not be able to open the moon menu unless I can see the moon on the home screen scenery and I click on it. And
> there will be nothing indicating that if I click on the moon it would open the menu. No. Well, currently. This is my
> idea currently. Tell me what you think. But once we incorporate this new weather app within Minhat, when I click on
> Celsius, as I told you, it would show the best weather app in the world, and it has a lot of data. Through those
> data, of course, you'll find the moon there. Everything about the moon. Don't work on this right now. Just tell me
> what you think. Let's talk about it. And maybe give me, something to say in the future. I believe I should
> definitely work on this when you have access to my gaming computer. That will be more suitable in my opinion. So
> let's just keep discussing, and then once I have my gaming computer I'll tell you to begin working on it, or I might
> tell Fable 5.2 to begin working on it. But I want you to make sure you have my ideas. Okay, store my ideas with you
> right now. So in the future, when I tell you to start working on it, you know what I'm talking about. And you know
> what I exactly want and what I don't want. Okay, just tell me what you think.

("Minhat" is Minhad, as spoken.)

## What he wants (the lead's reading of his words)

1. **One switch, "Real weather", in Settings** (next to Real sky and Real seasons, request 24). Off: nothing changes.
2. **On the home screen, only a small temperature**: the degrees at the user's place and the current time, in °C or °F
   as the user chooses. Nothing else is added to the home screen. (This replaces the earlier proposal of a line such
   as "Dubai · 24° · Clear" and of weather signs on the prayer rows: he chose just the degrees.)
3. **The scenery matches the real weather** everywhere the home sky is drawn, clouds included, as described in
   request 24 (scrubbing the day shows what happened earlier and what is expected later).
4. **Tapping the degrees opens a whole weather app inside Minhad**: still Minhad, but it feels like its own app.
   - It must look better than Samsung Weather, Apple Weather and the paid top apps, "breathtaking", and far surpass
     them, not merely compete.
   - It is made for prayer times: the weather told through the day's prayers.
   - It has the best features of the best weather apps.
   - It is totally free: the owner pays nothing.
   - The data are very accurate and work anywhere in the world, as complete as the top apps' data.
5. **It is a hidden reward**: a user finds it only by turning Real weather on and tapping the degrees. Nothing
   announces it.
6. **The Moon**: the moon menu on the home screen stays exactly as it is. It opens only by tapping the Moon when it
   is in the scenery, with no hint that it can be tapped. Do not change that. The weather app gets a full Moon
   section ("everything about the moon"), so the Moon's details can be reached when the Moon is not in the sky.
7. **When**: not now. On the owner's PC (more suitable: real GPU, cloud bakes for the new weather skies), when he says
   so.

## The lead's proposals (Claude, 7 December 2026: proposals for the owner, not decisions)

**The page.** It opens over the same living sky, which shows the weather now. On top of it:
- the place, a big temperature, and one plain sentence ("Clear and hot; a light breeze after Asr");
- **the day as prayers**: Fajr to Isha in a row, each with its sky, temperature, feels-like and chance of rain;
- an hour-by-hour ribbon with the prayer times marked on it;
- ten days ahead, with each Friday marked for Jumu'ah;
- then the detail cards: feels like, humidity, wind, UV, visibility, pressure, dew point, air quality, sunrise and
  sunset (Shuruq and Maghrib), and the length of the day;
- **the Moon** (computed by Minhad itself, offline, exactly; no weather data needed): phase, Hijri day, rise and set,
  the next full and new Moon, and where it is now.

**Ideas no weather app has** (each needs his yes):
- **Will the new crescent be seen tonight?** On the 29th of a Hijri month: the Moon's visibility, which Minhad
  computes, combined with the forecast cloud over the western horizon after Maghrib.
- **Leave for the masjid**: "Rain from 6:40: leave for Maghrib before it starts", when it matters.
- **Ramadan**: the weather at Suhoor and Iftar; heat while fasting.
- **Eid morning**: the forecast for the Eid prayer, for an outdoor musalla.
- **Makkah and Madinah** as places that are always there, for families of people on Hajj or Umrah.
- **Stargazing for Qiyam**: cloud and moonlight through the last third of the night.
- On the watch: the temperature as a complication, and the weather in a tile.

**What "free, accurate, everywhere" can honestly mean** (research: `docs/research/036_WEATHER.md`):
- **Accuracy.** Forecasts are forecasts: no app, Apple's included, is "100% accurate". MET Norway, free with a credit
  line, serves ECMWF's global model, the most accurate in the world, so Minhad's forecast can be as good as the top
  apps' forecasts. The page should still never promise certainty.
- **Free for the owner.** If each phone asks the weather service itself, as Minhad does today for everything, there
  is no server and no bill. MET asks for a cache once traffic is high; a free tier of a hosting service (for example
  Cloudflare's) could serve as one for a long time. To be checked before it is needed.
- **What free sources cannot give everywhere** (to be researched again before building; some may have changed):
  - minute-by-minute rain for the next hour (MET has it for the Nordic countries only);
  - worldwide rain radar maps;
  - official severe-weather warnings for every country;
  - pollen outside Europe;
  - observed (rather than forecast) weather for the hours already past.
  The page shows what is available where the user is, and leaves out what is not, rather than showing poor data.
- **Air quality** comes from Copernicus (CAMS), free and worldwide. It needs a second source, with its own terms.

**Discovery.** He wants it hidden. One suggestion, for him to accept or refuse: the Real weather switch's one-line
description in Settings could say "tap the temperature for the full forecast", so that a user who turned it on is not
left guessing. Otherwise only the tap reveals it.

**Decided by the owner (7 December 2026):** yes to the description, and more: "putting, a small description and
the real weather switch in the settings, or even maybe adding a small button that will open it directly in the
settings, so you could either open it on the home screen or in the settings." So the Real weather switch has a
one-line description and a button that opens the weather app; the home screen's temperature opens it too.

**The owner's verdict on the "no weather app has" ideas (7 December 2026):**
- **Refused:** the crescent-sighting forecast, "leave for the masjid before the rain", Ramadan's Suhoor and Iftar
  weather, the Eid-morning forecast, and the last third of the night's sky. Do not build them.
- **Changed:** no special Makkah and Madinah. Instead, his words: "Just like you chose the prayer time location, it
  would show the weather in that same location": the weather follows the place the prayer times are for, chosen the
  same ways (GPS, the map, latitude and longitude, or any other option the Location page has).
- **Accepted:** "Number 7 is not a bad idea": the temperature as a watch complication, and a watch tile with the
  weather.

## Not to do (his words, and the rules)

- Not before he says to start.
- Nothing on the home screen but the degrees (no condition words, no icons, no extra lines).
- No change to how the moon menu opens from the home screen, and no hint added to it.
- Nothing that costs him money (no paid weather plans).
- No source whose terms forbid this use, no scraping (CLAUDE.md rule 7), and the user's position rounded and sent only
  with the switch on (`docs/research/036_WEATHER.md`, privacy).
- Not hidden in the code: the new data go through the privacy policy and Google Play's data-safety form before any
  release.

## Decided by the owner, 9 December 2026 (on his PC, after 0.35's release)

His words: "I want you to get absolutely the most data possible for free and without running a server. I want this app
to compete with the top apps in the world. I want it to have basically everything they have, but for completely free
and no server. And by the way, I read the terms and conditions and I accept them. I want every single data that you
can get for free. I don't care if you need 1 million sources. I just want the most accurate and free data out there
that will work worldwide. Even if some of the data is just country specific, that data would just be displayed if
you're in that country. But you should, of course, try to make it as worldwide as possible."

- **MET Norway's terms: read and accepted by the owner** (9 December 2026). Step A0's first half is done.
- **No server.** Every source is called from the phone itself. So: no paid plans, and no source whose free use needs
  one shared key in the APK (it can be pulled out, and all users share its limit), unless its terms allow exactly that.
- **As many free sources as it takes**, the most accurate available for each place: worldwide first, and country or
  region sources (national weather services, warnings, radar) used where the user is, their data shown only there.
- Still bound by: each source's own terms (read and recorded before use, CLAUDE.md rule 7: no scraping), credit as
  each licence asks, the privacy policy and Google Play's data-safety form listing every service the phone contacts,
  and nothing shown that is not available honestly where the user is.

## The providers' answers (the owner, 9 December 2026)

After `docs/research/036_WEATHER_SOURCES.md`, the owner sent emails (drafted for him in this session) to Open-Meteo, the
US Aviation Weather Center (aviationweather.gov's Data API), Visual Crossing (its keyless tier) and, optionally, the
UAE's NCM. His words: "All of them replied and gave me written approval to use it with no problem." So, on his word:
- **Open-Meteo**: may be called directly from every phone (the primary source, with MET Norway as the fallback).
- **aviationweather.gov**: METARs may be fetched from each phone.
- **Visual Crossing**: written approval for the keyless tier from each installation (a third worldwide source).
- The replies themselves were not pasted into the session: their exact conditions (limits, User-Agent, credit lines)
  are to be read from them before building. Keep copies with the owner, not in this repository (they carry addresses).
- **NCM (UAE)**: if it replied with a feed or API, its details and terms are needed before it can be used.

**Scale: not a concern yet.** His words: "When the app grows to thousands of users, then we'll start to worry about it.
But for now, we don't need to worry about it. I mean, we already only have one user currently, which is me." So build
for direct calls now; keep the research's rules that cost nothing (each feature with a fallback source, a 429 stops and
switches source, random timing, caching, one fetch shared by the sky and the weather app), and revisit the traffic
clauses (MET's caching proxy above "a lot of traffic", Open-Meteo's per-application judgement) when users reach the
thousands.

## Decisions waiting for him (when work starts)

- Air quality: yes in principle ("every single data"); which source depends on its terms.
- Who builds it: Claude or Fable 5.2, and on his PC.
