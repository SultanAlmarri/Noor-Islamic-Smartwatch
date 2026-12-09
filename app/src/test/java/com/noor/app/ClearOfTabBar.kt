package com.noor.app

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction

/**
 * (0.36, the Weather tab) A row scrolled into view, then clear of the floating tab bar, as a person scrolls a little
 * more before tapping a row the bar covers. performScrollTo brings a row only to the page's edge, and the pages run on
 * under the bar: the row's middle was under the bar and the touch went to the tab there. With four tabs the screen's
 * middle fell between two tabs' pills and the touch went through to the row by luck; with five it is the Qibla tab.
 */
internal fun SemanticsNodeInteraction.scrollClearOfTabBar(rule: ComposeTestRule): SemanticsNodeInteraction {
    performScrollTo(); rule.waitForIdle()
    val tabs = rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes()
    if (tabs.isEmpty()) return this
    // The bar's pill stands 5 dp above its tabs; keep 12 dp more free.
    val barTop = tabs.minOf { it.boundsInRoot.top } - 17f * rule.density.density
    val n = fetchSemanticsNode()
    val over = n.boundsInRoot.bottom - barTop
    if (over <= 0f) return this
    var p = n.parent
    while (p != null && SemanticsActions.ScrollBy !in p.config) p = p.parent
    val id = p?.id ?: return this
    rule.onNode(SemanticsMatcher("the scrolling page") { it.id == id }).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, over) }
    rule.waitForIdle()
    return this
}
