package com.noor.app.ui.support

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.data.Numerals
import com.noor.app.support.FakeSupportStore
import com.noor.app.support.SupportUi
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** (0.34) The Support page on a wide screen: a folding phone opened out (its inner screen), which is also a phone on its side. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w840dp-h720dp-xhdpi")
class SupportWideDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var ui by mutableStateOf(SupportUi())

    @Test fun wide() {
        val r = SupportRender(rule)
        val page: @Composable (PaddingValues) -> Unit = { pad -> SupportPage(ui, Numerals.WESTERN, pad, {}, {}, {}) }
        val ready = SupportUi(SupportUi.Phase.READY, FakeSupportStore.aed())
        r.start()
        val check = SupportLayoutCheck(rule, r)
        ui = ready; r.open(page); r.save("wide_ready_en"); check.amounts("wide_ready_en", 6)
        r.arabic = true; ui = SupportUi(SupportUi.Phase.READY, FakeSupportStore.aedArabic()); r.open(page); r.save("wide_ready_ar"); check.amounts("wide_ready_ar", 6)
        r.arabic = false; ui = ready.copy(supporter = true); r.open(page); r.save("wide_thanks_en")
        ui = SupportUi(SupportUi.Phase.UNAVAILABLE); r.open(page); r.save("wide_unavailable_en")
        r.fontScale = 2f; ui = ready; r.open(page); r.save("wide_ready_200_en"); check.amounts("wide_ready_200_en", 6)
        assertTrue("Layout:\n" + check.problems.joinToString("\n"), check.problems.isEmpty())
    }
}
