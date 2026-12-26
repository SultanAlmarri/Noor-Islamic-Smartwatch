package com.noor.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.noor.app.data.Writing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * (26 December 2026) A switch goes with the finger, and the writing follows. Until then it moved only when the choice had been
 * written to the phone's storage and read back, up to half a second after the touch on a busy phone; and a second touch in that
 * time sent the first one's choice again.
 *
 * [shown] is what the control shows: what the finger chose, from the touch until it is stored, and what is [stored] otherwise.
 * It goes back
 * - at once when the phone's storage does not take the choice (which [com.noor.app.data.NotSaved] says in one line), and
 * - when the choice is written and what is stored is still something else (the alarm deleted meanwhile).
 * A touch that writes nothing (a permission is asked first, a dialog opens, the last day of a week would go) moves nothing: the
 * control waits for the answer, and a choice still on its way stays as it is.
 *
 * Only the control itself goes by [shown]. Words, skies and all else that hangs on the choice go by what is stored: no page says
 * that an alert is set before it is.
 */
@Stable
class Choice<T> internal constructor(stored: T, private val change: (T) -> Unit) {
    internal var stored by mutableStateOf(stored)
    internal var taken by mutableStateOf<Taken<T>?>(null)
        private set

    val shown: T get() { val t = taken; return if (t != null) t.value else stored }

    /** The finger chose [value]. */
    fun take(value: T) {
        val writing = Writing.begunBy { change(value) }
        if (writing.isNotEmpty()) taken = Taken(value, writing)
    }

    internal suspend fun settle(t: Taken<T>) {
        if (t.writing.all { it.kept() }) {
            // (What is written is read back a moment later; and what a touch just before this one wrote may still be on its way.)
            delay(READ_BACK_MS)
            withTimeoutOrNull(LATE_MS) { snapshotFlow { stored }.first { it == t.value } }
        }
        if (taken === t) taken = null
    }

    internal class Taken<T>(val value: T, val writing: List<Writing>)

    internal companion object {
        const val READ_BACK_MS = 300L
        const val LATE_MS = 1_500L
    }
}

/** The [Choice] of a control that shows [stored] and tells [onChange] what was chosen. [of] names the control, where another may take its place. */
@Composable
fun <T> rememberChoice(stored: T, of: Any? = null, onChange: (T) -> Unit): Choice<T> {
    val change by rememberUpdatedState(onChange)
    val choice = remember(of) { Choice(stored) { change(it) } }
    choice.stored = stored
    choice.taken?.let { t -> LaunchedEffect(t) { choice.settle(t) } }
    return choice
}
