# Support Minhad (0.34): notes

30 November 2026. Branch `feature/034-support`, from `release/033`. For release 0.34, not 0.33.

The owner, the same day: "I want this app to have a donation feature for me, where the user can easily donate me
any amount of money ... the process of donation should be extremely easy. It should have like every form of
payment. It should be very quick and easy. It shouldn't really annoy the user too much with asking them for
money. But it shouldn't be so hidden that the user has no idea. I want you to implement this in a very smart way
... this app will have absolutely no ads or any subscription of any kind. Everything will be 100% free and
ad-free ... I want the design to be very good, Apple-like."

What was built: a tip jar of six one-time products through Google Play's billing, on a page of its own
(Settings → Support Minhad), a permanent row in Settings, and one dismissible card shown once after real use.
The owner's own steps are in [SUPPORT_SETUP.md](SUPPORT_SETUP.md).

**What has and has not been tested, plainly.** Everything here was tested against a stand-in store
(`FakeSupportStore`) and drawn by Robolectric. **No real purchase was made, Google's payment sheet was never
opened, and nothing ran on a phone**: that needs the owner's Play Console account, the six products and a build
installed from Play (SUPPORT_SETUP.md, section 6). `PlaySupportStore`, the part that talks to Google's library,
is the one piece whose behaviour with the real Play Store is unproven; it was read against the library's own
classes (9.1.0, with `javap`) and run on Robolectric's Android, which has no Play Store, where it answers "no
store" and breaks nothing.

---

## 1. Google's rules: what was read, and what is from memory

Read on 30 November 2026 from Google's own pages (fetched in this session; the pages carry no "last updated"
date, only "©2026 Google"):

| Point | Source | What it says (their words) |
|---|---|---|
| In-app payments must use Play's billing | Play Console Help, **Payments** policy (answer 9858738), section 2 | "Play-distributed apps requiring or accepting payment for access to in-app features or services, including any app functionality, digital content or goods ... must use Google Play's billing system for those transactions unless Section 3, 8, or 9 applies." |
| No leading to another way of paying | same, section 4 | "apps may not lead users to a payment method other than Google Play's billing system. This prohibition includes ... In-app webviews, buttons, links, messaging, advertisements, or other calls to action" |
| Charitable donations must NOT use it | same, section 3 | "Google Play's billing system must not be used in cases where: ... payments include peer-to-peer payments, online auctions, and tax exempt donations" |
| Tips | Help, **Understanding Google Play's Payments policy** (answer 10281818), FAQ | "Do direct tips or contributions from user to creator require Play's billing system? In cases where 100% of the tip or contribution from a user goes to the creator and the payment does not grant access to any digital content or services ... then we regard this as a peer-to-peer payment and use of Google Play's billing system is not required. If any of these things is not true, then Google Play's billing system must be used" |
| Fee | Help, **Service fees** (answer 112622) and **Changes to Google Play's service fee in 2021** (10632485) | 15% "for the first $1M (USD) revenue earned by the developer each year" for "developers enrolled in the 15% service fee tier"; 30% above. For users in Australia, the EEA, Japan, the UK and the US a new table since mid-2026: first US$1M, "10% + 5% billing fee". Enrolment: an account group, then "Review and enroll". |
| UAE can be a merchant | Help, **Supported locations for developer and merchant registration** (9306917) | United Arab Emirates: developer registration ✔, merchant registration ✔, "AED[1]", "[1] Developers in these countries will be paid in USD or EUR" |
| Payouts | Help, **Order processing and payouts** (137997); Payments center, **Merchant payout schedule** (7159355); **Wire transfer payouts** (2700656) | Paid "around the 15th of the following month"; minimum "USD wire-transfer payouts: US$100"; the UAE is in the wire-transfer list; wires "can take 5–7 business days" |
| Products | Help, **Create an in-app product** (1153481) | "Monetize with Play > Products > One-time products"; an ID "can't be changed or reused"; "you need to declare the com.android.vending.BILLING permission"; the Cart Abandonment Reminder is "on by default", with an opt-out form |
| Licence testers | Help, **Test in-app billing ... with application licensing** (6062777) | "Manage account > Play apps settings > Monetization settings > License testing"; "your own publishing account is always considered a licensed tester"; "You must publish your one-time products ... before they can be tested" |
| The library | developer.android.com, **Play Billing Library release notes**; Google's Maven (`maven-metadata.xml`, the 9.1.0 POM and AAR) | Newest: **9.1.0 (18 June 2026)**; 9.0.0 (19 May 2026). minSdk 23 (since 8.1.0; the AAR's manifest says 23), targetSdk 35. 8.0.0 removed `queryPurchaseHistory`, the old `enablePendingPurchases()`, and added `enableAutoServiceReconnection()`. |

