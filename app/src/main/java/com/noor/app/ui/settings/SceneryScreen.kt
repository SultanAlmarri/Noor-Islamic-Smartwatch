package com.noor.app.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.app.R
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.sky.Biome
import com.noor.app.sky.SkyLevel
import com.noor.app.sky.SkyLevels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.noor.app.ui.theme.NoorTheme

/**
 * (0.33) The scenery pictures decoded before they are shown, off the main thread: opening Home scenery decoded six
 * pictures of 560 by 420 on the main thread in its first frame (and six more when the level was changed). They are the
 * very bitmaps `painterResource` makes ([ImageBitmap.imageResource]); a picture not yet decoded is decoded as before.
 * Kept while memory allows (let go when the app is hidden, [trim]).
 */
internal object SceneryPictures {
    private val kept = android.util.LruCache<Int, androidx.compose.ui.graphics.ImageBitmap>(18)

    fun get(id: Int): androidx.compose.ui.graphics.ImageBitmap? = kept.get(id)

    /** Decodes the pictures of [levels] not yet kept (call off the main thread). */
    fun warm(res: android.content.res.Resources, levels: List<SkyLevel>) {
        for (level in levels) for (b in Biome.entries) {
            val id = sceneryImage(b, level)
            if (kept.get(id) == null) runCatching { androidx.compose.ui.graphics.ImageBitmap.imageResource(res, id) }.getOrNull()?.let { it.prepareToDraw(); kept.put(id, it) }
        }
    }

    fun trim() = kept.evictAll()
}

/** The picture [id] as `painterResource` gives it: the one decoded beforehand when there is one. */
@Composable
internal fun sceneryPainter(id: Int): androidx.compose.ui.graphics.painter.Painter {
    val ready = SceneryPictures.get(id)
    return if (ready != null) androidx.compose.runtime.remember(ready) { androidx.compose.ui.graphics.painter.BitmapPainter(ready) } else painterResource(id)
}

/** The graphics level whose pictures the scenery page shows for [s] (as [SceneryScreen] works it out). */
internal fun sceneryLevel(context: android.content.Context, s: com.noor.app.data.AppSettings): SkyLevel {
    val autoGuess = SkyLevels.autoLevel.value ?: SkyLevels.auto(context)
    val realUnusable = com.noor.app.sky.RealSky.unusable.intValue == 1 ||
        (com.noor.app.sky.RealSky.unusable.intValue < 0 && !com.noor.app.sky.RealSky.usable(context, s.skyGraphics))
    val autoLevel = if (autoGuess == SkyLevel.HIGH && realUnusable) SkyLevel.MEDIUM else autoGuess
    return when (s.skyGraphics) {
        SkyGraphics.AUTO -> autoLevel
        SkyGraphics.HIGH -> SkyLevel.HIGH
        SkyGraphics.MEDIUM -> SkyLevel.MEDIUM
        SkyGraphics.LOW -> SkyLevel.LOW
    }
}

/**
 * The picture of each scenery as a graphics level draws it (0.20): the high graphics' rendered scenery, the medium
 * graphics' layered sky (tools/skybench/cards.py), the low graphics' simplest sky (SceneryCardPicturesTest).
 */
internal fun sceneryImage(b: Biome, level: SkyLevel = SkyLevel.HIGH): Int = when (level) {
    SkyLevel.HIGH -> when (b) {
        Biome.DUNES -> R.drawable.scenery_real_dunes
        Biome.RAINFOREST -> R.drawable.scenery_real_pnw
        Biome.ARCTIC -> R.drawable.scenery_real_arctic
        Biome.OCEAN -> R.drawable.scenery_real_ocean
        Biome.MEADOW -> R.drawable.scenery_real_meadow
        Biome.CANYON -> R.drawable.scenery_real_canyon
    }
    SkyLevel.MEDIUM -> when (b) {
        Biome.DUNES -> R.drawable.scenery_medium_dunes
        Biome.RAINFOREST -> R.drawable.scenery_medium_pnw
        Biome.ARCTIC -> R.drawable.scenery_medium_arctic
        Biome.OCEAN -> R.drawable.scenery_medium_ocean
        Biome.MEADOW -> R.drawable.scenery_medium_meadow
        Biome.CANYON -> R.drawable.scenery_medium_canyon
    }
    SkyLevel.LOW -> when (b) {
        Biome.DUNES -> R.drawable.scenery_low_dunes
        Biome.RAINFOREST -> R.drawable.scenery_low_pnw
        Biome.ARCTIC -> R.drawable.scenery_low_arctic
        Biome.OCEAN -> R.drawable.scenery_low_ocean
        Biome.MEADOW -> R.drawable.scenery_low_meadow
        Biome.CANYON -> R.drawable.scenery_low_canyon
    }
}

internal fun sceneryName(b: Biome): Int = when (b) {
    Biome.DUNES -> R.string.scenery_dunes
    Biome.RAINFOREST -> R.string.scenery_rainforest
    Biome.ARCTIC -> R.string.scenery_arctic
    Biome.OCEAN -> R.string.scenery_ocean
    Biome.MEADOW -> R.string.scenery_meadow
    Biome.CANYON -> R.string.scenery_canyon
}

