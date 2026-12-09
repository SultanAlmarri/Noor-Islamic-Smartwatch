package com.noor.app.ui.weather

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.ui.theme.Tabular
import com.noor.app.weather.AlertKind
import com.noor.app.weather.WeatherAlertWords
import com.noor.app.weather.WeatherAlerts

/**
 * (0.36, weather alerts) A weather alert's tap asks for the weather page at a detail ("WEATHER:RAIN", through
 * MainActivity): the home screen opens the weather ([WeatherNav]) and the cards open the detail when they are there.
 * A request not taken up within a minute (the weather could not open) is dropped, so it never opens later by surprise.
 */
object WeatherAlertsNav {
    internal val detail = mutableStateOf<Pair<Detail, Long>?>(null)

    fun open(request: String) {
        val name = request.substringAfter(':', "")
        Detail.entries.firstOrNull { it.name == name }?.let { detail.value = it to System.currentTimeMillis() }
        WeatherNav.requestOpen()
    }
}

/**
 * (0.36, weather alerts) Minhad's own alerts beyond the page's rain and dust (thunderstorms, fog, extreme heat, strong
 * wind), above the hours with the urgent notes and in their look, from the very reading the notifications use
 * ([WeatherAlerts.find]), so the page and the notification always say the same. Each opens its page. It also opens the
 * detail a notification's tap asked for ([WeatherAlertsNav]).
 */
@Composable
internal fun WeatherAlertNotes(r: WeatherReading, units: WxUnits, onOpen: (Detail) -> Unit) {
    val asked = WeatherAlertsNav.detail.value
    LaunchedEffect(asked) {
        val (d, at) = asked ?: return@LaunchedEffect
        WeatherAlertsNav.detail.value = null
        if (System.currentTimeMillis() - at < 60_000L) onOpen(d)
    }
    // (0.36, glue) Fog has its own card on the page (FogAlert, with the station's chance hour by hour): not twice.
    val items = remember(r) { WeatherAlerts.find(r).filter { it.kind !in PAGE_OWN && it.kind != AlertKind.FOG } }
    if (items.isEmpty()) return
    val context = LocalContext.current
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Color(0x33F1B860)).border(1.dp, Color(0x80F1C878), shape).padding(vertical = 4.dp)) {
        items.forEach { a ->
            val detail = Detail.valueOf(WeatherAlertWords.detail(a.kind))
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(detail) }.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                    when (a.kind) {
                        AlertKind.THUNDER -> WeatherSign(SkyKind.THUNDER, false, 28.dp)
                        AlertKind.FOG -> WeatherSign(SkyKind.FOG, r.isNight(a.from), 28.dp)
                        AlertKind.HEAT -> WeatherSign(SkyKind.CLEAR, false, 28.dp)
                        else -> GlyphIcon(Glyph.WIND, 24.dp, Value)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(WeatherAlertWords.title(context, a.kind), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium), color = Label)
                    Text(WeatherAlertWords.body(context, a, units, r.zone, r.now), style = TextStyle(fontSize = 15.5.sp).merge(Tabular), color = Value)
                }
            }
        }
    }
}

/** Rain and dust are the page's own urgent notes (WeatherPage's Urgent), in the same words. */
private val PAGE_OWN = setOf(AlertKind.RAIN, AlertKind.DUST)
