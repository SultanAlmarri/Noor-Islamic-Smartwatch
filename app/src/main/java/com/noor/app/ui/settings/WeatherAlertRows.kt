package com.noor.app.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.noor.app.R
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.feel
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.weather.AlertKind
import com.noor.app.weather.WeatherAlertNotifier
import com.noor.app.weather.WeatherAlertPrefs
import com.noor.app.weather.WeatherAlertWords
import kotlinx.coroutines.launch

/**
 * (0.36, weather alerts) Under the Real weather switch: "Weather alerts" (off until turned on; turning it on asks for
 * Android's notification permission, as the app's other notifications do), and under it the kinds, each ticked or not.
 */
@Composable
fun WeatherAlertRows() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choices by remember { mutableStateOf(WeatherAlertPrefs.read(context)) }
    val granted = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    fun save(c: com.noor.app.weather.AlertChoices) {
        val off = choices.kinds - c.kinds
        choices = c
        WeatherAlertPrefs.write(context, c)
        if (!c.enabled) WeatherAlertNotifier.cancelAll(context) else WeatherAlertNotifier.cancel(context, off)
        // (Turned on, or a kind back on: an alert under way shows at once, not at the next refresh.)
        if (c.enabled) scope.launch { WeatherAlertNotifier.check(context) }
    }
    val ask = com.noor.app.ui.components.rememberNotificationRequest { ok -> if (ok) save(choices.copy(enabled = true)) }
    val on = choices.enabled && granted
    SettingsDivider()
    SettingsSwitch(Icons.Rounded.NotificationsActive, stringResource(R.string.wxa_switch), stringResource(R.string.wxa_switch_desc), on) { want ->
        if (want && !granted) ask() else save(choices.copy(enabled = want))
    }
    AnimatedVisibility(on) {
        Column {
            AlertKind.entries.forEach { k ->
                HorizontalDivider(Modifier.padding(start = 60.dp), thickness = 0.5.dp, color = NoorTheme.colors.separator)
                KindRow(WeatherAlertWords.kindName(context, k), k in choices.kinds) { tick ->
                    save(choices.copy(kinds = if (tick) choices.kinds + k else choices.kinds - k))
                }
            }
        }
    }
}

/** A kind of alert: its name, and Minhad's gold tick when chosen (a list of choices, as the app's other lists). */
@Composable
private fun KindRow(name: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = NoorTheme.colors
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(checked, role = Role.Checkbox) { haptics.feel(Feel.CLICK); onChange(it) }
            .padding(start = 60.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, modifier = Modifier.weight(1f))
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (checked) Icon(Icons.Rounded.Check, null, tint = c.gold, modifier = Modifier.size(22.dp))
        }
    }
}