internal fun graphicsName(g: SkyGraphics): Int = when (g) {
    SkyGraphics.AUTO -> R.string.sky_graphics_auto
    SkyGraphics.HIGH -> R.string.sky_graphics_high
    SkyGraphics.MEDIUM -> R.string.sky_graphics_medium
    SkyGraphics.LOW -> R.string.sky_graphics_low
}

/** What each level of graphics is (0.19). */
private fun levelDesc(l: SkyLevel): Int = when (l) {
    SkyLevel.HIGH -> R.string.sky_graphics_high_desc
    SkyLevel.MEDIUM -> R.string.sky_graphics_medium_desc
    SkyLevel.LOW -> R.string.sky_graphics_low_desc
}

private fun levelName(l: SkyLevel): Int = when (l) {
    SkyLevel.HIGH -> R.string.sky_graphics_high
    SkyLevel.MEDIUM -> R.string.sky_graphics_medium
    SkyLevel.LOW -> R.string.sky_graphics_low
}

/**
 * Home scenery (0.9.8; six sceneries since the real sky, 0.10): the landscape under the home screen's sky, the one the
 * user chose, wherever they are; the sand dunes by default (0.30: the owner had "Automatic", the scenery chosen for the
 * place, removed). Above, how finely the sky is drawn: automatic by default, or fixed.
 */
@Composable
fun SceneryScreen(contentPadding: PaddingValues, onBack: () -> Unit, onOpenWeather: () -> Unit = {},
                  /** (0.37) Opened for the weather (Settings' search, the Weather widget): the page stands at its switch. */
                  atWeather: Boolean = false, vm: SettingsViewModel = viewModel()) {
    val s = vm.settings.collectAsStateWithLifecycle().value ?: return
    val chosen = Biome.of(s.scenery)
    // (0.20) The graphics level is chosen here, over the sceneries, and every picture shows the sceneries as that level
    // draws them, at once (until 0.19 the level was at the foot of the page and the pictures were always the high
    // graphics': the owner chose Low and saw nothing change).
    val context = androidx.compose.ui.platform.LocalContext.current
    val autoGuess = SkyLevels.autoLevel.value ?: androidx.compose.runtime.remember { SkyLevels.auto(context) }
    // (0.22) Where the real sky cannot run on this phone (no OpenGL ES 3, or it failed to start), the home screen draws
    // the medium graphics' sky in its place: automatic says so, rather than "High" (the logic bug hunt).
    val realUnusable = com.noor.app.sky.RealSky.unusable.intValue == 1 ||
        (com.noor.app.sky.RealSky.unusable.intValue < 0 && androidx.compose.runtime.remember { !com.noor.app.sky.RealSky.usable(context, s.skyGraphics) })
    val autoLevel = if (autoGuess == SkyLevel.HIGH && realUnusable) SkyLevel.MEDIUM else autoGuess
    val level = when (s.skyGraphics) {
        SkyGraphics.AUTO -> autoLevel
        SkyGraphics.HIGH -> SkyLevel.HIGH
        SkyGraphics.MEDIUM -> SkyLevel.MEDIUM
        SkyGraphics.LOW -> SkyLevel.LOW
    }
    // (0.33) The other levels' pictures, for a change of level, decoded in the background once the page is shown.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { SceneryPictures.warm(context.resources, listOf(level) + SkyLevel.entries) }
    }
    val scroll = androidx.compose.foundation.rememberScrollState()
    var switchesAt by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    var arrived by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(!atWeather) }
    androidx.compose.runtime.LaunchedEffect(switchesAt >= 0) { if (!arrived && switchesAt >= 0) { scroll.scrollTo(switchesAt); arrived = true } }
    com.noor.app.ui.components.NoorPage(stringResource(R.string.scenery_title), contentPadding, onBack = onBack, scroll = scroll, spacing = 0.dp) {
        // (0.30 text pass: "The landscape under the home screen's sky." over the page is gone: the pictures say it.)
        GraphicsPicker(s.skyGraphics, level, autoLevel) { vm.setSkyGraphics(it) }
        // (0.37: the pictures follow at once, without a heading "Scenery" under the page's own title; the Sun's path, which
        // stood between, is with the other switches below them.)
        Spacer(Modifier.height(20.dp))
        val choices = listOf(
            Scenery.DUNES to Biome.DUNES, Scenery.RAINFOREST to Biome.RAINFOREST, Scenery.ARCTIC to Biome.ARCTIC,
            Scenery.SEA to Biome.OCEAN, Scenery.SAVANNA to Biome.MEADOW, Scenery.CANYON to Biome.CANYON,
        )
        choices.chunked(2).forEach { row ->
            // (0.21) The two cards of a row are one height, also when a name takes two lines ("Pacific Northwest" with
            // large text, its Arabic name): they were uneven.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(bottom = 12.dp)) {
                row.forEach { (sc, b) ->
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        SceneryCard(sceneryImage(b, level), stringResource(sceneryName(b)), chosen == b) { vm.setScenery(sc) }
                    }
                }
            }
        }
        // (0.25, second review: "Only nature: no buildings and no people." was the project's own rule, said to the user.)
        Spacer(Modifier.height(12.dp))

        // (0.27) The Sun's path: shown (default) or not, one switch where its Simple / Real sky choice (0.23) was (the
        // owner had that choice removed, and asked for a way to turn the path off, 28 November 2026).
        // The seasons: followed or not (not, unless asked). The stars: where they truly are, or the finest night sky.
        // (0.36) Real weather: off by default. On: the degrees on the home screen and Minhad's weather page, fetched for
        // the place of the prayer times; under the card, what is sent and to whom. (0.37: in one card with the others; the
        // owner: "a feature in the settings next to the show real sky and show season".)
        Box(Modifier.onPlaced { switchesAt = it.positionInParent().y.toInt() }) { SettingsSection("", footer = stringResource(R.string.wx_privacy, com.noor.app.util.Formatter(com.noor.app.ui.components.isArabicUi(), s.numerals, s.timeFormat).number(5))) {
            SettingsSwitch(Icons.Rounded.LightMode, stringResource(R.string.sun_path_switch), null, s.sunPathShown) { on -> vm.setSunPathShown(on) }
            SettingsDivider()
            SettingsSwitch(Icons.Rounded.Park, stringResource(R.string.scenery_seasons_title), null, s.seasons) { on -> vm.setSeasons(on) }
            SettingsDivider()
            SettingsSwitch(Icons.Rounded.AutoAwesome, stringResource(R.string.scenery_stars_title), null, s.trueStars) { on -> vm.setTrueStars(on) }
            SettingsDivider()
            SettingsSwitch(Icons.Rounded.Cloud, stringResource(R.string.wx_switch), stringResource(R.string.wx_switch_desc), s.realWeather) { on -> vm.setRealWeather(on) }
            androidx.compose.animation.AnimatedVisibility(s.realWeather) {
                androidx.compose.foundation.layout.Column {
                    SettingsDivider()
                    SettingsSegmented(Icons.Rounded.Thermostat, stringResource(R.string.wx_units),
                        listOf(false to stringResource(R.string.wx_celsius), true to stringResource(R.string.wx_fahrenheit)), s.fahrenheit) { vm.setFahrenheit(it) }
                    SettingsDivider()
                    SettingsItem(Icons.Rounded.WbSunny, stringResource(R.string.wx_open), null, onClick = onOpenWeather)
                    // (0.36, weather alerts) The weather alerts switch and its kinds.
                    WeatherAlertRows()
                }
            }
        } }
        // (0.27) The countdown's "time since each prayer" (0.15) was chosen here; the owner had it removed (28 November 2026).
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * (0.20) The graphics level, as four segments of the app's segmented control: Automatic, High, Medium, Low. Under it, what the
 * level is (for Automatic, the level it chose for this phone). The scenery pictures below follow it.
 */
