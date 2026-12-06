# Support Minhad: what you must set up yourself

Written 30 November 2026 for release 0.34. For the owner. No programming is needed for any step here.

Minhad 0.34 has a page, **Settings → Support Minhad**, where a person can give you money with one touch. The app's
side is finished. But the money has to travel through Google Play, and Google will only deal with **you**: your
identity, your bank account, your tax details. Nobody can do those steps for you, and until they are done the page
shows a calm line ("Support needs the internet and Google Play") instead of the amounts. Nothing else in the app
is affected.

Where this document says **(checked)**, the fact was read on Google's own help pages on 30 November 2026. Where it
says **(from memory)**, it could not be read there and you should trust what the Play Console shows you instead.
Google changes its screens; if a menu has a slightly different name, look for the nearest match.

---

## 1. How it works, in plain words

- The page shows six amounts. They are six small "products" you create once in the Play Console, from about US$2
  to about US$100. Google converts each price into every country's own money, so a person in Dubai sees dirhams
  and a person in Jakarta sees rupiah.
- A person touches an amount. **Google's own payment window** opens over Minhad. It already holds whatever they
  have in their Google account: a credit or debit card, Google Pay, PayPal (in countries where Google offers it),
  their phone bill (with some carriers), Google Play balance or a gift card. They confirm with a fingerprint or a
  touch. That is all. Minhad never sees a card number.
- Google takes its fee, and pays you the rest once a month.
- Each amount can be given again and again. Nothing in the app is unlocked by giving: everything stays free.

**Why not "any amount", and why not PayPal or a card form directly?** Google's rule for apps on Google Play is
that a payment taken inside an app goes through Google Play's own billing, and that an app "may not lead users to
a payment method other than Google Play's billing system", including by "in-app webviews, buttons, links"
(checked: Play Console Help, Payments policy, sections 2 and 4). Apps that linked to PayPal or similar pages for
tips have been removed from the store over the years (from memory). Google's billing sells fixed products, not free amounts, so the page
offers six well-spread amounts instead. This is also the easiest way for the person: nothing to type.

**Apple Pay and Samsung Pay** are not part of Google Play. Apple Pay will be the way on the iPhone version
(section 9). Samsung's own payment system belongs to the Galaxy Store (section 10).

---

## 2. What it costs you, and when you are paid

- **Google's fee: 15%** of each payment, on the first US$1,000,000 you earn in a year (30% above that, which is
  not a worry yet). To get the 15% rate you must **enrol** once: Play Console → *Associated developer accounts*
  page → create an "account group" (it can contain just your one account) → *Review and enroll* → accept the terms
  (checked). Until you enrol, Google may charge 30%.
  For buyers in the United States, the United Kingdom, the European Economic Area, Australia and Japan, Google
  introduced a new fee structure during 2026: for the first US$1,000,000 a year it is 10% plus a 5% billing fee,
  which is again 15% in total (checked on the "Service fees" page; it is worded there in a table that is not easy
  to read, so look at it yourself once).
- **Taxes.** In many countries Google itself adds and pays the sales tax or VAT on each purchase (from memory: this
  includes the UAE). What you owe on your own income is between you and your country's rules (section 8).
- **When:** Google pays once a month, **around the 15th, for the month before** (checked). So support given in
  January arrives in the middle of February.
