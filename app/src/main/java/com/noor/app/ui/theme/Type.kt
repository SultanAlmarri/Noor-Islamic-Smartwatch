package com.noor.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.prayer.text.Tight

/** IBM Plex Sans Arabic carries both Latin and Arabic with one consistent voice. */
val Plex = FontFamily(
    Font(R.font.plex_arabic_light, FontWeight.Light),
    Font(R.font.plex_arabic_regular, FontWeight.Normal),
    Font(R.font.plex_arabic_medium, FontWeight.Medium),
    Font(R.font.plex_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.plex_arabic_bold, FontWeight.Bold),
)

/** Tabular figures so times and countdowns do not jiggle as digits change. */
val Tabular = TextStyle(fontFeatureSettings = "tnum")

/**
 * [text] drawn a little closer together ([by], below nothing): the one way to do it, for it must know the text. Arabic
 * letters and digits are never drawn closer, and lost their last one where a spacing below nothing was asked ([Tight]).
 */
fun TextStyle.tight(text: CharSequence, by: TextUnit): TextStyle = copy(letterSpacing = if (Tight.may(text)) by else 0.sp)

/** Reem Kufi for Arabic display names. */
val Kufi = FontFamily(Font(R.font.reem_kufi, FontWeight.Normal))

/**
 * How Reem Kufi's words break (every Kufi text uses it). 10 December 2026, the Android 16 emulator in Arabic: «منهاد»
 * was drawn as «منها» above «د», even with soft wrap off, while Android 14 drew it whole. Android 16's paragraph line
 * breaker split the word; the Heading line break did not, on the same emulator. Kufi names are short headings.
 */
val KufiBreak = LineBreak.Heading

// (0.25, second review) No sentence-case style is letter-spaced: Material's own label styles are (0.3 to 0.8 sp), and it
// was the one thing that still told these pages from an iPhone's. Only the ALL-CAPS section headers are spaced, and they
// say so themselves (`SectionHeader`); the large figures keep their tightening, each through [tight].
val NoorTypography = Typography(
    displayLarge = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Light, fontSize = 64.sp),
    displayMedium = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Light, fontSize = 46.sp),
    displaySmall = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Normal, fontSize = 34.sp),
    headlineLarge = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 30.sp),
    headlineMedium = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 26.sp),
    headlineSmall = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 22.sp),
    titleLarge = TextStyle(fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 17.sp),
    titleSmall = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 14.sp, letterSpacing = 0.sp),
    bodyLarge = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 14.sp, letterSpacing = 0.sp),
    labelMedium = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.sp),
    labelSmall = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.sp),
)
