package com.noor.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.theme.NoorTheme

/**
 * (0.27, the owner: "the privacy policy ... should be in the app itself. Shouldn't take you to a link.") Settings → About
 * Minhad → Privacy policy: the policy itself, in the app's language. Its text is docs/PRIVACY.md, the published policy,
 * copied into the app's assets when the app is built (app/build.gradle.kts, `privacyPolicyAsset`), so the page and the
 * published policy cannot differ. [PrivacyPolicy] reads the file's English or Arabic half.
 */
@Composable
fun PrivacyScreen(contentPadding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    val ar = isArabicUi()
    val sections = remember(ar) {
        runCatching { context.assets.open(PrivacyPolicy.ASSET).bufferedReader().use { it.readText() } }.getOrNull()
            ?.let { PrivacyPolicy.parse(it, ar) }.orEmpty()
    }
    // (0.34 review) In the nine languages the policy is the English text (until each is checked, plan item 7): said in
    // the reader's language above it, and laid out left to right whatever the page's direction (Urdu's).
    val other = com.noor.app.ui.components.uiLang().let { it != com.noor.prayer.text.Langs.EN && it != com.noor.prayer.text.Langs.AR }
    NoorPage(stringResource(R.string.privacy_title), contentPadding, onBack = onBack) {
        if (other) Text(stringResource(R.string.privacy_english_only), style = FootnoteStyle.copy(fontSize = 14.sp, lineHeight = 20.sp), color = NoorTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp))
        CompositionLocalProvider(LocalLayoutDirection provides if (ar) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(com.noor.app.ui.components.Page.GroupGap)) { for (section in sections) PolicySection(section) }
        }
    }
}

@Composable
private fun PolicySection(section: PrivacyPolicy.Section) {
    val c = NoorTheme.colors
    Column {
        if (section.title != null) Text(section.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).semantics { heading() })
        GlassCard(Modifier.fillMaxWidth(), corner = 24.dp, padding = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (b in section.blocks) PolicyBlock(b)
            }
        }
    }
}

@Composable
private fun PolicyBlock(b: PrivacyPolicy.Block) {
    val c = NoorTheme.colors
    val body = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 22.sp)
    when (b) {
        is PrivacyPolicy.Block.Text -> Text(styled(b.text), style = body, color = c.textPrimary)
        is PrivacyPolicy.Block.Item -> Row {
            Text(b.mark, style = body, color = c.textSecondary, modifier = Modifier.widthIn(min = 22.dp))
            Text(styled(b.text), style = body, color = c.textPrimary, modifier = Modifier.weight(1f))
        }
        is PrivacyPolicy.Block.Entry -> Column {
            Text(styled(b.title), style = body.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
            for ((label, value) in b.lines) Text(styled("$label: $value"), style = FootnoteStyle.copy(fontSize = 14.sp, lineHeight = 20.sp), color = c.textSecondary)
        }
    }
}

/** The policy's **bold** as bold (the only mark-up left in its text). */
private fun styled(s: String): AnnotatedString = buildAnnotatedString {
    var bold = false
    for (part in s.split("**")) {
        if (bold) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) } else append(part)
        bold = !bold
    }
}

/**
 * The privacy policy's text as the app shows it, read from docs/PRIVACY.md: its English half ("## English" to the line
 * "---") or its Arabic half ("## العربية" to the end). The notes for the owner above them are never shown, nor the
 * policy's own title (the page has it). Its review marks ([CHECK], [للمراجعة]) are taken out, and so is what is still
 * to be filled in (`[DATE]`, `[CONTACT EMAIL]`...): a line of such parts only, or a section left empty, is not shown, so
 * the page has nothing unfinished in it and shows them the day they are filled in. Code marks (`x`) become plain text.
 * A table becomes one entry per row: its first cell, then each other cell under its column's name.
 */
internal object PrivacyPolicy {
    const val ASSET = "privacy/privacy.md"

    data class Section(val title: String?, val blocks: List<Block>)
    sealed interface Block {
        data class Text(val text: String) : Block
        /** A list's item: "•", or its number ("1."). */
        data class Item(val mark: String, val text: String) : Block
        data class Entry(val title: String, val lines: List<Pair<String, String>>) : Block
    }

