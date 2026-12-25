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
            show(PlaceText.of(near, lang) + PlaceText.comma(lang) + WorldStore.countryName(near.countryCode, lang))
        }
    }

    companion object {
        /** The map rests when nothing has moved for this long; a question waits [ASK_MS] more. */
        const val REST_MS = 250L
        const val ASK_MS = 400L
    }
}
