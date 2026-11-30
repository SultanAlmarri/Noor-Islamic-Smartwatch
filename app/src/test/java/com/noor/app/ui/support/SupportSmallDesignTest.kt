package com.noor.app.ui.support

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.support.FakeSupportStore
import com.noor.app.support.SupportUi
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** (0.34) The Support page on the smallest phone Minhad runs on (320 × 568 dp), at every text size, both languages. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h568dp-xhdpi")
class SupportSmallDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var ui by mutableStateOf(SupportUi())

    @Test fun small() {
        val r = SupportRender(rule)
        val page: @Composable (PaddingValues) -> Unit = { pad -> SupportPage(ui, Numerals.WESTERN, pad, {}, {}, {}) }
        val ready = SupportUi(SupportUi.Phase.READY, FakeSupportStore.aed())
        val readyAr = SupportUi(SupportUi.Phase.READY, FakeSupportStore.aedArabic())
        r.start()
        val check = SupportLayoutCheck(rule, r)
        for (scale in listOf(0.85f, 1f, 1.3f, 2.0f)) {
            val tag = (scale * 100).toInt()
            r.fontScale = scale
            r.arabic = false; ui = ready; r.open(page); r.save("small_ready_${tag}_en"); check.amounts("small_ready_${tag}_en", 6)
            ui = ready.copy(products = FakeSupportStore.idr()); r.open(page); r.save("small_ready_idr_${tag}_en"); check.amounts("small_ready_idr_${tag}_en", 6)
            r.arabic = true; ui = readyAr; r.open(page); r.save("small_ready_${tag}_ar"); check.amounts("small_ready_${tag}_ar", 6)
        }
        r.fontScale = 1f; r.arabic = false
        ui = SupportUi(SupportUi.Phase.UNAVAILABLE); r.open(page); r.save("small_unavailable_en")
        ui = SupportUi(SupportUi.Phase.LOADING); r.open(page); r.save("small_loading_en")
        ui = ready.copy(supporter = true); r.open(page); r.save("small_thanks_en"); check.amounts("small_thanks_en", 6)
        r.theme = ThemeMode.LIGHT; r.sun = 45.0 to false; ui = ready; r.open(page); r.save("small_ready_day_en")
        assertTrue("Layout:\n" + check.problems.joinToString("\n"), check.problems.isEmpty())
    }
}
