package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.uiWords
import com.noor.app.ui.dua.EvidenceSheetContent
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.today.EventSheetContent
import com.noor.app.util.Formatter
import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.dua.DuaItem
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** (25 December 2026) The sheets of the times of du'a and of an Islamic day in all eleven languages, to be looked at (build/design/hadithnames_*). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1500dp-xhdpi")
class HadithNamesPicturesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun pictures() {
        val h = RenderHarness(rule)
        var item by mutableStateOf<DuaItem?>(DuaItem.LAST_THIRD)
        h.screen = {
            key(item, h.language) {
                val f = Formatter(h.language == "ar", h.settings.numerals, h.settings.timeFormat, uiWords())
                Box(Modifier.fillMaxSize().background(NoorTheme.colors.surface), contentAlignment = Alignment.TopCenter) {
                    val pad = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp)
                    item.let { if (it != null) EvidenceSheetContent(it, f, pad) else EventSheetContent(IslamicEvent.WHITE_DAYS, f, pad) }
                }
            }
        }
        h.language = "en"
        h.start()
        for (l in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
            h.language = l
            for (i in listOf(DuaItem.LAST_THIRD, DuaItem.ADHAN, DuaItem.FRIDAY, null)) {
                item = i
                h.shot("hadithnames_${l}_${i?.name?.lowercase() ?: "white_days"}")
                assertTrue("$l, $i", rule.onAllNodes(hasTestTag("dua_reference"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            }
        }
    }
}
