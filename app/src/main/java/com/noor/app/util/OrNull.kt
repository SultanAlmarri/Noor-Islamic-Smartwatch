package com.noor.app.util

import kotlin.coroutines.cancellation.CancellationException

/**
 * The answer of [block], or null where it fails. For what a screen works out beside itself and begins again when what
 * it depends on changes: unlike `runCatching { }.getOrNull()`, a calculation given up meanwhile stays given up. That
 * one took the giving up for a failure too, went on, and wrote its "nothing known" over the newer calculation's answer
 * (25 December 2026: a place search given up for the next one emptied the list and said that nothing was found).
 */
internal inline fun <T> orNull(block: () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Throwable) {
    null
}
