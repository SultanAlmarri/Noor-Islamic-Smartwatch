package com.noor.app.data

import com.noor.prayer.GeoPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * (0.34) The home screen's locate button (the owner, 6 December 2026: "a little small refresh location button on the
 * home screen near the location ... it will refresh the location to check your current location if you moved, and make
 * the calculations for that area").
 *
 * One touch: a FRESH position (never one the phone remembers from before: after a flight that would be the city left
 * behind), named as the automatic location is named (the phone's geocoder, else the offline gazetteer), saved, and the
 * automatic location turned on if a city had been chosen by hand ("use where I am now"). Everything that follows the
 * place follows by itself, as for any change of place: the times on every page, the alarms (re-armed), the
 * notification, the widgets and the watch (NoorApplication's followers of the settings, [WearSync]).
 *
 * One search at a time: a second touch while one runs does nothing. Never on the main thread (the caller's scope is
 * the app's, on [kotlinx.coroutines.Dispatchers.Default]). Nothing is saved unless a fresh position came: no fix, no
 * permission, location off, the place on show stays as it was.
 */
class Relocator(
    private val source: Source,
    private val settings: Settings,
    private val scope: CoroutineScope,
    /** True the first time the button finds a place (then false for ever): its first answer explains a little more. */
    private val firstUse: suspend () -> Boolean = { false },
    private val timeoutMs: Long = TIMEOUT_MS,
) {
    /** Where positions come from ([LocationRepository] on a phone; a stand-in in the tests). */
    interface Source {
        fun permitted(): Boolean
        /** Whether the phone's location is switched on at all (Settings → Location). */
        fun servicesOn(): Boolean
        /** A position taken now (within [timeoutMs]), never a remembered one; null when none came. */
        suspend fun freshFix(timeoutMs: Long): Fix?
        /** The position named, as the automatic location is named ([LocationRepository.describe]). */
        suspend fun describe(fix: Fix, previous: KnownLocation?): KnownLocation
    }

    /** What is read and written of the settings ([SettingsRepository] on a phone). */
    interface Settings {
        suspend fun current(): AppSettings
        /** Saves the position and makes the location automatic, in one write. */
        suspend fun saveAutomatic(l: KnownLocation)
    }

    data class Fix(val point: GeoPoint, val precise: Boolean, val atEpochMs: Long)

    sealed interface Outcome {
        /**
         * A fresh position, saved. [place] is the place as the home screen now shows it; [moved]: its name differs from the
         * one shown before; [switched]: a city chosen by hand was replaced by the automatic location.
         */
        data class Found(val place: ResolvedPlace, val moved: Boolean, val switched: Boolean) : Outcome
        /** No location permission (the screen asks for it, in context). */
        data object NoPermission : Outcome
        /** The phone's location is off. */
        data object ServicesOff : Outcome
        /** No fresh position within the time allowed (indoors, a basement): the place on show stays. */
        data object NoFix : Outcome
        /** The permission was refused just now: the place on show stays ([place]'s name, for the words). */
        data class Refused(val place: ResolvedPlace?) : Outcome
        /**
         * (0.35 bug hunt) The permission refused for good (Android no longer shows its dialog): it can only be allowed in
         * Android's page for the app. Said first in a line; the next touch opens that page (never at once, unasked).
         */
        data object Blocked : Outcome
    }

    /**
     * (0.35 bug hunt) Who asked: only that screen shows the answer. A search started from Settings' "Refresh location
     * now" was announced on Settings and again on the home screen, and used up the home button's first-time words.
     * PLACE: "Use my current location" on the location page, with a place chosen by hand (25 December 2026).
     */
    enum class Asker { HOME, SETTINGS, PLACE }

    /**
     * An answer to show once: [id] tells a new one from the last; [firstTime]: the button's first place found; [asker]:
     * the screen that asked, the only one that shows it.
     */
    data class Event(val id: Long, val outcome: Outcome, val firstTime: Boolean = false, val asker: Asker = Asker.HOME)

    private val busy = AtomicBoolean(false)
    private val ids = AtomicLong(0)
    private val _running = MutableStateFlow(false)
    private val _last = MutableStateFlow<Event?>(null)
    /** True while a search runs (the button turns). */
    val running: StateFlow<Boolean> = _running
    /** The last answer, for [EXPIRES_MS] after it came (then null, so a screen opened later does not show it again). */
    val last: StateFlow<Event?> = _last

    /**
     * Looks for where the phone is now. Returns the outcome, or null when a search was already running (the touch is
     * ignored) or a city was chosen by hand meanwhile ([find]). The answer is also posted to [last], but for
     * [Outcome.NoPermission], which has no words: the caller asks for the permission (once: an answer kept in [last]
     * would ask again each time the screen came back).
     */
    suspend fun run(asker: Asker = Asker.HOME): Outcome? {
        if (!busy.compareAndSet(false, true)) return null
        _running.value = true
        try {
            // (0.35 bug hunt) Naming the place or saving it can fail (the settings file): the answer is "not found", not a
            // closed app; the place on show stays. (25 December 2026: not saved is no answer of the button's: the settings
            // have said it, and [NotSaved] ends the search here.)
            val outcome = (try { find() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Outcome.NoFix })
                ?: return null
            // (The first-time words are the home button's: a search from Settings does not use them up.)
            if (outcome != Outcome.NoPermission) post(outcome, firstTime = asker == Asker.HOME && outcome is Outcome.Found && runCatching { firstUse() }.getOrDefault(false), asker = asker)
            return outcome
        } finally {
            _running.value = false
            busy.set(false)
        }
    }

    /** An answer the screen itself knows (the permission refused in Android's dialog). */
    fun post(outcome: Outcome, firstTime: Boolean = false, asker: Asker = Asker.HOME) {
        val e = Event(ids.incrementAndGet(), outcome, firstTime, asker)
        _last.value = e
        scope.launch {
            delay(EXPIRES_MS)
            _last.compareAndSet(e, null)
        }
    }

    /** Null when the person chose a city by hand while the search ran: their choice stays, and nothing is said. */
    private suspend fun find(): Outcome? {
        if (!source.permitted()) return Outcome.NoPermission
        if (!source.servicesOn()) return Outcome.ServicesOff
        val before = settings.current()
        val shown = PrayerProvider.place(before)
        val fix = runCatching { source.freshFix(timeoutMs) }.getOrNull() ?: return Outcome.NoFix
        val known = source.describe(fix, before.lastLocation)
        // (25 December 2026) The search takes up to fifteen seconds, and naming the place some more. A city chosen by hand
        // in that time was thrown away when the position came after all: the times and the alarms were again for the place
        // the person had just left. The later choice is the one that counts. (The city that was already chosen when the
        // button was touched gives way, as the button means it to.)
        val latest = settings.current()
        if (latest.locationMode == LocationMode.MANUAL && (before.locationMode != LocationMode.MANUAL ||
                latest.manualPlace?.point != before.manualPlace?.point || latest.manualCityId != before.manualCityId)) return null
        settings.saveAutomatic(known)
        val now = PrayerProvider.place(before.copy(locationMode = LocationMode.AUTO, lastLocation = known))!!
        return Outcome.Found(now, moved = shown == null || !samePlace(shown, now), switched = before.locationMode != LocationMode.AUTO)
    }

    companion object {
        /** How long a fresh position is waited for: the network answers in a second or two, GPS outdoors in a few. */
        const val TIMEOUT_MS = 15_000L
        /** How long an answer stays to be shown (a screen that comes back later does not show it again). */
        const val EXPIRES_MS = 20_000L

        /** The same place to the eye: the same name (either language) in the same country. */
        fun samePlace(a: ResolvedPlace, b: ResolvedPlace): Boolean =
            a.nameEn.equals(b.nameEn, ignoreCase = true) && (a.countryCode ?: "") == (b.countryCode ?: "")
    }
}
