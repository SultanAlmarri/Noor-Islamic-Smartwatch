package com.noor.app.ui.feedback

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.app.BuildConfig
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.AppSettings
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.settings.SettingsSwitch
import com.noor.app.ui.theme.NoorTheme

/**
 * (0.35) What a message is about: its tag in the e-mail's subject, in English whatever the app's language, so the owner
 * can sort every message with one Gmail filter per tag (docs/FEEDBACK.md).
 */
enum class FeedbackTopic(val tag: String, val label: Int, val icon: ImageVector) {
    IDEA("Idea", R.string.feedback_topic_idea, Icons.Rounded.Lightbulb),
    PROBLEM("Problem", R.string.feedback_topic_problem, Icons.Rounded.ReportProblem),
    TIMES("Prayer times", R.string.feedback_topic_times, Icons.Rounded.Schedule),
    TRANSLATION("Translation", R.string.feedback_topic_translation, Icons.Rounded.Translate),
    PRAISE("Praise", R.string.feedback_topic_praise, Icons.Rounded.Favorite),
    OTHER("Other", R.string.feedback_topic_other, Icons.Rounded.MoreHoriz);

    companion object {
        fun of(name: String?): FeedbackTopic? = entries.firstOrNull { it.name == name }
    }
}

/**
 * (0.35) The e-mail "Send feedback" writes (the owner, 7 December 2026: "a way for the user to give me feedback easily
 * ... and there should be a way for me to easily read the feedback and sort through it, even though I have a lot of
 * users"). The subject carries tags a filter can read: "[Minhad] [Problem] [ar] 0.35.0 · the message's first words";
 * the body, the user's words, then (if allowed) the details, in English (they are for the owner).
 */
object FeedbackMail {
    const val ADDRESS = "minhad.app@gmail.com"

    fun subject(topic: FeedbackTopic, language: String, version: String, message: String): String {
        val words = message.trim().replace(Regex("\\s+"), " ")
        val lead = if (words.length <= 48) words else words.take(48).substringBeforeLast(' ', words.take(48)) + "…"
        return "[Minhad] [${topic.tag}] [$language] $version" + if (lead.isNotEmpty()) " · $lead" else ""
    }

    fun body(message: String, details: List<Pair<String, String>>?): String = buildString {
        append(message.trim())
        if (!details.isNullOrEmpty()) {
            append("\n\n— — —\n")
            details.forEach { (k, v) -> append(k).append(": ").append(v).append('\n') }
        }
    }

    /**
     * The details, as the page shows them and the e-mail carries them: never a position, only the place's name. (25 December
     * 2026) A place without a name is called by its coordinates in the app; here it is said to have none.
     */
    fun details(s: AppSettings, language: String): List<Pair<String, String>> {
        val place = PrayerProvider.place(s)
        val profile = place?.let { PrayerProvider.profile(s, it) }
        return listOfNotNull(
            "App" to "Minhad ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            "Language" to "$language · ${s.numerals.name.lowercase()} digits · ${s.timeFormat.name.lowercase()}",
            "Phone" to "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})",
            place?.let { p -> "Times for" to listOfNotNull(p.nameToShare(com.noor.prayer.text.Langs.EN) ?: "a place without a name", com.noor.prayer.geo.Flags.displayCountry(p.countryCode)).joinToString(", ") },
            profile?.let { p -> "Method" to (p.id + (s.asrSchool?.let { " · Asr ${it.name.lowercase()}" } ?: "") + if (s.profileId == null) " (automatic)" else "") },
        )
    }

    fun intent(subject: String, body: String): Intent =
        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_EMAIL, arrayOf(ADDRESS))
            .putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, body)
}

/**
 * (0.35) Settings → Send feedback (and the Language page's "Suggest a correction", [initial] Translation): what it is
 * about, the message, whether to include the app's details (shown, every one), and "Continue in e-mail": the phone's own
 * e-mail app opens with all of it written, for the user to send. Minhad itself sends nothing and needs no internet of
 * its own (docs/PRIVACY.md, 8). Without an e-mail app, the address, to copy.
 */
