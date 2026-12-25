package com.noor.app.data

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.datastore.preferences.preferencesDataStoreFile
import com.noor.alerts.AlertHost
import com.noor.alerts.AlertScheduler
import com.noor.prayer.AsrSchool
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Places
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.authority.Authorities
import com.noor.shared.geo.OfficialTimetables
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.util.TimeZone
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** A phone that rings by its own settings, with nothing else of the app running. */
class CopyPhone : Application(), AlertHost {
    lateinit var settings: SettingsRepository
    val tables by lazy { OfficialTimetables(this) }
    override val alertDevice = AlertDevice.PHONE
    override val notificationIcon = com.noor.app.R.drawable.ic_notification
    override val ringsAlarms: Boolean get() = true
    override suspend fun alertConfig(): WatchConfig? = DailyConfig.get(settings.current(), tables)
    override fun launchIntent(context: Context) = Intent()
}

/**
 * (25 December 2026) The phone's settings file is damaged on the disk: everything comes back from its exact copy
 * ([SettingsCopy]), the place, the method and whether it was chosen, the same times to the second, and every alarm. Until
 * 0.37 an empty file took its place, and all alarms were taken away.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = CopyPhone::class)
class DamagedPhoneSettingsTest {
    private val app get() = RuntimeEnvironment.getApplication() as CopyPhone
    private val settings get() = app.settings
    private val own get() = app.preferencesDataStoreFile("noor_settings")
    private val copy get() = SettingsCopy.file(app)
    private val zoneBefore: TimeZone = TimeZone.getDefault()

    private val holder get() = Class.forName("com.noor.app.data.SettingsRepositoryKt").getDeclaredField("dataStore${'$'}delegate").apply { isAccessible = true }.get(null)!!
    private fun Any.part(name: String) = javaClass.getDeclaredField(name).apply { isAccessible = true }

    private fun begin() { app.settings = SettingsRepository(app) }

    /** As when Android ends the app: nothing of it is left but its files and what Android's alarm service holds. */
    private fun end() {
        val instance = holder.part("INSTANCE"); val store = instance.get(holder) ?: return
        val inner = store.part("delegate").get(store)!!
        runBlocking { (inner.part("scope").get(inner) as CoroutineScope).coroutineContext.job.cancelAndJoin() }
        instance.set(holder, null)
    }

    @Before fun start() {
        // (Another test's store, of files that are no longer there.)
        holder.part("INSTANCE").set(holder, null)
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Dubai"))
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        begin()
    }

    @After fun over() { SettingsCopy.whileWriting = {}; end(); TimeZone.setDefault(zoneBefore) }

    private fun damage() { assertTrue("the settings' file", own.length() > 0); own.writeBytes(ByteArray(300) { -1 }) }

    private fun alarms(): List<Long> = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms.map { it.triggerAtTime }.sorted()

    /** Seventy days of times from a day with an official table in Dubai to days it has none for: whether published, and each moment. */
    private fun times(s: AppSettings): List<Pair<Boolean, List<Instant?>>> {
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
        return (0L..69L).map { d ->
            PrayerProvider.resolve(LocalDate.of(2026, 11, 1).plusDays(d), place, profile, s, app.tables).let { r -> r.official to Prayer.entries.map { r.day.instant(it) } }
        }
    }

    private val barsha = KnownLocation(GeoPoint(25.0985, 55.2050, 12.0), "Asia/Dubai", "Al Barsha", "AE", "AE-DU", 1_798_000_000_000L, "البرشاء",
        "Dubai", "دبي", precise = true, names = mapOf("ur" to PlaceName("البرشا", "دبئی")))
    private val istanbul = KnownLocation(GeoPoint(41.0082, 28.9784, 30.0), "Europe/Istanbul", "Istanbul", "TR", null, 1_798_100_000_000L, "إسطنبول")
    private val flight = PrayerAlarm(id = 1, prayer = Prayer.FAJR, minutes = 95, after = false, label = "Flight رحلة", skipDate = LocalDate.now().plusDays(1))

    /** Set up with [fill], armed and copied; then the file is damaged and the app starts again. What it had before. */
    private fun comesBack(harm: () -> Unit = { damage() }, fill: suspend SettingsRepository.() -> Unit): AppSettings = runBlocking {
        settings.setOnboardingDone()
        settings.updateAlerts { a -> Prayer.entries.fold(a.copy(enabled = true)) { x, p -> x.with(p, x.alert(p).copy(enabled = p != Prayer.SHURUQ, maxSeconds = 60)) }.withAlarm(flight) }
        settings.setLanguage(Language.ARABIC); settings.setTheme(ThemeMode.DARK); settings.setTimeFormat(TimeFormat.H24)
        settings.fill()
        assertTrue("armed", AlertScheduler.reschedule(app).count > 0)
        val armed = alarms(); val before = settings.current(); val times = times(before)
        assertTrue("alarms: $armed", armed.size > 5)
        settings.copyNow()

        end(); harm(); begin()
        AlertScheduler.reschedule(app)
        assertEquals("the alarms after the damage", armed, alarms())
        val after = settings.current()
        assertEquals("every setting", before, after)
        assertEquals("the times, to the second", times, times(after))
        before
    }

    @Test fun dubaiByPositionWithItsOfficialTable() {
        val s = comesBack { saveLocation(barsha, automatic = true) }
        assertNull("automatic", s.profileId)
        val t = times(s)
        assertTrue("days of the official table and days without", t.any { it.first } && t.any { !it.first })
    }

    /** The nearest city of Minhad's list is Sharjah's there; that it is Dubai stands only in the settings. */
    @Test fun atDubaisBorderItsAuthorityStays() {
        val muhaisnah = barsha.copy(point = GeoPoint(25.2800, 55.4150, 10.0), placeName = "Muhaisnah", placeNameAr = "محيصنة", names = emptyMap())
        assertNotEquals("(what this test stands on)", "AE-DU", Places.nearest(muhaisnah.point).region)
        val s = comesBack { saveLocation(muhaisnah, automatic = true) }
        assertEquals(Authorities.forPlace("AE", "AE-DU").profile.id, PrayerProvider.profile(s, PrayerProvider.place(s)!!).id)
    }

    @Test fun aPlaceAndAMethodChosenByHandWithMinutesMoved() {
        comesBack {
            setManualPlace(istanbul); setProfile("mwl"); setAsrSchool(AsrSchool.HANAFI); setHijriAdjust(-1)
            setOffset(Prayer.FAJR, -3); setOffset(Prayer.ISHA, 7)
        }
    }

    @Test fun farNorth() {
        comesBack {
            setManualPlace(istanbul.copy(point = GeoPoint(64.1466, -21.9426, 20.0), zoneId = "Atlantic/Reykjavik", placeName = "Reykjavik", countryCode = "IS", placeNameAr = "ريكيافيك"))
            setHighLatitudeRule(HighLatitudeRule.ONE_SEVENTH)
        }
    }

    @Test fun aCityOfTheListChosenByHand() { comesBack { setManualCity("auh") } }

    /** As a disk's own repair may leave it: read as empty settings, without an error. */
    @Test fun aFileOfNoBytesIsADamagedOne() { comesBack(harm = { own.writeBytes(ByteArray(0)) }) { saveLocation(barsha, automatic = true) } }

    @Test fun automaticIsStillAutomaticAtTheNextJourney() {
        comesBack { saveLocation(barsha, automatic = true) }
        runBlocking { settings.saveLocation(istanbul, automatic = true) }
        val s = runBlocking { settings.current() }
        assertEquals(Authorities.forPlace("TR", null).profile.id, PrayerProvider.profile(s, PrayerProvider.place(s)!!).id)
    }

    /** The same method as the automatic one, but chosen: today's times are the same, those of the next journey are not. */
    @Test fun aMethodChosenByHandIsStillChosenAtTheNextJourney() {
        val dubais = Authorities.forPlace("AE", "AE-DU").profile.id
        comesBack { saveLocation(barsha, automatic = true); setProfile(dubais) }
        runBlocking { settings.saveLocation(istanbul, automatic = true) }
        val s = runBlocking { settings.current() }
        assertEquals(dubais, PrayerProvider.profile(s, PrayerProvider.place(s)!!).id)
    }

    @Test fun withoutACopyTheyBeginAnew() = runBlocking {
        settings.setOnboardingDone(); settings.saveLocation(barsha, automatic = true)
        end(); damage(); begin()
        assertEquals(AppSettings(), settings.current())
    }

    private suspend fun aGoodCopy(): ByteArray {
        settings.setOnboardingDone(); settings.saveLocation(barsha, automatic = true); settings.updateAlerts { it.copy(enabled = true).withAlarm(flight) }
        settings.copyNow()
        assertNotNull(SettingsCopy.read(app))
        return copy.readBytes()
    }

    @Test fun aCopyCutOrChangedAnywhereIsNoCopy() = runBlocking {
        val good = aGoodCopy()
        for (n in good.indices) { copy.writeBytes(good.copyOf(n)); assertNull("cut after $n of ${good.size}", SettingsCopy.read(app)) }
        for (i in good.indices) { copy.writeBytes(good.copyOf().also { it[i] = (it[i] + 1).toByte() }); assertNull("changed at $i", SettingsCopy.read(app)) }
        copy.writeBytes(good + 0); assertNull("longer", SettingsCopy.read(app))
        // And both damaged: as without a copy.
        end(); damage(); begin()
        assertEquals(AppSettings(), settings.current())
    }

    @Test fun nothingButSettingsReadWholeTakesAGoodCopysPlace() = runBlocking {
        val good = aGoodCopy()
        // The first day again: no file, the welcome not done.
        end(); own.delete(); begin()
        settings.copyNow(); assertArrayEquals("no settings", good, copy.readBytes())
        settings.setTheme(ThemeMode.DARK); settings.copyNow(); assertArrayEquals("not set up", good, copy.readBytes())
        // Settings that cannot be read (a folder in the file's place).
        end(); own.delete(); own.mkdirs(); File(own, "x").writeText("x"); begin()
        settings.copyNow(); assertArrayEquals("not readable", good, copy.readBytes())
        own.deleteRecursively(); Unit
    }

    @Test fun whatIsDeletedLeavesTheCopyWithTheSameChange() = runBlocking {
        fun holds(word: String) = String(copy.readBytes(), Charsets.ISO_8859_1).contains(String(word.toByteArray(), Charsets.ISO_8859_1))
        aGoodCopy()
        assertTrue(holds("Flight") && holds("Al Barsha"))
        settings.updateAlerts { it.withoutAlarm(flight.id) }; settings.saveLocation(istanbul, automatic = true); settings.copyNow()
        assertFalse("the alarm", holds("Flight")); assertFalse("the place", holds("Al Barsha")); assertTrue(holds("Istanbul"))
        assertEquals("nothing else is left beside it", listOf(copy.name), copy.parentFile!!.list()!!.filter { it.startsWith("noor_settings") })
        assertEquals("not in Android's backup", app.noBackupFilesDir, copy.parentFile)
    }

    /**
     * An empty set of preferences is written as a file of no bytes, which counts as damaged. Once Minhad is set up its settings
     * are never empty on purpose: each way they have of taking something away leaves the rest, and what was taken away does
     * not come back from a copy that has not followed yet.
     */
    @Test fun whatIsTakenAwayOnPurposeStaysAway() = runBlocking {
        settings.setOnboardingDone(); settings.setManualPlace(istanbul); settings.setProfile("mwl"); settings.setAsrSchool(AsrSchool.HANAFI); settings.setOffset(Prayer.FAJR, 3)
        settings.copyNow(); val old = copy.readBytes()
        settings.setProfile(null); settings.setAsrSchool(null); settings.resetOffsets(); settings.setManualCity("auh")
        settings.saveLocation(istanbul.copy(placeName = null, countryCode = null, regionCode = null))
        val left = settings.current()
        assertNull(left.profileId); assertNull(left.asrSchool); assertNull(left.manualPlace); assertTrue(left.offsets.isEmpty())
        end(); assertTrue("never a file of no bytes", own.length() > 0); begin()
        assertEquals("as the person left them", left, settings.current())
        assertArrayEquals("(the copy had not followed)", old, copy.readBytes())
    }

    @Test fun anEmptyFirstDayStaysTheFirstDay() = runBlocking {
        // The first change only takes away what was never there.
        settings.resetOffsets(); settings.setProfile(null)
        end(); begin(); assertEquals(AppSettings(), settings.current())
        // Damaged, and never set up: a file of no bytes is left, and is the first day at every start.
        settings.setTheme(ThemeMode.DARK); end(); damage(); begin(); assertEquals(AppSettings(), settings.current())
        end(); assertEquals(0L, own.length()); begin(); assertEquals(AppSettings(), settings.current())
        settings.setTheme(ThemeMode.DARK); end(); begin(); assertEquals("and goes on from there", ThemeMode.DARK, settings.current().theme)
        assertFalse(copy.exists())
    }

    @Test fun settingsRestoredFromABackupWinOverAnOldCopy() = runBlocking {
        settings.setOnboardingDone(); settings.saveLocation(istanbul, automatic = true); end()
        val backup = own.readBytes(); begin()
        settings.saveLocation(barsha, automatic = true); settings.copyNow(); end()
        own.writeBytes(backup); begin()
        assertEquals("Istanbul", settings.current().lastLocation?.placeName)
        settings.copyNow(); end(); damage(); begin()
        assertEquals("and the copy follows them", "Istanbul", settings.current().lastLocation?.placeName)
    }

    @Test fun theTwoFilesAreNeverWrittenInTheSameMoment() = runBlocking {
        settings.setOnboardingDone()
        val writing = CountDownLatch(1); val goOn = CountDownLatch(1)
        SettingsCopy.whileWriting = { if (it == copy) { writing.countDown(); goOn.await(30, TimeUnit.SECONDS) } }
        val copying = launch(Dispatchers.IO) { settings.copyNow() }
        assertTrue(withContext(Dispatchers.IO) { writing.await(30, TimeUnit.SECONDS) })
        val before = own.readBytes()
        val change = launch(Dispatchers.IO) { settings.setHijriAdjust(2) }
        delay(700)
        assertArrayEquals("the settings wait for their copy", before, own.readBytes())
        assertFalse(change.isCompleted)
        goOn.countDown(); copying.join(); change.join()
        assertEquals("and are written then", 2, settings.current().hijriAdjust)
    }

    @Test fun tenQuickChangesAreOneCopyAndNoChangeIsNone() = runBlocking {
        settings.setOnboardingDone()
        val copies = AtomicInteger(); SettingsCopy.whileWriting = { if (it == copy) copies.incrementAndGet() }
        val following = launch(Dispatchers.IO) { settings.keepCopy(1_500) }
        repeat(10) { settings.setHijriAdjust(it % 3 - 1) }
        var waited = 0; while (copies.get() == 0 && waited++ < 200) delay(100)
        delay(2_500)
        assertEquals("ten changes", 1, copies.get())
        settings.setHijriAdjust(-1); delay(2_500)
        assertEquals("the same value again", 1, copies.get())
        following.cancelAndJoin()
        end(); damage(); begin()
        assertEquals("the last of the ten", -1, settings.current().hijriAdjust)
    }
}
