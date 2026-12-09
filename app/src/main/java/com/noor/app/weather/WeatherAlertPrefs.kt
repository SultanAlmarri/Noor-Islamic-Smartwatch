package com.noor.app.weather

import android.content.Context

/**
 * (0.36, weather alerts) The choices of Settings → Real weather → Weather alerts: on or off (off until turned on), and
 * which kinds (all, until some are turned off). Kept in a small file of their own, with what was notified
 * ([WeatherAlerts.Record]), so the app's main settings are not touched.
 */
data class AlertChoices(val enabled: Boolean = false, val kinds: Set<AlertKind> = AlertKind.entries.toSet())

object WeatherAlertPrefs {
    private const val FILE = "minhad_wx_alerts"
    private const val ON = "on"
    private fun kindKey(k: AlertKind) = "kind_" + k.name
    private fun recordKey(k: AlertKind) = "rec_" + k.name

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun read(context: Context): AlertChoices {
        val p = prefs(context)
        return AlertChoices(p.getBoolean(ON, false), AlertKind.entries.filter { p.getBoolean(kindKey(it), true) }.toSet())
    }

    fun write(context: Context, c: AlertChoices) {
        prefs(context).edit().apply {
            putBoolean(ON, c.enabled)
            AlertKind.entries.forEach { putBoolean(kindKey(it), it in c.kinds) }
        }.apply()
    }

    fun records(context: Context): Map<AlertKind, WeatherAlerts.Record> {
        val p = prefs(context)
        return AlertKind.entries.mapNotNull { k -> WeatherAlerts.Record.decode(k, p.getString(recordKey(k), null))?.let { k to it } }.toMap()
    }

    /**
     * (Bug hunt) The official warnings whose notifications are up: the warning's id and its notification's id, so each
     * can be taken down once the warning is no longer in force at the place.
     */
    fun official(context: Context): Map<String, Int> =
        prefs(context).getStringSet(OFFICIAL, emptySet()).orEmpty().mapNotNull { e ->
            val nid = e.substringBefore(' ').toIntOrNull() ?: return@mapNotNull null
            e.substringAfter(' ', "").takeIf { it.isNotEmpty() }?.let { it to nid }
        }.toMap()

    fun saveOfficial(context: Context, posted: Map<String, Int>) {
        prefs(context).edit().putStringSet(OFFICIAL, posted.map { (wid, nid) -> "$nid $wid" }.toSet()).commit()
    }
    private const val OFFICIAL = "official_posted"

    fun saveRecords(context: Context, records: Map<AlertKind, WeatherAlerts.Record>) {
        prefs(context).edit().apply {
            AlertKind.entries.forEach { k -> records[k]?.let { putString(recordKey(k), it.encode()) } ?: remove(recordKey(k)) }
        }.commit()
    }
}
