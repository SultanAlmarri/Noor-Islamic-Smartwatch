package com.noor.wear.data

import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import java.io.IOException

/**
 * What is stored on the watch, asked for again when the disk does not give it (an IOException, which would end the flow and,
 * not caught, the app): after 1, 2, 4 ... and then every 64 seconds, as long as somebody listens. [meanwhile] is what stands
 * in, once, unless something had been read already.
 */
internal fun <T> Flow<T>.readAgain(meanwhile: suspend FlowCollector<T>.() -> Unit = {}): Flow<T> {
    val source = this
    return flow {
        var had = false
        emitAll(source.onEach { had = true }.retryWhen { e, attempt ->
            if (e !is IOException) return@retryWhen false
            Log.w("NoorStore", "could not be read", e)
            if (!had && attempt == 0L) meanwhile()
            delay(1_000L shl attempt.coerceAtMost(6).toInt())
            true
        })
    }
}
