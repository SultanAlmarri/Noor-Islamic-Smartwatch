package com.noor.alerts

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager

/**
 * (0.33) Whether a sound played on this device can be heard at all. Some Wear OS watches have no speaker: there the
 * Adhan "played" (its notification said so) into nothing, and unless the wearer had turned vibration on, the prayer
 * passed without a sign. On such a device the Adhan vibrates as well, whatever the vibration setting.
 *
 * A device counts as silent only when it says so plainly: every output it lists is one nobody hears from a wrist or a
 * table (the earpiece, the telephone line), or it is a watch that lists none and does not declare audio output. A
 * speaker, or headphones of any kind (a watch plays to Bluetooth headphones), and the Adhan sounds as before: nothing
 * changes on a phone, or on a watch with a speaker.
 */
internal object AudioOutputs {

    fun silentDevice(context: Context): Boolean = runCatching {
        val pm = context.packageManager
        val am = context.getSystemService(AudioManager::class.java) ?: return false
        silent(am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type },
            pm.hasSystemFeature(PackageManager.FEATURE_AUDIO_OUTPUT), pm.hasSystemFeature(PackageManager.FEATURE_WATCH))
    }.getOrDefault(false)

    /** [outputs]: the types of the output devices Android lists ([AudioDeviceInfo.getType]). */
    internal fun silent(outputs: List<Int>, audioOutputFeature: Boolean, watch: Boolean): Boolean {
        if (outputs.any { it !in UNHEARD }) return false
        return outputs.isNotEmpty() || (watch && !audioOutputFeature)
    }

    /** Outputs that are not a speaker or headphones. (A type this list does not know counts as heard.) */
    private val UNHEARD = setOf(
        AudioDeviceInfo.TYPE_UNKNOWN, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE, AudioDeviceInfo.TYPE_TELEPHONY,
        AudioDeviceInfo.TYPE_FM, AudioDeviceInfo.TYPE_FM_TUNER, AudioDeviceInfo.TYPE_TV_TUNER, AudioDeviceInfo.TYPE_IP, AudioDeviceInfo.TYPE_BUS,
    )
}
