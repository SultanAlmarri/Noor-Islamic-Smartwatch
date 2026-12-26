package com.noor.app

import com.noor.app.widget.Widgets
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.withTimeout

/**
 * (26 December 2026) From here on only the test updates the widgets and the countdown notification: the app's own followers of the
 * settings end, and what they had begun is done. The tests used to wait a second and a half for them instead; on a busy machine
 * they came later, between two steps of the test (StatusCutShortTest in run 51898180515).
 */
internal suspend fun NoorApplication.onlyTheTestFromHere() {
    withTimeout(20_000) { container.scope.coroutineContext.job.children.forEach { it.cancelAndJoin() } }
    Widgets.quiet()
}
