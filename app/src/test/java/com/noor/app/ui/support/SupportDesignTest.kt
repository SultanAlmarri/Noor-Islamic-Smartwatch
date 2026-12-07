package com.noor.app.ui.support

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.support.FakeSupportStore
import com.noor.app.support.SupportProduct
import com.noor.app.support.SupportUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.34) The Support page in every state, drawn (build/design/support) and checked: the amounts loading, ready (English,
 * Arabic, both sets of digits, day and night, large text), the store's sheet open, a payment waiting, a failed try, no
 * store, and the thank-you moment at several points of its course and as it is left afterwards. Checked on each: the
 * six amounts stand whole inside the screen and do not overlap, no price is cut, and no text of the other language.
 * Then the moment is run with animations on and the page itself must not be composed again per frame.
 * Software renders (no GPU, no phone): they show layout, type and colour, not how it feels in the hand.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SupportDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var ui by mutableStateOf(SupportUi())
    private var numerals by mutableStateOf(Numerals.WESTERN)
    private var momentAt by mutableStateOf<Float?>(null)
    private var playBuild by mutableStateOf(true)
    private lateinit var render: SupportRender

    @Test fun support() {
        val r = SupportRender(rule); render = r
        val page: @Composable (PaddingValues) -> Unit = { pad -> SupportPage(ui, numerals, pad, {}, {}, {}, momentAt, playBuild = playBuild) }
        val ready = SupportUi(SupportUi.Phase.READY, FakeSupportStore.aed())
        val readyAr = SupportUi(SupportUi.Phase.READY, FakeSupportStore.aedArabic())
        r.start()
        val check = SupportLayoutCheck(rule, r)

        // ---- The page as most people meet it: an afternoon's sky, English.
        ui = ready; r.open(page); r.save("page_ready_en"); r.checkLanguage("page_ready_en"); check.amounts("page_ready_en", 6)
        for (t in listOf("Minhad is free", "No ads and no subscriptions", "It unlocks nothing, and it is not a charitable donation")) present(t)
        // Arabic, right to left; the prices as Play writes them on an Arabic phone; then in Arabic-Indic digits.
        r.arabic = true; ui = readyAr; r.open(page); r.save("page_ready_ar"); r.checkLanguage("page_ready_ar"); check.amounts("page_ready_ar", 6)
        for (t in listOf("منهاد مجاني", "ليست تبرعًا خيريًا")) present(t)
        numerals = Numerals.ARABIC_INDIC; r.open(page); r.save("page_ready_ar_indic"); r.checkLanguage("page_ready_ar_indic"); check.amounts("page_ready_ar_indic", 6)
        present("١٨.٩٩")
        numerals = Numerals.WESTERN; r.arabic = false

        // The sky of other moments: night, the hour of sunset, a bright morning in the light theme.
        ui = ready
        r.sun = -30.0 to true; r.open(page); r.save("page_ready_night_en")
        r.sun = -1.0 to true; r.open(page); r.save("page_ready_sunset_en")
        r.theme = ThemeMode.LIGHT; r.sun = 45.0 to false; r.open(page); r.save("page_ready_day_en"); check.amounts("page_ready_day_en", 6)
        r.arabic = true; ui = readyAr; r.open(page); r.save("page_ready_day_ar")
        r.arabic = false; r.theme = ThemeMode.DARK; r.sun = 38.0 to true

        // Other money: dollars (short), rupiah (long: still two side by side, or one under another, never cut).
        ui = ready.copy(products = FakeSupportStore.usd()); r.open(page); r.save("page_ready_usd_en"); check.amounts("page_ready_usd_en", 6)
        ui = ready.copy(products = FakeSupportStore.idr()); r.open(page); r.save("page_ready_idr_en"); check.amounts("page_ready_idr_en", 6)
        // Only some of the amounts on offer in a country.
        ui = ready.copy(products = FakeSupportStore.aed().take(5)); r.open(page); r.save("page_ready_five_en"); check.amounts("page_ready_five_en", 5)

        // ---- The other states.
        ui = SupportUi(SupportUi.Phase.LOADING); r.open(page); r.save("page_loading_en"); r.checkLanguage("page_loading_en")
        ui = SupportUi(SupportUi.Phase.UNAVAILABLE); r.open(page); r.save("page_unavailable_en"); r.checkLanguage("page_unavailable_en")
        present("Support needs the internet and Google Play"); present("Everything else in Minhad works without them."); present("Try again")
        r.arabic = true; r.open(page); r.save("page_unavailable_ar"); r.checkLanguage("page_unavailable_ar"); r.arabic = false
        // (0.35 bug hunt) A build not installed by Google Play (the owner's test builds): where support is given, and no
        // "Try again" that could never work.
        playBuild = false; r.open(page); r.save("page_not_from_play_en"); r.checkLanguage("page_not_from_play_en")
        present("Support is available in the Google Play version")
        assertTrue("no Try again in a build not from Play", rule.onAllNodesWithText("Try again", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        r.arabic = true; r.open(page); r.save("page_not_from_play_ar"); r.checkLanguage("page_not_from_play_ar"); r.arabic = false
        playBuild = true
        ui = ready.copy(buying = "support_tier_3"); r.open(page); r.save("page_buying_en"); check.amounts("page_buying_en", 6)
        ui = ready.copy(pending = true); r.open(page); r.save("page_pending_en"); r.checkLanguage("page_pending_en"); check.amounts("page_pending_en", 6)
        present("Your payment is being processed")
        r.arabic = true; ui = readyAr.copy(pending = true); r.open(page); r.save("page_pending_ar"); r.checkLanguage("page_pending_ar"); r.arabic = false
        ui = ready.copy(failed = true); r.open(page); r.save("page_failed_en"); r.checkLanguage("page_failed_en")
        present("That did not go through. Please try again later.")
        r.arabic = true; ui = readyAr.copy(failed = true); r.open(page); r.save("page_failed_ar"); r.checkLanguage("page_failed_ar"); r.arabic = false

        // ---- Thank you: the moment at five points of its course, then as the page is left (and found on later visits).
        val thanked = ready.copy(thanks = 1, supporter = true)
        for ((n, t) in listOf("1" to 0.06f, "2" to 0.18f, "3" to 0.36f, "4" to 0.58f, "5" to 0.82f)) {
            momentAt = t; ui = thanked; r.open(page); r.save("thanks_moment_${n}_en")
        }
        momentAt = null
        ui = ready.copy(supporter = true); r.open(page); r.save("page_thanks_en"); r.checkLanguage("page_thanks_en"); check.amounts("page_thanks_en", 6)
        present("Thank you"); present("Give again")
        r.arabic = true; ui = readyAr.copy(supporter = true); r.open(page); r.save("page_thanks_ar"); r.checkLanguage("page_thanks_ar"); present("شكرًا لك")
        momentAt = 0.36f; ui = readyAr.copy(thanks = 1, supporter = true); r.open(page); r.save("thanks_moment_3_ar"); momentAt = null
        r.arabic = false
        r.theme = ThemeMode.LIGHT; r.sun = 45.0 to false
        ui = ready.copy(supporter = true); r.open(page); r.save("page_thanks_day_en")
        momentAt = 0.36f; ui = thanked; r.open(page); r.save("thanks_moment_3_day_en"); momentAt = null
        r.theme = ThemeMode.DARK; r.sun = 38.0 to true

        // ---- Large text: 130%, 150%, and the largest (200%), English and Arabic.
        for (scale in listOf(1.3f, 1.5f, 2.0f)) {
            val tag = (scale * 100).toInt()
            r.fontScale = scale
            ui = ready; r.open(page); r.save("page_ready_${tag}_en"); check.amounts("page_ready_${tag}_en", 6)
            r.arabic = true; ui = readyAr; r.open(page); r.save("page_ready_${tag}_ar"); check.amounts("page_ready_${tag}_ar", 6); r.arabic = false
        }
        ui = SupportUi(SupportUi.Phase.UNAVAILABLE); r.open(page); r.save("page_unavailable_200_en")
        ui = ready.copy(supporter = true, pending = true); r.open(page); r.save("page_thanks_pending_200_en"); check.amounts("page_thanks_pending_200_en", 6)
        r.fontScale = 1f

        assertTrue("Text in the wrong language:\n" + r.problems.joinToString("\n"), r.problems.isEmpty())
        assertTrue("Layout:\n" + check.problems.joinToString("\n"), check.problems.isEmpty())

        // ---- The moment run for real, animations on: frames of it, and what it costs.
        r.ambient = true; momentAt = null
        ui = ready; r.open(page)
        rule.mainClock.autoAdvance = false
        val before = SupportProbe.pageCompositions
        ui = thanked
        var at = 0
        for (stop in listOf(120, 400, 800, 1300, 2100)) {
            while (at < stop) { rule.mainClock.advanceTimeByFrame(); at += 16 }
            r.save("thanks_live_${stop}ms_en")
        }
        val composed = SupportProbe.pageCompositions - before
        // (Once for the new state; the light, the stars, the heart's beat and the words' change are drawn or are their own small scopes.)
        assertTrue("the page was composed $composed times during the thank-you moment (about 130 frames)", composed <= 3)
        rule.mainClock.autoAdvance = true
        present("Thank you")

        // The arrival: the page composes itself once however long its parts take to come in.
        val start = SupportProbe.pageCompositions
        rule.mainClock.autoAdvance = false
        ui = ready; r.page = page; r.fresh++
        rule.waitForIdle()
        at = 0
        for (stop in listOf(64, 160, 320, 700)) {
            while (at < stop) { rule.mainClock.advanceTimeByFrame(); at += 16 }
            r.save("arrive_${stop}ms_en")
        }
        val arriving = SupportProbe.pageCompositions - start
        assertTrue("the page was composed $arriving times while arriving", arriving <= 3)
        rule.mainClock.autoAdvance = true
        // With animations off nothing moves: the page is whole on its first frame, and the thanks are simply there.
        r.ambient = false; r.open(page); check.amounts("page_ready_still", 6)
        val still = SupportProbe.pageCompositions
        ui = thanked; rule.waitForIdle()
        present("Thank you"); present("Give again")
        r.save("thanks_still_en")
        assertTrue("composed ${SupportProbe.pageCompositions - still} times for the thanks with animations off", SupportProbe.pageCompositions - still <= 3)
        assertTrue("Layout:\n" + check.problems.joinToString("\n"), check.problems.isEmpty())
    }

    /** Read on the page, or said by TalkBack (a price is said by its pane: "Give AED 18.99"). */
    private fun present(text: String) {
        assertTrue("\"$text\" is not on the page", render.words().any { text in it })
    }
}

/** What must hold of the amounts on any screen: all there, whole, apart, the same size, large enough to touch, no price cut. */
class SupportLayoutCheck(private val rule: androidx.compose.ui.test.junit4.ComposeTestRule, private val r: SupportRender) {
    val problems = mutableListOf<String>()

    fun amounts(name: String, expected: Int) {
        val give = if (r.arabic) "ادعم بمبلغ " else "Give "
        val tiles: List<SemanticsNode> = rule.onAllNodes(SemanticsMatcher("an amount") { n ->
            n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith(give) }
        }).fetchSemanticsNodes()
        if (tiles.size != expected) { problems += "$name: ${tiles.size} amounts, not $expected"; return }
        // For TalkBack each is one button that says what it does ("Give AED 18.99"), with an action to do it.
        for ((i, t) in tiles.withIndex()) {
            if (t.config.getOrNull(SemanticsProperties.Role) != androidx.compose.ui.semantics.Role.Button) problems += "$name: amount ${i + 1} is not a button to TalkBack"
            if (t.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick) == null) problems += "$name: amount ${i + 1} cannot be activated"
        }
        val root = rule.onAllNodes(SemanticsMatcher("root") { it.isRoot }).fetchSemanticsNodes().first()
        val width = root.size.width
        val density = root.layoutInfo.density.density
        for ((i, t) in tiles.withIndex()) {
            val x = t.positionInRoot.x; val w = t.size.width; val h = t.size.height
            if (x < 0 || x + w > width) problems += "$name: amount ${i + 1} runs off the screen ($x..${x + w} of $width)"
            if (h < 48 * density || w < 48 * density) problems += "$name: amount ${i + 1} is too small to touch (${w / density} x ${h / density} dp)"
            if (h != tiles[0].size.height) problems += "$name: amount ${i + 1} is ${h / density} dp high, the first ${tiles[0].size.height / density}"
            for (j in 0 until i) {
                val o = tiles[j]
                val apartX = x >= o.positionInRoot.x + o.size.width || o.positionInRoot.x >= x + w
                val apartY = t.positionInRoot.y >= o.positionInRoot.y + o.size.height || o.positionInRoot.y >= t.positionInRoot.y + h
                if (!apartX && !apartY) problems += "$name: amounts ${j + 1} and ${i + 1} overlap"
            }
        }
        // No price is wider than the room its pane gives it (it is never wrapped and never cut).
        val prices = rule.onAllNodes(hasTestTag(PRICE_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        if (prices.size != expected) problems += "$name: ${prices.size} prices, not $expected"
        for (p in prices) {
            val tile = tiles.firstOrNull { t -> p.positionInRoot.y >= t.positionInRoot.y && p.positionInRoot.y < t.positionInRoot.y + t.size.height &&
                p.positionInRoot.x + p.size.width / 2 >= t.positionInRoot.x && p.positionInRoot.x + p.size.width / 2 < t.positionInRoot.x + t.size.width }
            if (tile == null) { problems += "$name: a price stands outside every pane"; continue }
            if (p.positionInRoot.x < tile.positionInRoot.x + 8 * density || p.positionInRoot.x + p.size.width > tile.positionInRoot.x + tile.size.width - 8 * density)
                problems += "$name: a price does not fit its pane (${p.size.width / density} dp in ${tile.size.width / density} dp)"
        }
        assertEquals(expected, tiles.size)
    }
}
