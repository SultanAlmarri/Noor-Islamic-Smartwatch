package com.noor.app.ui.location

import androidx.compose.runtime.snapshotFlow
import com.noor.app.data.WorldStore
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.Gazetteer
import com.noor.prayer.geo.PlaceScript
import com.noor.prayer.geo.WorldPlaces
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/**
 * (Journeys, 25 December 2026) The line on the place map's card: the place under the pin and its country, in [lang] and in one
 * script (docs/LOCATION.md; it was "Dubai International Financial Centre، الإمارات العربية المتحدة"). The app's own list comes
 * first. Where the list has no name of the place in the app's script, the phone's place-name service is [ask]ed for it: once
 * each time the map comes to rest, never while it moves, and not again at the same spot. Without an answer in that script the
 * whole line is in English.
 */
internal class PinName(
    private val lang: Lang,
    private val nearest: (GeoPoint, Double) -> WorldPlaces.Place?,
    private val work: CoroutineDispatcher = Dispatchers.Default,
    private val ask: suspend (GeoPoint) -> String?,
) {
    /** The last answer, in whatever script it came, and where it was asked. */
    private var told: Pair<GeoPoint, String>? = null

    /** Hands [show] the line each time [state]'s map rests (null: nothing known near the pin). */
    suspend fun follow(state: MapState, show: (String?) -> Unit) {
        snapshotFlow { listOf(state.x, state.y, state.zoom, state.moving) }.distinctUntilChanged().collectLatest {
            delay(REST_MS)
            val p = state.center
            val near = withContext(work) { nearest(p, if (state.zoom > 11) 8.0 else 40.0) }
            if (near == null) { show(null); return@collectLatest }
            val own = PlaceText.of(near, lang).takeIf { PlaceScript.fits(it, lang) }
            if (own != null) { show(line(own, near)); return@collectLatest }
            val known = told?.takeIf { Gazetteer.distanceKm(it.first, p) < SAME_KM }
            show(line(known?.second, near))
            if (known != null || state.moving) return@collectLatest
            delay(ASK_MS)
            told = ask(p)?.let { p to it } ?: return@collectLatest
            show(line(told?.second, near))
        }
    }

    /** [name] with the country in the app's language, if it is in its script; else both in English. */
    private fun line(name: String?, near: WorldPlaces.Place): String {
        val l = if (PlaceScript.fits(name, lang)) lang else Langs.EN
        return (if (l == lang && name != null) name else PlaceText.of(near, Langs.EN)) + PlaceText.comma(l) + WorldStore.countryName(near.countryCode, l)
    }

    companion object {
        /** The map rests when nothing has moved for this long; a question waits [ASK_MS] more. */
        const val REST_MS = 250L
        const val ASK_MS = 400L
        /** Within 30 m it is the same spot. */
        private const val SAME_KM = 0.03
    }
}
