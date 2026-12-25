package com.noor.app.util

import android.app.LocaleManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.appcompat.app.AppLocalesMetadataHolderService

/**
 * (25 December 2026) Keeps the app's language at the first start after an install (Android 13 and newer).
 *
 * Android holds each app's language there, and on a new phone it brings it along before the app is first opened. AppCompat
 * (1.7.0, `syncLocalesToFramework`) hands the list it kept itself up to Android 12 to Android once in an installation,
 * unless Android already holds one; but it asks through a window, on a worker that is there before the first window: the
 * answer was "none", and its own empty list went over the user's language. Then it sets its mark, "handed over": this
 * component, enabled. So where Android does hold a language there is nothing to hand over, and the mark is set here,
 * before any window. Where it holds none, AppCompat does its work as before (a phone gone from Android 12 to 13).
 *
 * The mark is asked first: every later start costs that one question. No start may fail by any of it.
 */
internal fun keepLanguageAtFirstStart(app: Context) {
    if (Build.VERSION.SDK_INT < 33) return
    runCatching {
        val mark = ComponentName(app, AppLocalesMetadataHolderService::class.java)
        if (app.packageManager.getComponentEnabledSetting(mark) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return
        if (app.getSystemService(LocaleManager::class.java).applicationLocales.isEmpty) return
        app.packageManager.setComponentEnabledSetting(mark, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
    }
}
