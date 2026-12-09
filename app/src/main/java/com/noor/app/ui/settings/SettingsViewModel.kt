package com.noor.app.ui.settings

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.data.LocationWorker
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.prayer.AsrSchool
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as NoorApplication).container
    private val repo = container.settings

    val settings: StateFlow<AppSettings?> = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun hasBackgroundPermission() = container.location.hasBackgroundPermission()
    fun hasForegroundPermission() = container.location.hasForegroundPermission()
    fun hasPrecise() = container.location.hasPrecise()

    // (0.33: the fix is looked for in the app's own scope, as the location page does: in the page's, leaving the page
    // (the welcome is left within seconds of allowing the location) stopped it half way, and the home screen started
    // again from nothing.)
    fun setLocationMode(m: LocationMode) = viewModelScope.launch {
        repo.setLocationMode(m)
        if (m == LocationMode.AUTO) container.scope.launch { runCatching { container.location.refresh() } }
    }
    fun chooseCity(id: String) = viewModelScope.launch { repo.setManualCity(id) }

    /** A place from the worldwide list: stored with its coordinates, zone and names, so nothing needs looking up later. */
    fun choosePlace(g: com.noor.prayer.geo.GazPlace) = viewModelScope.launch {
        repo.setManualPlace(
            com.noor.app.data.KnownLocation(
                point = g.point, zoneId = g.zoneId, placeName = g.name, countryCode = g.countryCode, regionCode = g.region,
                fixedAtEpochMs = 0L, placeNameAr = g.nameAr, placeContext = g.admin1Name.takeIf { it.isNotBlank() && it != g.name },
                // (0.35) The country in Arabic: the gazetteer has the province in English only, and an English line
                // under an Arabic name was what the Arabic page showed.
                placeContextAr = com.noor.app.data.WorldStore.countryName(g.countryCode, true), precise = false,
            ),
        )
    }
    /**
     * (0.35, the owner: "when I click on refresh location now, it's like nothing happening ... no animation or no feedback")
     * "Refresh location now" is the home screen's locate button ([com.noor.app.data.Relocator]): a fresh position, never
     * a remembered one, named and saved; while it looks the row turns, and its answer is written under it.
     */
    val locating: StateFlow<Boolean> = container.relocator.running
    /** (0.35 bug hunt) The answers to Settings' own searches only: one asked from the home screen is said there. */
    val located: StateFlow<com.noor.app.data.Relocator.Event?> = container.relocator.last
        .map { e -> e?.takeIf { it.asker == com.noor.app.data.Relocator.Asker.SETTINGS } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun refreshLocation() { container.scope.launch { runCatching { container.relocator.run(com.noor.app.data.Relocator.Asker.SETTINGS) } } }
    /** An answer the screen itself knows (Android's dialog refused, or refused for good). */
    fun locateAnswer(o: com.noor.app.data.Relocator.Outcome) = container.relocator.post(o, asker = com.noor.app.data.Relocator.Asker.SETTINGS)
    fun currentPlace(): com.noor.app.data.ResolvedPlace? = settings.value?.let { com.noor.app.data.PrayerProvider.place(it) }
    fun locationServicesOn() = container.location.servicesOn()
    fun setBackgroundUpdates(on: Boolean) = viewModelScope.launch {
        repo.setBackgroundUpdates(on)
        LocationWorker.sync(getApplication(), on && container.location.hasBackgroundPermission())
    }
    fun setProfile(id: String?) = viewModelScope.launch { repo.setProfile(id) }
    fun setAsr(s: AsrSchool?) = viewModelScope.launch { repo.setAsrSchool(s) }
    fun setHighLatitude(r: HighLatitudeRule) = viewModelScope.launch { repo.setHighLatitudeRule(r) }
    fun setOffset(p: Prayer, m: Int) = viewModelScope.launch { repo.setOffset(p, m) }
    /** (0.35 bug hunt) A step of the stepper, from the value stored (two quick taps are two steps, never one). */
    fun stepOffset(p: Prayer, delta: Int) = viewModelScope.launch { repo.stepOffset(p, delta) }
    fun resetOffsets() = viewModelScope.launch { repo.resetOffsets() }
    fun setNumerals(n: Numerals) = viewModelScope.launch { repo.setNumerals(n) }
    fun setTimeFormat(t: TimeFormat) = viewModelScope.launch { repo.setTimeFormat(t) }
    fun setTheme(t: ThemeMode) = viewModelScope.launch { repo.setTheme(t) }
    fun setHijriAdjust(d: Int) = viewModelScope.launch { repo.setHijriAdjust(d) }
    /** (0.35 bug hunt) As [stepOffset], for the Hijri date. */
    fun stepHijriAdjust(delta: Int) = viewModelScope.launch { repo.stepHijriAdjust(delta) }
    fun setStatusNotification(on: Boolean) = viewModelScope.launch { repo.setStatusNotification(on) }
    fun setStatusBarChip(on: Boolean) = viewModelScope.launch { repo.setStatusBarChip(on) }
    fun setScenery(v: com.noor.app.data.Scenery) = viewModelScope.launch { repo.setScenery(v) }
    fun setSkyGraphics(v: com.noor.app.data.SkyGraphics) = viewModelScope.launch { repo.setSkyGraphics(v) }
    fun setSeasons(on: Boolean) = viewModelScope.launch { repo.setSeasons(on) }
    fun setTrueStars(on: Boolean) = viewModelScope.launch { repo.setTrueStars(on) }
    fun setFahrenheit(on: Boolean) = viewModelScope.launch { repo.setFahrenheit(on) }
    /** (0.36) Off forgets the weather kept on the phone. */
    fun setRealWeather(on: Boolean) = viewModelScope.launch {
        repo.setRealWeather(on)
        val app = getApplication<android.app.Application>() as com.noor.app.NoorApplication
        if (!on) app.container.weather.clear()
        // (0.36 official warnings) The warnings and official forecasts kept go too.
        if (!on) { com.noor.app.weather.OfficialWarnings.clear(app); com.noor.app.weather.OfficialForecasts.clear(app) }
        if (!on) com.noor.app.weather.FogRepository.of(app).clear()   // (0.36 fog: the station forecast and the airports' reports)
        if (!on) com.noor.app.weather.PlaceForecasts.of(app).clear()   // (Plan 036 places) the added places' weather and the ensembles
        com.noor.app.weather.WeatherGlance.switched(app, on) // (0.36 glance) the Weather widget and the watch
    }
    fun setSunPathShown(on: Boolean) = viewModelScope.launch { repo.setSunPathShown(on) }
    fun setVibration(on: Boolean) = viewModelScope.launch { repo.setVibration(on) }
    fun completeOnboarding() = viewModelScope.launch { repo.setOnboardingDone() }
    /** Prayer alerts on or off (0.15: offered by the welcome page; the Adhan tab holds the rest). */
    fun setAlertsEnabled(on: Boolean) = viewModelScope.launch { repo.updateAlerts { it.copy(enabled = on) } }

    fun setLanguage(l: Language) = viewModelScope.launch {
        repo.setLanguage(l)
        AppCompatDelegate.setApplicationLocales(
            if (l == Language.SYSTEM) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(l.tag),
        )
        // Rename Noor's notification categories in Android's settings to the new language.
        com.noor.alerts.AlertNotifications.ensureChannels(getApplication())
        // (0.35) The saved places named in the new language where they have no name in it yet (bug hunt E3: a place named
        // while the app was in English stayed English after the switch to Arabic).
        val lang = com.noor.prayer.text.Langs.of(l.tag, android.content.res.Resources.getSystem().configuration.locales[0])
        container.scope.launch { runCatching { container.location.nameIn(lang) } }
    }
}
