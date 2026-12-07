package com.noor.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.ui.theme.Plex
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 0.34 (docs/LANGUAGES_PLAN.md 3.1): the app's font (IBM Plex Sans Arabic) lacks Turkish ğ Ş İ, all of Cyrillic and all
 * of Bengali. Android falls back to the system's fonts letter by letter; this draws the new languages' letters in the
 * app's font, through Compose and through a plain Canvas (the widgets', the notification's and the face's way), to
 * `build/screenshots-lang/fonts_compose.png` and `fonts_canvas.png`, to be looked at; and checks with
 * [Paint.hasGlyph] (which counts the fallback fonts) that every letter has some font to draw it.
 *
 * Under Robolectric the fallback fonts are the host JVM's Robolectric font set, not a phone's: a picture here shows
 * that fallback happens, not how a given phone's Bengali looks.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class FontFallbackTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val samples = listOf(
        "Türkçe: İkindi Öğle Akşam Yatsı ğ Ğ ş Ş İ ı",
        "Русский: Фаджр Зухр Аср Магриб Иша · 4 ноября",
        "বাংলা: ফজর যোহর আসর মাগরিব এশা · ০১২৩৪৫৬৭৮৯",
        "اردو: فجر ظہر عصر مغرب عشاء · ۰۱۲۳۴۵۶۷۸۹",
        "Français: Dhohr · Joumou’a · ÉÈÀÇœ",
        "Deutsch: Sonnenaufgang · Gebetszeiten · ÄÖÜß",
        "Español: Salida del sol · Yumu’a · ñ ¿¡",
        "Bahasa: Subuh Zuhur Asar Magrib Isya",
    )

    @Test fun drawTheNewLanguagesLetters() {
        rule.setContent {
            Column(Modifier.fillMaxSize().background(Color.White).padding(16.dp)) {
                for (w in listOf(FontWeight.Light, FontWeight.Normal, FontWeight.SemiBold)) for (s in samples)
                    Text(s, style = TextStyle(fontFamily = Plex, fontWeight = w, fontSize = 15.sp, color = Color.Black))
            }
        }
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        val dir = File("build/screenshots-lang").apply { mkdirs() }
        File(dir, "fonts_compose.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        // The Canvas way, with the app's font file as the widgets and the notification load it.
        val ctx = rule.activity
        val face = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.plex_arabic_regular)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 44f; color = android.graphics.Color.BLACK }
        val c = Bitmap.createBitmap(1300, 70 * samples.size + 40, Bitmap.Config.ARGB_8888)
        Canvas(c).apply { drawColor(android.graphics.Color.WHITE); samples.forEachIndexed { i, s -> drawText(s, 20f, 60f + 70f * i, paint) } }
        File(dir, "fonts_canvas.png").outputStream().use { c.compress(Bitmap.CompressFormat.PNG, 100, it) }

        // No letter drawn as the missing-letter box: Paint.hasGlyph answers with fallback included.
        val missing = samples.flatMap { s -> s.filter { it.isLetterOrDigit() }.map { it.toString() }.distinct().filterNot { paint.hasGlyph(it) } }
        assertTrue("Letters with no font at all: $missing", missing.isEmpty())
    }
}
