package com.noor.app.data

import android.content.Context
import com.noor.app.weather.SavedPlacesStore
import com.noor.prayer.geo.GazPlace
import com.noor.prayer.geo.Gazetteer

private const val DONE = "place_names_1226"

/**
 * (26 December 2026) The names of the offline list were mended (tools/geo/names.py: "City of Milford (balance)" is "City of
 * Milford" now, a Persian or a Uyghur "Arabic" name is none), and a place saved before holds its own copy of the old one. It
 * takes the list's name of today.
 *
 * Which place it is, its point says: one chosen from the list, for the prayer times or for the weather, is saved with the
 * list's own point, which its id is made of ([Gazetteer.at]). The last position was named after a place near it, and is
 * looked for there. The text only tells whether the name is the list's own of before; one the phone's place-name service
 * gave is never touched ([GazPlace.namesToday]). Points, ids, zones and the order of the places stay.
 *
 * Once on a phone (remembered in "noor_migrations"), and the list is not loaded where no place is saved.
 */
internal suspend fun namesOfToday(context: Context, settings: SettingsRepository, weather: SavedPlacesStore, list: suspend () -> Gazetteer) {
    val prefs = context.getSharedPreferences("noor_migrations", 0)
    if (prefs.getBoolean(DONE, false)) return
    val s = settings.current()
    weather.load()
    if (s.manualPlace != null || s.lastLocation != null || weather.places.value.isNotEmpty()) {
        val g = list()
        fun KnownLocation.today(rows: List<GazPlace>) = rows.fold(this) { k, p -> p.namesToday(k.placeName, k.placeNameAr).let { (en, ar) -> k.copy(placeName = en, placeNameAr = ar) } }
        s.manualPlace?.let { m -> m.today(g.at(m.point)).takeIf { it != m }?.let { settings.renameManualPlace(m, it) } }
        s.lastLocation?.let { l -> l.today(g.namedNear(l.point, l.placeName, l.placeNameAr)).takeIf { it != l }?.let { settings.renameLocation(l, it) } }
        weather.rename { w -> g.at(w.point).fold(w) { x, p -> p.namesToday(x.nameEn, x.nameAr).let { (en, ar) -> x.copy(nameEn = en ?: x.nameEn, nameAr = ar) } } }
    }
    prefs.edit().putBoolean(DONE, true).apply()
}
