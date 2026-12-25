package com.noor.app.ui.settings

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.noor.app.R
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.theme.NoorTheme
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.app.widget.WidgetConfigActivity
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetOptionsStore
import com.noor.app.widget.WidgetRender
import com.noor.app.widget.Widgets
import com.noor.app.widget.previewSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Settings → Widgets (0.24; 0.27 shown as themselves): the Minhad widgets on the home screen, each as it is there (tap
 * one to customise it), and every kind as a new one would be (tap it to choose how new ones look, and add one from
 * there where the home screen allows it). Each picture is the widget itself, drawn from the views the home screen gets.
 */
@Composable
fun WidgetsScreen(contentPadding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    var placed by remember { mutableStateOf(placedWidgets(context)) }
    // Back from a widget's page, or from the home screen after adding one: the list again, and the pictures redrawn.
    var visit by remember { mutableStateOf(0) }
    LifecycleResumeEffect(Unit) { placed = placedWidgets(context); visit++; onPauseOrDispose { } }
    // (26 December 2026) And once more when a look that a full phone did not take has been put back: that is known only
    // after this page is on show again.
    val back by WidgetOptionsStore.putBack.collectAsStateWithLifecycle()
    NoorPage(stringResource(R.string.w_widgets_title), contentPadding, onBack = onBack) {
        com.noor.app.widget.editor.ExactAlarmsNote()
        if (placed.isNotEmpty()) SettingsSection(stringResource(R.string.w_widgets_placed)) {
            Column {
                placed.forEachIndexed { i, (kind, id) ->
                    if (i > 0) SettingsDivider()
                    WidgetRow(kind, id, visit + back) {
                        context.startActivity(Intent(context, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                    }
                }
            }
        }
        // Where the home screen cannot be asked to place one, how to (the only words the page needs).
        val pinning = WidgetConfigActivity.pinner(context, WidgetKind.NEXT) != null
        SettingsSection(stringResource(R.string.w027_add_title), footer = if (pinning) null else stringResource(R.string.w_widgets_how)) {
            Column {
                // (0.36 glance) The Weather widget only once Real weather has been turned on (WeatherWidgets.reveal).
                WidgetKind.entries.filter { it != WidgetKind.WEATHER || com.noor.app.widget.WeatherWidgets.revealed(context) }.forEachIndexed { i, kind ->
                    if (i > 0) SettingsDivider()
                    WidgetRow(kind, null, visit + back) {
                        context.startActivity(Intent(context, WidgetConfigActivity::class.java).putExtra(WidgetConfigActivity.EXTRA_DEFAULTS_KIND, kind.name))
                    }
                }
            }
        }
    }
}

/** The Minhad widgets on the home screen, by kind, each with its id. */
private fun placedWidgets(context: Context): List<Pair<WidgetKind, Int>> {
    val manager = AppWidgetManager.getInstance(context.applicationContext)
    return WidgetKind.entries.flatMap { k ->
        (runCatching { manager.getAppWidgetIds(ComponentName(context.applicationContext, k.provider)) }.getOrNull() ?: IntArray(0)).map { k to it }
    }
}

/** A widget (or, with no id, a new one of its kind): the widget itself in small, its name, and a chevron. */
@Composable
private fun WidgetRow(kind: WidgetKind, id: Int?, visit: Int, onClick: () -> Unit) {
    val context = LocalContext.current
    var picture by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var size by remember { mutableStateOf(kind.previewDp) }
    LaunchedEffect(kind, id, visit) {
        val made = withContext(Dispatchers.Default) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val own = id?.let { Widgets.sizeDp(manager, it, kind) }
                val o = if (id != null) WidgetOptionsStore.load(context, id, kind).let { o -> if (o.layout in kind.layouts) o else o.copy(layout = WidgetRender.autoLayout(kind, own!!.first, own.second)) }
                    else WidgetOptionsStore.defaults(context, kind)
                val s = previewSize(kind, o, own)
                Widgets.preview(context, kind, o, s.first, s.second)?.let { it to s }
            }.onFailure { android.util.Log.w("MinhadWidget", "list preview", it) }.getOrNull()
        }
        if (made != null) {
            val (v, s) = made
            runCatching { com.noor.app.widget.draw(context, v, s) }.onFailure { android.util.Log.w("MinhadWidget", "list draw", it) }.getOrNull()?.let { picture = it; size = s }
        }
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).clickable(role = Role.Button, onClick = com.noor.app.ui.components.withTick(onClick)).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val boxW = 120f; val boxH = 64f
        val scale = minOf(boxW / size.first, boxH / size.second)
        Box(Modifier.size(boxW.dp, boxH.dp), contentAlignment = Alignment.Center) {
            picture?.let {
                androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.size((size.first * scale).dp, (size.second * scale).dp).clip(RoundedCornerShape((22 * scale).dp)))
            }
        }
        Spacer(Modifier.width(14.dp))
        // (25 December 2026) No word broken beside the picture (German, large text: "Countdown-Rin / g").
        com.noor.app.ui.components.WholeWords(stringResource(kind.nameRes), MaterialTheme.typography.bodyLarge, NoorTheme.colors.textPrimary, Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = NoorTheme.colors.textMuted.copy(alpha = 0.7f), modifier = Modifier.size(22.dp))
    }
}
