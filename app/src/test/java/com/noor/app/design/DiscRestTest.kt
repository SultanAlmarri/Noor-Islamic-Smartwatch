package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.ui.today.SkyDisc
import com.noor.prayer.Prayer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class DiscRestTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Test fun discs() {
        rule.setContent {
            Column(Modifier.background(Color(0xFF26304A))) {
                for (dir in LayoutDirection.entries) CompositionLocalProvider(LocalLayoutDirection provides dir) {
                    for (size in listOf(24, 28, 32, 38, 46)) for ((passed, lit) in listOf(false to false, true to false, false to true)) Row(Modifier.padding(1.dp)) {
                        for (p in Prayer.entries) SkyDisc(p, size.dp, passed = passed, lit = lit)
                    }
                }
            }
        }
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        val root = rule.activity.window.decorView
        val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        File("build/design").mkdirs(); File("build/design/film_discs.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