**The one point that is an interpretation, not a quotation.** The policy text does not name "a tip to the app's
own developer". The FAQ on tips is about platforms where one user tips another ("creator"), and calls that
peer-to-peer. A payment to the app's maker, taken inside the app, is what section 2 and section 4 govern in
practice: tip jars sold as in-app products are common on Play, and apps that linked out to PayPal or the like
for developer tips have been removed over the years (this last from memory: WireGuard in 2019 is the case I
recall). Using Play's billing for it is the reading that cannot get the app removed; linking out is the reading
that can. If the owner ever wants certainty, Play Console's policy support can be asked in writing.

From memory, not read here (marked so in SUPPORT_SETUP.md): the US$25 registration fee; that Google collects VAT
on purchases in the UAE; the W-8BEN form; what Google's order reports show about a buyer; Apple's guideline
3.1.1, its US$99 a year, the Small Business Program's 15% and its payout timing; Samsung's fee; the UAE's
Donations Regulation Law (Federal Decree-Law No. 3 of 2021) and anything about UAE licensing and tax. The last
is deliberately not advised on: SUPPORT_SETUP.md tells the owner to ask an accountant or the licensing
authority, with the exact sentence to say.

---

## 2. Decisions, with their reasons

**Six fixed amounts, not "any amount".** A store's billing sells products. Six tiers, US$1.99, 4.99, 9.99,
19.99, 49.99, 99.99, each roughly double the last, so every person finds one near what they had in mind. Play
converts them per country. The second (US$4.99) is quietly suggested: a low anchor is a courtesy, a high one is
pressure.

**Consumed at once.** Each is a one-time product that is used up as soon as it is paid, so it can be given
again. Using it up also tells Google it was received (Google refunds a purchase an app does not confirm within
three days).

**Words.** "Support Minhad", never "donate". The page says in so many words: "It unlocks nothing, and it is not
a charitable donation." No religious wording at all, no hadith, no counters, no "others gave", no urgency. The
search keywords of the Settings row do contain "donate" and "tip" (people will type them); they are never shown.

**Arabic: «دعم منهاد», not «ادعم منهاد».** The lead proposed the imperative. A noun is better as the name of a
row and a page: every row of Settings is a noun («أوقات الصلاة», «عن منهاد»), and an imperative in a list of
nouns reads as an instruction, which is the pressure this feature avoids. The headline is «منهاد مجاني»; the
sentence «بلا إعلانات ولا اشتراكات، وكل ما فيه متاح لك. إن أصبح منهاد جزءًا من يومك، يمكنك أن تدعم تطويره.»
The owner should read the Arabic himself: it was written with care but not checked by a second reader.

