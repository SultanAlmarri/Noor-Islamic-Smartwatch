package com.noor.wear.data

import android.content.Context
import com.noor.prayer.geo.Gazetteer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private const val DONE = "place_names_1226"

/**
 * (26 December 2026) As on the phone (com.noor.app.data.namesOfToday): the place chosen on the watch itself takes the name
 * the offline list has today. One picked from the list is known by its very point ([Gazetteer.at]); one the watch found by
 * its own position was named after a place near it, and is looked for there. Once on a watch, and the list is not loaded
 * where the watch has no place of its own.
 */
internal suspend fun namesOfToday(context: Context, config: ConfigRepository, list: suspend () -> Gazetteer) {
    val prefs = context.getSharedPreferences("noor_migrations", 0)
    if (prefs.getBoolean(DONE, false)) return
    config.state.first().setup?.place?.let { old ->
        val rows = withContext(Dispatchers.Default) { list().let { if (old.fromGps) it.namedNear(old.point, old.nameEn, old.nameAr) else it.at(old.point) } }
        val today = rows.fold(old) { s, p -> p.namesToday(s.nameEn, s.nameAr).let { (en, ar) -> s.copy(nameEn = en ?: s.nameEn, nameAr = ar) } }
        if (today != old) config.placeFound(old, today)
    }
    prefs.edit().putBoolean(DONE, true).apply()
}
