package com.noor.app.ui.watch.studio

import android.content.Context
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.noor.app.R
import com.noor.face.FaceFonts
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceTemplates
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Minhad Studio on the phone (0.18): the design being edited (kept between visits), the user's saved designs, and
 * sending one to the watch over the Data Layer ([FaceDesign.PATH]), where the studio face redraws with it at once.
 */
class StudioRepository(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("minhad_studio", Context.MODE_PRIVATE)

    var draft: FaceDesign
        get() = FaceDesign.decode(prefs.getString(KEY_DRAFT, null)) ?: FaceTemplates.DEFAULT
        set(v) { prefs.edit().putString(KEY_DRAFT, v.encode()).apply() }

    /** The user's own designs, newest first. */
    fun saved(): List<FaceDesign> = prefs.getString(KEY_IDS, "").orEmpty().split(',').filter { it.isNotBlank() }
        .mapNotNull { id -> FaceDesign.decode(prefs.getString("d.$id", null)) }

    /** Saves [d] under its id (a new id when it is a template or unsaved), and returns it as saved. */
    fun save(d: FaceDesign, name: String): FaceDesign {
        // (0.33: never the id of another saved design, were two saved in the same millisecond.)
        val id = d.id.takeIf { it.startsWith("my_") }
            ?: generateSequence(System.currentTimeMillis()) { it + 1 }.map { "my_" + it.toString(36) }.first { !prefs.contains("d.$it") }
        val out = d.copy(id = id, name = name.take(40))
        val ids = listOf(id) + prefs.getString(KEY_IDS, "").orEmpty().split(',').filter { it.isNotBlank() && it != id }
        // (Designs beyond the most kept are removed with their entry, not left behind in storage.)
        prefs.edit().putString("d.$id", out.encode()).putString(KEY_IDS, ids.take(MAX_SAVED).joinToString(","))
            .apply { ids.drop(MAX_SAVED).forEach { remove("d.$it") } }.apply()
        return out
    }

    /** (0.33) A saved design's new name, in place (its order among the saved does not change); false if there is none. */
    fun rename(id: String, name: String): Boolean {
        val d = FaceDesign.decode(prefs.getString("d.$id", null)) ?: return false
        val e = prefs.edit().putString("d.$id", d.copy(name = name.take(40)).encode())
        FaceDesign.decode(prefs.getString("k.$id", null))?.let { e.putString("k.$id", it.copy(name = name.take(40)).encode()) }
        e.apply()
        return true
    }

    /**
     * (0.33) Designs with changes that were not saved when they were left for another ([StudioViewModel.use]): each
     * under its own id, so the gallery shows it as it was left and nothing is lost by looking at another face.
     */
    fun kept(): Map<String, FaceDesign> = prefs.getString(KEY_KEPT, "").orEmpty().split(',').filter { it.isNotBlank() }
        .mapNotNull { id -> FaceDesign.decode(prefs.getString("k.$id", null))?.let { id to it } }.toMap()

    fun keep(d: FaceDesign) {
        val ids = (listOf(d.id) + prefs.getString(KEY_KEPT, "").orEmpty().split(',').filter { it.isNotBlank() && it != d.id })
        prefs.edit().putString("k.${d.id}", d.encode()).putString(KEY_KEPT, ids.take(MAX_KEPT).joinToString(","))
            .apply { ids.drop(MAX_KEPT).forEach { remove("k.$it") } }.apply()
    }

    fun forget(id: String) {
        val ids = prefs.getString(KEY_KEPT, "").orEmpty().split(',').filter { it.isNotBlank() }
        if (id !in ids) return
        prefs.edit().remove("k.$id").putString(KEY_KEPT, ids.filter { it != id }.joinToString(",")).apply()
    }

    fun delete(id: String) {
        val ids = prefs.getString(KEY_IDS, "").orEmpty().split(',').filter { it.isNotBlank() && it != id }
        prefs.edit().remove("d.$id").putString(KEY_IDS, ids.joinToString(",")).apply()
    }

    /** 0.32: the editor's hint has done its work (a place was opened, or something changed): it is not shown again. */
    var hinted: Boolean
        get() = prefs.getBoolean(KEY_HINTED, false)
        set(v) { prefs.edit().putBoolean(KEY_HINTED, v).apply() }

    /** When the design now on the watch was sent (the watch reports the same stamp back), or null. */
    val lastSentAt: Long? get() = prefs.getLong(KEY_SENT, 0L).takeIf { it > 0L }

    /** (0.33) The design that was sent then, so "changed since" is known in a later visit too. */
    val lastSentDesign: FaceDesign? get() = FaceDesign.decode(prefs.getString(KEY_SENT_DESIGN, null))

    /**
     * Publishes [d] to the watches: delivered at once to a watch in reach, otherwise when it next connects. The stamp
     * makes sending the same design again a change the watch receives.
     */
    suspend fun send(d: FaceDesign): Long? = runCatching {
        // (0.33) A phone without Google Play services has no watch to send to.
        if (!com.noor.app.data.PlayServices.available(app)) return null
        val at = System.currentTimeMillis()
        val req = PutDataMapRequest.create(FaceDesign.PATH).apply {
            dataMap.putString(FaceDesign.KEY, d.encode()); dataMap.putLong(FaceDesign.KEY_AT, at)
        }.asPutDataRequest().setUrgent()
        withTimeoutOrNull(10_000) { Wearable.getDataClient(app).putDataItem(req).await() } ?: return null
        prefs.edit().putLong(KEY_SENT, at).putString(KEY_SENT_DESIGN, d.encode()).apply()
        at
    }.onFailure { Log.w("MinhadStudio", "could not send the design", it) }.getOrNull()

    companion object {
        private const val KEY_DRAFT = "draft"
        private const val KEY_IDS = "ids"
        private const val KEY_SENT = "sent_at"
        private const val KEY_HINTED = "hinted"
        private const val KEY_KEPT = "kept"
        private const val KEY_SENT_DESIGN = "sent_design"
        const val MAX_SAVED = 24
        /** The five presets, every saved design, and a few of the earlier presets. */
        const val MAX_KEPT = 40

        /** The phone's bundled typefaces: the same files the watch draws with. */
        fun fonts(context: Context): FaceFonts = runCatching {
            FaceFonts(
                ResourcesCompat.getFont(context, R.font.plex_arabic_light)!!, ResourcesCompat.getFont(context, R.font.plex_arabic_regular)!!,
                ResourcesCompat.getFont(context, R.font.plex_arabic_medium)!!, ResourcesCompat.getFont(context, R.font.reem_kufi)!!,
            )
        }.getOrDefault(FaceFonts.SYSTEM)
    }
}