@Composable
fun FeedbackScreen(contentPadding: androidx.compose.foundation.layout.PaddingValues, onBack: () -> Unit, initial: FeedbackTopic? = null) {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as NoorApplication).container }
    val settings by container.settings.settings.collectAsStateWithLifecycle(null)
    FeedbackContent(contentPadding, settings, onBack, initial) { subject, body ->
        runCatching { context.startActivity(FeedbackMail.intent(subject, body).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
    }
}

/** The page for given settings (stateless enough for tests); [send] opens the e-mail and says whether an app took it. */
@Composable
fun FeedbackContent(
    contentPadding: androidx.compose.foundation.layout.PaddingValues, settings: AppSettings?, onBack: () -> Unit,
    initial: FeedbackTopic? = null, send: (String, String) -> Boolean,
) {
    val c = NoorTheme.colors
    var topic by rememberSaveable { mutableStateOf(initial ?: FeedbackTopic.IDEA) }
    var message by rememberSaveable { mutableStateOf("") }
    var details by rememberSaveable { mutableStateOf(true) }
    var noMail by rememberSaveable { mutableStateOf(false) }
    val language = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].toLanguageTag()
    val lines = remember(settings, language) { settings?.let { FeedbackMail.details(it, language) }.orEmpty() }
    // (The page's own gap between its parts: 18 dp. Its default, made for groups of settings, left this short page loose.)
    NoorPage(stringResource(R.string.feedback_title), contentPadding, onBack = onBack, spacing = 18.dp) {
        Text(stringResource(R.string.feedback_intro), style = MaterialTheme.typography.bodyLarge, color = c.textSecondary)
        Column {
            // (0.35, the owner: icons where they say it plainly) Six signs across the page, where six words ran off it
            // ("T…"); the one chosen is named beside the question, every one to TalkBack and in a tooltip.
            val labels = FeedbackTopic.entries.map { it to stringResource(it.label) }
            Row {
                Text(stringResource(R.string.feedback_about), style = MaterialTheme.typography.titleMedium, color = c.textPrimary, modifier = Modifier.weight(1f, fill = false).alignByBaseline())
                Spacer(Modifier.width(10.dp))
                Text(stringResource(topic.label), style = MaterialTheme.typography.bodyLarge, color = c.goldText, maxLines = 1,
                    modifier = Modifier.alignByBaseline().clearAndSetSemantics { })
            }
            Spacer(Modifier.height(10.dp))
            com.noor.app.ui.adhan.Segmented(labels, topic, { topic = it }, signs = FeedbackTopic.entries.map { com.noor.app.ui.components.Sign.Symbols(it.icon) })
        }
        // The message: a quiet glass field that grows with what is written. (Journeys, 25 December 2026) The whole box is
        // the field: with the box drawn round it only the first line answered a finger, and TalkBack met a field with no
        // name (its hint was a text beside it).
        BasicTextField(
            message, { message = it.take(5000) }, Modifier.fillMaxWidth().testTag("feedback_text"),
            textStyle = MaterialTheme.typography.bodyLarge.merge(TextStyle(color = c.textPrimary)),
            cursorBrush = SolidColor(c.goldText),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { field ->
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 160.dp).background(c.glassRaised, RoundedCornerShape(20.dp))
                        .border(1.dp, c.textMuted.copy(alpha = 0.18f), RoundedCornerShape(20.dp)).padding(16.dp),
                ) {
                    if (message.isEmpty()) Text(stringResource(R.string.feedback_hint), style = MaterialTheme.typography.bodyLarge, color = c.textMuted)
                    field()
                }
            },
        )
        GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 20.dp) {
            SettingsSwitch(Icons.Rounded.Info, stringResource(R.string.feedback_details), stringResource(R.string.feedback_details_note), details) { details = it }
            if (details && lines.isNotEmpty()) {
                // Exactly what goes with the message, as it will read.
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                    lines.forEach { (k, v) ->
                        // (English, for the owner: read left to right even on a right-to-left page.)
                        Text("$k: $v", style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp,
                            textDirection = androidx.compose.ui.text.style.TextDirection.Ltr), color = c.textMuted, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        Column {
        NoorButton(stringResource(R.string.feedback_send), {
            val subject = FeedbackMail.subject(topic, language, BuildConfig.VERSION_NAME, message)
            noMail = !send(subject, FeedbackMail.body(message, if (details) lines else null))
        }, Modifier.fillMaxWidth().testTag("feedback_send"), enabled = message.isNotBlank() || topic == FeedbackTopic.PRAISE)
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.feedback_how, Isolated), style = MaterialTheme.typography.bodySmall, color = c.textMuted)
        if (noMail) {
            val clip = LocalClipboardManager.current
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.feedback_no_mail, Isolated), style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
            Spacer(Modifier.height(8.dp))
            NoorButton(stringResource(R.string.feedback_copy), { clip.setText(AnnotatedString(FeedbackMail.ADDRESS)) }, Modifier.fillMaxWidth(),
                kind = com.noor.app.ui.components.ButtonKind.Tonal)
        }
        }
        Spacer(Modifier.height(6.dp))
    }
}

/** The address as one left-to-right piece in any sentence (in Arabic its colon stood on its far side). */
private const val Isolated = "\u2066" + FeedbackMail.ADDRESS + "\u2069"
