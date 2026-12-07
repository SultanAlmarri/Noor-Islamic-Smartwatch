package com.noor.app.ui.watch.studio

import com.noor.app.data.WatchSetupState
import com.noor.prayer.face.FaceDesign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 0.35, the owner: "anytime I change the watch face in the editor, it would be a simple click and boom ... it would
 * update on my watch in real time. I don't want any hassle."
 *
 * While the editor is open and a watch in reach shows the Studio face, every change goes to the watch by itself: a short
 * moment ([quietMs]) after the last touch, the design in hand then, and only that one (a run of quick changes, a drag
 * through places, is one send of where it ended). One send at a time; a send under way is never cut off (the Data
 * Layer may already have it), and what changed meanwhile follows it.
 *
 * [pause] is the wait (the coroutine `delay`; the tests hold it in their hand).
 */
class LiveSender(
    private val scope: CoroutineScope,
    private val send: suspend (FaceDesign) -> Long?,
    private val sent: (FaceDesign, Long?) -> Unit,
    private val quietMs: Long = QUIET_MS,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    private val one = Mutex()
    private var waiting: Job? = null
    private var latest = 0
    private val _busy = MutableStateFlow(false)
    /** A change is waiting to go, or going. */
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun offer(d: FaceDesign) {
        waiting?.cancel()
        val n = ++latest
        _busy.value = true
        waiting = scope.launch {
            pause(quietMs)
            one.withLock {
                // (Not cancelled once begun: a newer change waits for it, then goes itself.)
                withContext(NonCancellable) {
                    val at = send(d)
                    sent(d, at)
                    if (n == latest) _busy.value = false
                }
            }
        }
    }

    /** The editor closes: what is still waiting is dropped (what is going goes). */
    fun stop() {
        waiting?.takeIf { it.isActive }?.cancel()
        _busy.value = false
    }

    companion object {
        /** After the last touch: long enough that a drag or a run of taps is one send, short enough to feel at once. */
        const val QUIET_MS = 400L
    }
}

/**
 * Whether changes go to the watch live: a watch in reach whose Minhad shows the Studio face now and reads this design's
 * format. (Not live, the editor is as before: "Show on my watch" sends, and makes the Studio face the watch's face.)
 */
fun liveOn(watches: WatchSetupState?, design: FaceDesign): Boolean {
    val w = watches ?: return false
    return w.connected.any { node ->
        val r = w.reports[node.id]
        r != null && r.studioSupported == true && r.studioActive == true && (r.studioLevel ?: 1) >= design.level
    }
}