**Where the one card lives: the top of Settings, not the home screen.** The lead offered both. The home screen
fits the day exactly above the tab bar ("every prayer of the day is fully visible ... without scrolling"), so a
card at its foot would be under the tab bar where nobody scrolls, and a card anywhere else on it would cover a
prayer or shrink the sky, on the screen the owner guards most. Under the place's card on Settings' first page is
where an iPhone's own Settings puts its suggestions: a page one browses, nothing covered, a cross to close.
**The cost, said honestly:** someone who never opens Settings after their second week never sees the card. They
still have the row. If the owner finds that too hidden, the honest next step is one row in 0.34's "What's New"
sheet for people updating ("Minhad stays free. You can now support its development: Settings → Support
Minhad"), which is the app's existing place for telling people something once. Not built: it is the lead's and
owner's call, and What's New belongs to the release.

**The card's rules** (`SupportAsk`, pure, tested): installed ≥ 14 days AND opened on ≥ 10 different days AND
the welcome done AND more than 3 minutes from any of the day's six times AND the store can take a payment here
AND the person has not given, dismissed it, followed it, or opened the Support page by themselves. Decided once
when Settings is drawn, from what is in memory, so it is there on the first frame or not at all (never appearing
under a finger). Once shown it stays for 7 days at most, then is over. **No reappearance after a year**: once is
once (the default the lead named; I agree with it, since the row is permanent).
"At most once" is read here as one episode of up to a week, not one visit: someone who came to Settings to
change a theme may not have looked. `SupportAsk.CARD_DAYS` is the number to change if one visit is wanted.

**The row on a phone without Google Play: hidden.** The lead's brief leans to keeping it and asks for an
argument. On a phone with no Play Store at all (Huawei since 2019, phones sold in China, de-Googled phones) the
page could never work, and "needs Google Play" on a phone that cannot have it reads as a taunt; a row that leads
only there is clutter in a Settings page that was cut to nine rows on purpose. So `Support.storeOnPhone` looks
for Play's billing service and Settings leaves the row out when it is absent. Where the Play Store exists but
this build did not come from it (the owner's GitHub builds, a tester's sideload) the row stays and the page says
its calm line, because there the state may change. The card needs both the store and an install from it.
A Galaxy Store or AppGallery build would bring its own `SupportStore` and its own probe.

**Start-up, battery, offline.** Nothing of Google's library is built or bound when the app starts. The client is
made when the Support page opens and ended when it closes (`SupportViewModel.onCleared`). The library has no
ContentProvider and no start-up initialiser (its manifest and those of its `datatransport` dependencies were
read: two activities, a job service, a receiver, a discovery service; nothing runs until the client is built).
The activity's `onStart` makes one call, `Support.appOpened`, which four seconds later, off the main thread,
writes today's date into a small file once a day. It touches the store only if the record says a payment is
unsettled, or for seven days after the store's sheet was last opened (below). The page makes no network call of
its own; with no internet it says so and the rest of the app is untouched.

**Purchases that finish when nobody is looking.** Three cases, all tested with the fake store:
a slow payment (cash) that arrives days later; a payment that went through just as the app was closed; and a
sheet closed here but completed later from the Play Store (Google's "Cart Abandonment Reminder", on by default:
SUPPORT_SETUP.md tells the owner to opt out, since it is a nudge to pay). For all three the next start settles
it quietly (`SupportSettler`), counts it, and the Support page says its thanks the next time it is opened. No
notification is posted, by design.

**Prices as the store wrote them**, in the digits chosen in Minhad (the app's rule for every number). Only the
digits' own signs change. A "." between Western digits is left alone, because it is a decimal point in one
country's prices and a thousands mark in another's ("Rp 1.599.000"); my first version rewrote it and its own
test caught the mistake.

**No server-side check of purchases.** Google recommends verifying purchases on a server. Minhad has no server
and nothing is unlocked, so there is nothing to steal by faking a purchase on one's own phone: the worst case is
a thank-you nobody paid for.

**What the dependency adds** (to be measured on a release build when the Gradle queue allows; see section 7):
`com.android.vending.BILLING` (a normal permission, no prompt), two transparent proxy activities, and through
`datatransport` a job service and a receiver for the library's own diagnostics to Google.
`ACCESS_NETWORK_STATE` and `INTERNET` are in its manifest too; the app already has both (WorkManager, the
Singapore timetable). The library's POM also asks for `play-services-location` 19.0.0; the app already carries
21.3.0, so nothing new comes in for that. The Java artifact alone is used, not `billing-ktx`, which is built
with a newer Kotlin than the project's 2.1.21.

---

## 3. The design

### What respected apps do, and what a designer at Apple would say of each (from knowledge of these apps, not from fresh screenshots)

- **Apollo, Ivory, Mela, Carrot and most indie iOS apps**: a "Tip Jar" row in Settings, a list of three to five
  rows, each a cute name ("Kind tip", "Generous tip") and a price button. *Criticism:* honest and never nagging,
  but it reads as a price list; the names are noise one has to read to compare what are only numbers; and
  nothing says it exists, so few find it.
- **Signal**: a "Donate to Signal" row, and now and then a card at the top of the chat list with "Donate" and
  "Not now". The page: an illustration, one line, a grid of amounts, Continue. *Criticism:* the best of them. The
  grid of bare amounts is right. But the card returns again and again, and choosing an amount then pressing
  Continue is two steps where one would do.
- **Wikipedia**: banners with countdown-like urgency. *The anti-pattern.*
- **Most prayer apps**: ads, or a "Premium" upsell on every third screen, sometimes with religious wording about
  the reward of giving. *The thing Minhad exists not to be.*

What follows for Minhad: a permanent quiet row (as Apollo); one card, once, with a cross (as Signal, without the
return); the amounts alone, one touch each (as Signal's grid, without the second step); none of the names.

### Three concepts, drawn

(Renders: `app/build/design/support/concept_a_list.png`, `concept_b_amounts.png`, `concept_c_arch.png`.)

- **A. The list.** A grouped list of six named tips with a price capsule at each row's end. Familiar, and it
  is a shop: six equal rows of text to read, the names say nothing the prices do not, and it is the page of
  every other app.
- **B. The amounts.** The sign, a headline, one sentence, then six large panes of glass with nothing on them but
  the price, in two columns. One touch opens Google's sheet. Nothing to read but numbers; the eye goes sign →
  headline → amounts.
- **C. The Sun's arch.** Minhad's own picture: one amount at a time over the Sun's path, chosen by moving the
  Sun along it, and a gold button. The most "Minhad", and something for the hand. But it hides five of the six
  prices until one explores; it takes two actions where B takes one ("very quick and easy"); it needs a second
  set of controls for TalkBack; and making the sky brighter as the amount grows would tie light to money, in an
  app whose light means prayer. That is a quiet form of the pressure the brief forbids.

**Chosen: B.** It is the fastest and the most honest: everything on offer is in sight, and one touch does it.
Minhad's identity comes from where it stands, not from a gimmick: the sky of the moment behind it, and the
sign, which is the Settings row's own small disc of dusk sky with a heart, enlarged, so the row, the card and
the page are one thing at three sizes.

### The thank-you moment

When the store says the payment went through: a confirming haptic tap; the light of the disc's horizon rises
through it and the heart turns pale gold; two rings of light widen from the disc and fade; nine of Minhad's
eight-pointed stars leave upwards, slow, turn and fade; the heart beats once (a spring); the headline becomes
"Thank you". About 1.9 seconds. With animations off: the tap, and the words and the lit sign at once. Afterwards,
and on every later visit, the page is in its quiet state: the lit sign, "Thank you", one line, and "Give again"
over the amounts. Everything in the moment is drawn (read in the draw phase) or is a layer's transform or alpha;
`SupportDesignTest` runs it for 2.1 s with animations on and fails if the page itself is composed more than three
times.

### States (each has a render, section 5)

Loading (six panes with a quiet breathing bar where the price will be; no spinner) · ready · the store's sheet
open (the chosen pane keeps its gold edge, the others stand back and cannot be touched) · a payment waiting (a
calm notice over the amounts) · closed by the person (nothing) · failed (one line, in the text's own grey, not
red) · no store or no internet (a card: "Support needs the internet and Google Play. Everything else in Minhad
works without them.", Try again) · thank you.

---

## 4. Critique rounds on the renders

*(Filled in below as the renders were made and looked at.)*

---

## 5. Renders

All in `app/build/design/support/` (software renders by Robolectric: layout, type and colour; not photos of a
phone, and no judgment of how the motion feels in the hand).

*(List below.)*

---

## 6. Tests

*(Counts below, once run through Gradle.)*

---

## 7. Not tested, and left for others

*(Below.)*
