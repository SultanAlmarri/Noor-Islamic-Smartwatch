package com.noor.app.util

import android.app.LocaleManager
import android.content.Intent
import android.content.res.Resources
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import com.noor.app.NoorApplication
import com.noor.app.data.Language
import com.noor.prayer.text.Langs
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One at a time: the widgets' and the notification's receivers get the same message, each on a thread of its own. */
private val following = Mutex()

/**
 * Whether [i] says that the language Android holds for Minhad alone was changed (its page "App languages", Android 13 and
 * newer): LOCALE_CHANGED to Minhad's package with its new list, an empty one for "as the phone". The same message without
 * a list is the phone's own language: Android may hold none for Minhad then (gone from 12 to 13, not opened since:
 * [keepLanguageAtFirstStart]), and following that would lose the language chosen in Minhad.
 */
internal fun saysMinhadsLanguage(i: Intent, packageName: String): Boolean = Build.VERSION.SDK_INT >= 33 &&
    i.action == Intent.ACTION_LOCALE_CHANGED && i.hasExtra(Intent.EXTRA_LOCALE_LIST) && i.getStringExtra(Intent.EXTRA_PACKAGE_NAME) == packageName

/**
 * Minhad's stored language follows the one Android holds for it, so that the widgets, the notifications and the watch
 * speak it too: when a screen comes to the front, and (25 December 2026) as soon as Android says it was changed on its own
 * page, Minhad not opened: until then they kept the old one. What Android holds is read here, not taken from the message:
 * of two changes in a row the last one stands. Nothing is done where they agree already (a change in Minhad's settings
 * writes both).
 */
internal suspend fun followAndroidsLanguage(app: NoorApplication): Unit = following.withLock {
    val held = if (Build.VERSION.SDK_INT >= 33) app.getSystemService(LocaleManager::class.java).applicationLocales[0]
        else AppCompatDelegate.getApplicationLocales()[0]
    // (0.34: by the language a tag names, so Indonesian's "in" and "id" are one.)
    val named = Langs.byTag(held?.language)
    val lang = Language.entries.firstOrNull { named != null && it.lang == named } ?: Language.SYSTEM
    val container = app.container
    if (container.settings.current().language == lang) return@withLock Unit
    // (Not saved, the phone's storage full: it ends here, and is followed when a screen next comes to the front.)
    container.settings.setLanguage(lang, chosen = false)
    com.noor.alerts.AlertNotifications.ensureChannels(app)
    // (Bug hunt, 10 December 2026) The saved places named in the new language too, as a change in Minhad's settings does
    // (they stayed in the old one).
    val l = Langs.of(lang.tag, Resources.getSystem().configuration.locales[0])
    container.scope.launch { runCatching { container.location.nameIn(l) } }
    Unit
}