@Composable
private fun GraphicsPicker(choice: SkyGraphics, level: SkyLevel, autoLevel: SkyLevel, onChoose: (SkyGraphics) -> Unit) {
    val c = NoorTheme.colors
    // (0.25, second review: the page's headings are all the one section header of the app's lists.)
    com.noor.app.ui.settings.SectionHeader(stringResource(R.string.sky_graphics_title))
    // (0.25) The app's one segmented control (it was a gold-filled one of this page's own).
    com.noor.app.ui.adhan.Segmented(SkyGraphics.entries.map { g -> g to stringResource(if (g == SkyGraphics.AUTO) R.string.sky_graphics_auto_short else graphicsName(g)) }, choice, onChoose)
    val what = (if (choice == SkyGraphics.AUTO) stringResource(R.string.sky_graphics_auto_now, stringResource(levelName(autoLevel)))
        else stringResource(levelDesc(level)))
    // (0.27 review: "Higher settings use more battery" is gone: each level's line says how light it is.)
    androidx.compose.animation.AnimatedContent(what, label = "graphicsWhat") { t ->
        Text(t, style = MaterialTheme.typography.bodySmall, color = c.textSecondary,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 8.dp))
    }
}

@Composable
private fun SceneryCard(image: Int, title: String, selected: Boolean, onClick: () -> Unit) {
    val c = NoorTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().fillMaxHeight().clip(shape)
        .border(if (selected) 2.dp else 0.75.dp, if (selected) c.gold else c.glassEdge.copy(alpha = c.glassEdge.alpha * 0.6f), shape)
        .background(c.glass)
        .semantics { role = Role.RadioButton; this.selected = selected }
        .clickable(onClick = onClick)) {
        Box {
            // (0.20) The picture follows the graphics level chosen above: one fades into the other.
            androidx.compose.animation.Crossfade(image, animationSpec = androidx.compose.animation.core.tween(380), label = "scenery") { img ->
                Image(sceneryPainter(img), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1.25f))
            }
            if (selected) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(26.dp).clip(CircleShape).background(c.gold), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = c.onGold, modifier = Modifier.size(18.dp))
            }
        }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
        }
    }
}