- **How:** developers in the United Arab Emirates are paid by **wire transfer, in US dollars** (checked: the UAE is
  on Google's wire-transfer list, and its footnote says developers there "will be paid in USD or EUR"). A wire can
  take 5 to 7 working days to show in your account, and your bank may take its own fee and convert the dollars.
- **Minimum:** Google pays out by wire only once your balance has reached **US$100** (checked). Below that, the
  money waits and is added to the next month.
- **Refunds.** A buyer can cancel within two hours (checked), and can ask Google for a refund later. A refunded
  payment is taken back out of your balance. Minhad does nothing about refunds; you can see and issue them in
  Play Console → *Order management*.

A worked example: someone in Dubai gives AED 18.99 (about US$5). Google keeps about US$0.75. About US$4.25 is
added to your balance. When the balance passes US$100, it is wired to you on about the 15th of the next month.

---

## 3. Step by step: your Google Play developer account

You may already have done some of this for publishing Minhad itself (docs/RELEASE.md, Part 3). If so, skip those.

1. Go to **play.google.com/console** on a computer and sign in with the Google account you want to own Minhad.
2. Choose a **personal** account (unless you have a registered company; see section 8 first if you are unsure).
3. Pay the **one-time registration fee of US$25** (from memory: this has been the amount for many years; the
   screen shows the real figure).
4. **Verify your identity.** Google asks for your legal name, address, phone number and a photo of an
   identity document (passport or Emirates ID). This can take a few days.
5. New personal accounts must run a **closed test with real testers for 14 days** before an app can be published
   to everyone (docs/RELEASE.md explains this). It does not stop you from doing the steps below meanwhile.

---

## 4. Step by step: the payments profile (so Google can pay you)

This is the part that makes you a "merchant" in Google's words. Without it, no product can be created.

1. In Play Console, open **Setup → Payments profile** (it may also appear as a banner: "Set up a merchant
   account" or "Create payments profile").
2. Enter your **legal name and address exactly as on your bank account**. Mismatched names are the usual reason
   payouts are held.
3. **Add your bank account**: the account holder's name, your bank's name, the **IBAN** and the bank's **SWIFT/BIC**
   code. Your bank's app or a statement shows both. Use an account that can receive US-dollar wires (most UAE
   current accounts can; ask your bank if you are not sure, and ask what they charge to receive one).
4. Google may send a **small test deposit** and ask you to confirm its amount, to prove the account is yours.
5. Fill in the **tax information** Google asks for. It usually asks every developer outside the United States for
   a US tax form (W-8BEN for an individual) so that it knows you are not a US taxpayer; it is a short online form
   (from memory). Answer truthfully; if a question is unclear, ask an accountant rather than guess.
6. **Enrol in the 15% fee tier** (section 2).

---

## 5. Step by step: create the six products

The app looks for six products with **exactly these IDs**. An ID can never be changed or reused once created
(checked), so copy them exactly: small letters, underscores, no spaces.

Google only lets you create products once the app has a build uploaded that declares the billing permission
(checked: "you need to declare the com.android.vending.BILLING permission"). Minhad 0.34 declares it. So: first
upload a 0.34 build to the **internal testing** track (section 6, step 1), then come back here.

In Play Console: open Minhad → **Monetize with Play → Products → One-time products → Create product** (checked).
Do this six times:

| Product ID (exact) | Title (shown in Google's window) | Description | Price to enter |
|---|---|---|---|
| `support_tier_1` | Support Minhad | A one-time payment to support Minhad's development. Unlocks nothing. | US$1.99 |
| `support_tier_2` | Support Minhad | (the same) | US$4.99 |
| `support_tier_3` | Support Minhad | (the same) | US$9.99 |
| `support_tier_4` | Support Minhad | (the same) | US$19.99 |
| `support_tier_5` | Support Minhad | (the same) | US$49.99 |
| `support_tier_6` | Support Minhad | (the same) | US$99.99 |

For each one:

1. **Product ID**: from the table.
2. **Title** and **Description**: from the table. Add an **Arabic translation** ("Manage translations"): title
   «ادعم منهاد», description «دفعة واحدة لدعم تطوير منهاد. لا تفتح أي ميزة.» Do **not** write "donation",
   "charity", "sadaqah" or "zakat" anywhere: see section 8.
3. **Price**: enter the US-dollar price (or its dirham equivalent if the Console asks in your currency) and let
   Google **convert it for all countries**. You can then adjust any country by hand. Suggested for the UAE, to end
   in clean figures: AED 7.49, 18.99, 36.99, 74.99, 184.99, 369.99.
4. Leave **Multi-quantity** off.
5. If the Console asks for the kind of product or "purchase option": a plain **Buy** option (not a rental, not a
   pre-order), available in all the countries Minhad is offered in.
6. If it asks for a **tax category**: "Digital app sales" or the default for digital goods (from memory).
7. **Save**, then **Activate**. A product that is not active is not shown.

**One more thing to switch off: Google's own reminders.** Google Play has a feature called "Cart Abandonment
Reminder" which is **on by default**: if someone opens Google's payment window in your app and closes it without
paying, Google may later remind them in the Play Store to complete the purchase (checked: Play Console Help,
"Create an in-app product"). That is a nudge to pay, which is the one thing this feature promises never to do.
The same help page links a **form to opt your app out**: please submit it. (If it stays on, nothing breaks: Minhad
notices a payment completed that way and thanks the person the next time the Support page is opened.)

You do not have to create all six. The page shows whichever exist. But six give a person a comfortable choice,
and the second one (US$4.99) is the one the page quietly suggests with a gold edge.

You can change prices at any time in the Console. The app always shows what Google reports at that moment.

---

## 6. Step by step: try a real purchase without paying

1. **Upload a 0.34 build to the internal testing track**: Play Console → Minhad → *Test and release → Testing →
   Internal testing → Create new release*, upload the app bundle, save and roll out. (How the bundle is made and
   signed is in docs/RELEASE.md; a cloud session can prepare it for you.)
2. **Make yourself a licence tester**: Play Console → *Manage account → Play apps settings → Monetization settings
   → License testing* (checked; from the Console's first page it is under *Settings → License testing*). Add the
   Gmail address your phone uses. Your own publishing account is always a tester already (checked).
3. On the internal testing page, add the same address to the **testers list**, copy the **opt-in link**, open it
   on your phone, accept, and install Minhad **from the Play Store** through that link. This matters: a build
   installed by hand from GitHub is not known to Google, and its Support page shows the "needs Google Play" line.
4. Open Minhad → **Settings → Support Minhad**. Within a second or two the six prices appear.
5. Touch one. Google's window says it is a **test purchase** and offers test cards: choose **"Test card, always
   approves"**. You are not charged.
6. You should feel a tap and see the thank-you: the heart lights up, light goes out from it, and the page says
   "Thank you". Touch the same amount again: it must work again at once.
7. Try **"Test card, always declines"**: the page should say only "That did not go through. Please try again
   later." Try closing Google's window with the back gesture: the page should say nothing at all.
8. Try a **slow test card** ("Slow test card, approves after a few minutes"): the page shows "Your payment is
   being processed..." Leave the page; open it again a few minutes later: it thanks you then.
9. Turn on **aeroplane mode** and open the page: "Support needs the internet and Google Play", and a "Try again"
   button. Everything else in the app keeps working.

If the prices never appear on a build installed from the Play Store: check that the products are **Active**, that
the product IDs are exactly as above, and wait: new products can take a few hours to reach every phone (from
memory).

Please tell the next session what you saw in steps 4 to 9. None of this could be tried without your account: the
page was tested only against a stand-in store.

---

## 7. What the app does on its side

- **A row in Settings**, "Support Minhad", with a small heart, under "About Minhad". Always there (except on a
  phone that has no Google Play at all, such as a recent Huawei: there it could never work, so it is not shown).
- **One card, once.** After someone has had Minhad for at least 14 days and opened it on at least 10 different
  days, a small card appears at the top of Settings, under the place's card: "Minhad is free, with no ads. If it
  helps you, you can support its development." It has a cross to close it. Closed, followed or left for a week,
  it never comes back. It is never shown in the minutes around a prayer time, never during the welcome, and never
  to someone who has already given.
- **No pop-ups, no notifications, no reminders, no counters, no "others gave".** Ever.
- **The page**: Minhad's heart on the sky of the moment, "Minhad is free", one sentence, the six amounts, and a
  line of small print: "A one-time payment through Google Play. It unlocks nothing, and it is not a charitable
  donation."
- **What Minhad remembers**: only, on the phone itself, that support was given and how many times, plus what the
  card needs (how many days the app was opened, whether the card was closed). No names, no amounts, nothing sent
  to you or anyone by Minhad.
- **Start-up and battery**: Google's billing is not touched when Minhad starts. It is connected when the Support
  page opens and disconnected when it closes. The one exception: if someone began a payment that was still
  waiting (cash payments in some countries take days), Minhad quietly asks Google about it at the next start so
  that the payment is completed. Google returns the money of a purchase an app never confirms within three days.
- **The text of the page** is yours to change. The proposed words are in
  `app/src/main/res/values/strings_support.xml` (English) and `values-ar/strings_support.xml` (Arabic). Tell a
  session the words you want and it will change them.

---

## 8. Please check these two things yourself (they are yours to decide, not the app's)

**1. Receiving this money as a person living in the UAE.** Selling something through an app store and being paid
by Google is a commercial activity. Whether an individual in Dubai may do that on a personal account, or needs a
**freelance permit or a trade licence** (for example a free-zone freelance licence, or a Dubai Economy "e-trader"
licence) and whether **VAT registration** or **corporate tax** ever applies (they have thresholds), are questions
this document cannot answer and must not guess. Google will open a merchant account for an individual in the UAE
(checked: the UAE supports merchant registration), but Google allowing it is not the same as the UAE's rules
being met. Before the first payout, ask a licensed accountant or the licensing authority, and tell them exactly
this: "I publish a free app on Google Play. Users can make voluntary one-time payments to me through Google Play
in-app purchases. Google pays me monthly by wire in US dollars." If they say a licence is needed, the Play
developer account can be changed to, or re-created as, an organisation account under that licence.

**2. This is deliberately not worded as charity.** In the UAE, collecting donations is regulated: only licensed
charities and authorised bodies may raise funds, and asking the public for "donations" without a permit is an
offence (the Donations Regulation Law, Federal Decree-Law No. 3 of 2021; from memory, check its current text).
Google also treats real charitable donations differently: donations to registered tax-exempt charities are the
one kind of payment that must **not** use Google Play's billing (checked: Payments policy, section 3). So Minhad
never says "donate", "donation", "charity", "sadaqah" or "zakat" about this. It says what it is: **support for
the app's development, a voluntary payment to its maker, which unlocks nothing**. The page says in so many words
that it is not a charitable donation. Keep the same wording in the Play Console (product titles and
descriptions), in the store listing, and anywhere you mention it: "support Minhad", never "donate". Do not
promise that the money goes to any cause.

---

## 9. Later: the iPhone version

Apple's rule is the same in spirit: support given inside an iPhone app must use **Apple's in-app purchase**
(from memory: App Store Review Guideline 3.1.1, which allows "tips" to developers only this way). So on the
iPhone the same page will show the same six amounts as Apple "consumable" in-app purchases, and the person
confirms with **Apple Pay / Face ID** in Apple's own sheet. What you will need then:

- An **Apple Developer Program** membership: US$99 a year (from memory).
- In App Store Connect: the **Paid Apps agreement**, your bank account and tax forms, as with Google.
- Six consumable in-app purchases with the same six prices.
- **Apple's fee: 15%** if you enrol in the **App Store Small Business Program** (for developers earning under
  US$1,000,000 a year; you must apply), otherwise 30% (from memory).
- Apple pays monthly, about a month and a half after the month in which the money was given (from memory).

The app's design for this is ready for it: the page talks to "a store" through one small interface
(`SupportStore`), and Google Play is one implementation of it. An iPhone app is a separate program, so its own
version of that piece will be written with it.

---

## 10. The Galaxy Store, if you list Minhad there

Samsung's store has the same kind of rule with **Samsung's own billing** (Samsung In-App Purchase, which is where
Samsung Pay and Samsung account cards appear). A Galaxy Store build of Minhad would need that as a second
implementation of the same small interface, a Samsung seller account with its own bank and tax set-up, and the
six products created again in Samsung's Seller Portal (Samsung's fee: from memory, 30%, with lower rates on
application; check before deciding).

**Recommendation: Google Play first.** Every Samsung phone and Galaxy Watch already has Google Play, so a Samsung
user can install Minhad and support it there today. The Galaxy Store adds a second set of paperwork and a second
billing system for little extra reach. Come back to it once Minhad is established on Play.

Until then, a build of Minhad that is not installed from Google Play (a Galaxy Store build, a file from GitHub)
simply shows "Support needs the internet and Google Play" on the Support page, and never shows the card.

---

## 11. A short checklist

- [ ] Play developer account created, US$25 paid, identity verified
- [ ] Payments profile: legal name, address, bank account (IBAN, SWIFT), tax form
- [ ] Enrolled in the 15% service-fee tier
- [ ] Asked an accountant or the licensing authority about receiving this income in the UAE (section 8)
- [ ] A 0.34 build uploaded to internal testing
- [ ] Six products created with the exact IDs, Arabic translations added, all **Active**
- [ ] Opted out of Google's "Cart Abandonment Reminder" for Minhad (section 5)
- [ ] Yourself added as a licence tester and to the internal testers list; Minhad installed from the Play link
- [ ] Test purchase tried: approves, declines, slow, cancelled, aeroplane mode (section 6)
- [ ] The words on the page read and changed to your liking
- [ ] Privacy policy (docs/PRIVACY.md, "Supporting Minhad") read, and Play's **Data safety** form updated: the
      app now includes purchases; "Financial info → Purchase history" is collected by Google for the purchase
      itself (answer as the Console guides you; from memory)
- [ ] Store listing: Play shows "In-app purchases" on the listing automatically. A sentence such as "Free, with
      no ads and no subscriptions. You can support its development if you wish." keeps it honest.