    fun parse(markdown: String, arabic: Boolean): List<Section> {
        val lines = markdown.lines()
        val start = lines.indexOfFirst { it.trim() == if (arabic) "## العربية" else "## English" }
        if (start < 0) return emptyList()
        val end = lines.drop(start + 1).indexOfFirst { it.trim() == "---" || it.startsWith("## ") }.let { if (it < 0) lines.size else start + 1 + it }
        val sections = mutableListOf<Section>()
        var title: String? = null
        var blocks = mutableListOf<Block>()
        var para: StringBuilder? = null
        var item: Pair<String, StringBuilder>? = null
        val table = mutableListOf<List<String>>()

        fun flush() {
            para?.let { p -> clean(p.toString())?.let { blocks += Block.Text(it) } }; para = null
            item?.let { (m, t) -> clean(t.toString())?.let { blocks += Block.Item(m, it) } }; item = null
            if (table.isNotEmpty()) {
                val head = table.first().map { clean(it).orEmpty() }
                for (row in table.drop(1)) {
                    val cells = row.map { clean(it).orEmpty() }
                    val name = cells.firstOrNull().orEmpty()
                    if (name.isNotEmpty()) blocks += Block.Entry(name, cells.drop(1).mapIndexedNotNull { i, v -> if (v.isEmpty()) null else head.getOrElse(i + 1) { "" } to v })
                }
                table.clear()
            }
        }
        fun section() {
            flush()
            if (blocks.isNotEmpty()) sections += Section(title, blocks)
            blocks = mutableListOf()
        }

        for (raw in lines.subList(start + 1, end)) {
            val line = raw.trimEnd()
            val t = line.trim()
            when {
                t.isEmpty() -> flush()
                t.startsWith("### ") -> { section(); title = clean(t.removePrefix("### ")) }
                // The policy's own title (a line all in bold before the first section): the page's bar has it.
                title == null && sections.isEmpty() && blocks.isEmpty() && t.startsWith("**") && t.endsWith("**") && t.count { it == '*' } == 4 -> Unit
                t.startsWith("|") -> {
                    para = null; item = null
                    val cells = t.trim('|').split('|').map { it.trim() }
                    if (cells.all { it.matches(tableRule) }) Unit else table += cells
                }
                t.startsWith("- ") -> { flush(); item = "•" to StringBuilder(t.removePrefix("- ")) }
                numbered.containsMatchIn(t) -> { flush(); val n = t.substringBefore(". "); item = "$n." to StringBuilder(t.substringAfter(". ")) }
                // A list item's next line (indented), or a paragraph's next line.
                item != null && line.startsWith(" ") -> item!!.second.append(' ').append(t)
                else -> { if (item != null) flush(); (para ?: StringBuilder().also { para = it }).let { if (it.isNotEmpty()) it.append(' '); it.append(t) } }
            }
        }
        section()
        return sections
    }

    private val review = Regex("\\*\\*\\[(CHECK|للمراجعة)]\\*\\*\\s*|\\[(CHECK|للمراجعة)]\\s*")
    private val placeholder = Regex("`\\[[^]`]*]`")
    // (0.33: made once; each was made again for every line of the policy as the page opened, on the main thread.)
    private val tableRule = Regex(":?-{3,}:?")
    private val numbered = Regex("^\\d+\\. ")
    private val whitespace = Regex("\\s+")

    /** A line as shown: review marks out, parts still to be filled in out, code marks plain; null when nothing is left. */
    fun clean(s: String): String? {
        var t = review.replace(s, "")
        if (placeholder.containsMatchIn(t)) t = t.split(" · ").filterNot { placeholder.containsMatchIn(it) }.joinToString(" · ")
        t = t.replace("`", "").replace(whitespace, " ").trim()
        // (Nothing but punctuation and marks left: a line that only held what is still to be filled in.)
        return t.takeIf { it.any { ch -> ch.isLetterOrDigit() } }
    }
}
