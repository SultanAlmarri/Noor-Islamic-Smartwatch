package com.noor.app.ui.support

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.support.FakeSupportStore
import com.noor.app.support.PlaySupportStore
import com.noor.app.support.StoreAnswer
import com.noor.app.support.StorePurchase
import com.noor.app.support.Support
import com.noor.app.support.SupportAsk
import com.noor.app.support.SupportRecord
import com.noor.app.support.SupportSettler
import com.noor.prayer.Prayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * (0.34) Support as the rest of the app meets it, with the app's own storage: the row in Settings (and none on a phone
 * with no store), the one card under the place's card (there after real use, not round a prayer, gone for good when
 * closed or followed), the day counted once at the app's start with no store touched, an unfinished payment settled at
 * the next start, and the real page on a fake store from a touch to the thanks. Also: Google's billing library on a
 * phone with no Play Store (Robolectric's Android has none) answers calmly and breaks nothing.
 * One test method (DataStore allows one instance per process). Pictures in build/design/support. No phone was used.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1500dp-xhdpi")
class SupportInSettingsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun idle() { for (i in 0 until 6) { shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(15) } }
    private fun until(what: String, ok: () -> Boolean) {
        for (i in 0 until 700) { if (ok()) return; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); Thread.sleep(10) }
        throw AssertionError("never: $what")
    }
    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun says(description: String) = rule.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()

    @Test fun supportInTheApp() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        runBlocking { repo.setManualCity("dxb"); repo.setOnboardingDone() }
        val s = runBlocking { repo.current() }
        val book = Support.book(app)
        fun record() = runBlocking { book.read() }
        fun set(r: SupportRecord) { runBlocking { Support.recordNow = book.update { r } } }
        val r = SupportRender(rule)
        var opened: String? = null
        r.start()
        val settings: @androidx.compose.runtime.Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit =
            { pad -> com.noor.app.ui.settings.SettingsScreen(pad, {}, onOpenRoute = { opened = it }) }

        // ---- 1. A phone with no Play Store (this one). Google's library answers "no", calmly; Settings has no row.
        Support.forget()
        assertFalse(Support.storeOnPhone(app)); assertFalse(Support.fromStore(app))
        val real = PlaySupportStore(app)
        val asked = CoroutineScope(Dispatchers.Main).async { real.products() }
        until("Google's library answers on a phone with no store") { asked.isCompleted }
        @Suppress("OPT_IN_USAGE") val answer = asked.getCompleted()
        assertTrue("on a phone with no Play Store the store must say no, said $answer", answer is StoreAnswer.No)
        real.close(); real.close()
        r.open(settings); r.save("settings_no_store_en")
        assertTrue(shows("About Minhad")); assertFalse("no Support row where there is no store", shows("Support Minhad"))
        // And no card, whatever the record says.
        Support.installedProbe = { System.currentTimeMillis() - 40L * 86_400_000L }
        set(SupportRecord(daysOpened = 30))
        r.open(settings)
        assertFalse(shows("Minhad is free"))

        // ---- 2. A phone with the Play Store, the app installed by hand (the owner's test builds): the row, no card.
        Support.forget(); Support.storeProbe = { true }; Support.installerProbe = { null }
        set(SupportRecord(daysOpened = 30))
        r.open(settings); r.save("settings_row_en")
        assertTrue(shows("Support Minhad")); assertFalse(shows("Minhad is free"))
        rule.onAllNodes(hasText("Support Minhad")).onFirst().performClick(); idle()
        assertEquals("the row opens the Support page", "settings/support", opened); opened = null
        r.arabic = true; r.open(settings); r.save("settings_row_ar"); assertTrue(shows("ادعم منهاد")); r.arabic = false
        // Search finds it by the words people use.
        // (The row's keywords: "donate", "tip".)

        // ---- 3. Installed from the store. Too new, or opened on too few days: no card. After real use: the card.
        Support.installerProbe = { "com.android.vending" }
        // A quiet moment: an hour after today's Dhuhr in Dubai (Asr is hours away).
        val place = PrayerProvider.place(s)!!
        val today = LocalDate.now(place.zone)
        val dhuhr = PrayerProvider.resolve(today, place, PrayerProvider.profile(s, place), s, app.container.timetables).day.minutes[Prayer.DHUHR]!!
        val atDhuhr: Instant = today.atStartOfDay(place.zone).plusMinutes(dhuhr.toLong()).toInstant()
        val quiet = atDhuhr.plusSeconds(3600)
        Support.now = { quiet }
        assertEquals(60, Support.minutesFromPrayer(s, app.container.timetables, quiet))
        assertEquals(0, Support.minutesFromPrayer(s, app.container.timetables, atDhuhr))
        assertEquals(3, Support.minutesFromPrayer(s, app.container.timetables, atDhuhr.minusSeconds(180)))

        Support.installedProbe = { System.currentTimeMillis() - 5L * 86_400_000L }
        set(SupportRecord(daysOpened = 30)); r.open(settings); assertFalse("installed five days ago", shows("Minhad is free"))
        Support.installedProbe = { System.currentTimeMillis() - 40L * 86_400_000L }
        set(SupportRecord(daysOpened = 4)); r.open(settings); assertFalse("opened on four days", shows("Minhad is free"))
        // Round a prayer: not now.
        set(SupportRecord(daysOpened = 12))
        Support.now = { atDhuhr.plusSeconds(120) }; r.open(settings); assertFalse("two minutes after Dhuhr", shows("Minhad is free"))
        Support.now = { atDhuhr.minusSeconds(60) }; r.open(settings); assertFalse("a minute before Dhuhr", shows("Minhad is free"))
        assertEquals("it was never on show", 0L, record().cardShownDay)
        // Before the record has been read (the first seconds after a start): not this time.
        Support.now = { quiet }
        Support.recordNow = null; r.open(settings); assertFalse(shows("Minhad is free"))

        // After real use, at a quiet moment: there, from the first frame, under the place's card.
        set(SupportRecord(daysOpened = 12))
        r.open(settings); r.save("settings_card_en"); r.checkLanguage("settings_card_en")
        assertTrue(shows("Minhad is free, with no ads")); assertTrue(shows("If it helps you, you can support its development."))
        until("the card's first day is written down") { record().cardShownDay != 0L }
        assertEquals(Support.today(), record().cardShownDay)
        r.arabic = true; r.open(settings); r.save("settings_card_ar"); r.checkLanguage("settings_card_ar"); assertTrue(shows("منهاد مجاني وبلا إعلانات")); r.arabic = false
        r.theme = ThemeMode.LIGHT; r.sun = 45.0 to false; r.open(settings); r.save("settings_card_day_en"); r.theme = ThemeMode.DARK; r.sun = 38.0 to true
        r.fontScale = 2f; r.open(settings); r.save("settings_card_200_en"); r.fontScale = 1f
        r.sun = -30.0 to true; r.open(settings); r.save("settings_card_night_en"); r.sun = 38.0 to true
        // Still there within its week; gone when its days are up, for good.
        val first = record().cardShownDay
        Support.today = { first + SupportAsk.CARD_DAYS }; r.open(settings); assertTrue(shows("Minhad is free, with no ads"))
        Support.today = { first + SupportAsk.CARD_DAYS + 1 }; r.open(settings); assertFalse(shows("Minhad is free, with no ads"))
        Support.today = { first + 1 }

        // Closed with its cross: it folds away, and never returns.
        r.open(settings); assertTrue(shows("Minhad is free, with no ads"))
        rule.onAllNodes(hasContentDescription("Not now")).onFirst().performClick(); idle()
        assertFalse("closed", shows("Minhad is free, with no ads"))
        until("closing is written down") { record().cardClosed }
        r.open(settings); assertFalse("it never returns", shows("Minhad is free, with no ads"))
        Support.today = { first + 400 }; r.open(settings); assertFalse("not a year later either", shows("Minhad is free, with no ads"))
        Support.today = { first + 1 }
        assertEquals(null, opened)

        // Followed: the Support page opens, and the card has done its work.
        set(SupportRecord(daysOpened = 12))
        r.open(settings)
        rule.onAllNodes(hasText("Minhad is free, with no ads")).onFirst().performClick(); idle()
        assertEquals("settings/support", opened); opened = null
        until("following is written down") { record().cardClosed }
        // Someone who has given is never shown it.
        set(SupportRecord(daysOpened = 40, tips = 1)); r.open(settings); assertFalse(shows("Minhad is free, with no ads"))
        assertTrue("the row stays", shows("Support Minhad"))

        // ---- 4. The app's start: the day is counted once, and no store is touched.
        val fake = FakeSupportStore()
        var stores = 0
        Support.storeFor = { stores++; fake }
        Support.startDelayMs = 0L
        set(SupportRecord())
        Support.forget(); Support.storeProbe = { true }
        Support.today = { 21_000L }
        Support.appOpened(app); Support.appOpened(app)
        until("the day is counted") { record().daysOpened == 1 }
        Support.appOpened(app)
        Support.today = { 21_001L }; Support.appOpened(app)
        until("the next day is counted") { record().daysOpened == 2 }
        assertEquals(21_001L, record().lastOpenedDay)
        assertEquals("no store is touched at the app's start", 0, stores); assertEquals(0, fake.asked)

        // ...unless a payment was left unfinished: then it is finished, quietly, and the store let go.
        fake.held += StorePurchase("left-1", listOf("support_tier_3"), paid = true)
        runBlocking { book.update { it.copy(unsettled = true) } }
        Support.today = { 21_002L }; Support.appOpened(app)
        until("the unfinished payment is finished") { record().tips == 1 }
        until("the store is let go") { fake.closed }
        assertEquals(listOf("left-1"), fake.finished)
        assertTrue("its thanks are owed to the page", record().thanksOwed); assertFalse(record().unsettled)
        assertEquals(1, stores)
        // Nothing unfinished: asking again touches nothing.
        runBlocking { SupportSettler.run(app) }
        assertEquals(1, stores)
        // For a week after the store's sheet was opened and closed, a start asks the store once (a purchase left there
        // can be completed from the Play Store); after the week, never.
        runBlocking { book.update { it.copy(watchUntilDay = 21_005L) } }
        Support.today = { 21_003L }; Support.appOpened(app)
        until("the store is asked within the week") { stores == 2 }
        until("the day is counted") { record().lastOpenedDay == 21_003L }
        Support.today = { 21_006L }; Support.appOpened(app)
        until("the day is counted") { record().lastOpenedDay == 21_006L }
        Thread.sleep(200); idle()
        assertEquals("after the week the store is left alone", 2, stores)

        // ---- 5. The real page on the fake store: the thanks it owes, then a touch, the store's sheet, the thanks.
        val store = FakeSupportStore()
        Support.storeFor = { store }
        r.open { pad -> SupportScreen(pad, {}) }
        until("the amounts are on the page") { says("Give AED 18.99") }
        until("the thanks owed are said") { shows("Thank you") }
        assertFalse(record().thanksOwed); assertTrue(record().pageOpened)
        rule.onAllNodes(hasContentDescription("Give AED 18.99")).onFirst().performClick()
        until("the store's sheet is asked for") { store.bought == listOf("support_tier_2") }
        store.pays("support_tier_2", "paid-1")
        until("the payment is counted") { record().tips == 2 }
        assertEquals(listOf("paid-1"), store.finished)
        idle(); r.save("page_real_after_paying_en")
        assertTrue(shows("Thank you")); assertTrue(shows("Give again"))

        assertTrue("Text in the wrong language:\n" + r.problems.joinToString("\n"), r.problems.isEmpty())
    }
}
