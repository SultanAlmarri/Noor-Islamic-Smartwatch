package com.noor.wear.update

/**
 * (0.35) Whether a watch app the phone sent may be installed over this one: the watch checks it before it gives it to
 * Android's installer, so a file that is not a newer Minhad signed with Minhad's key is never offered to the user.
 * (Android checks the signature again itself; this only spares the user a confirmation that would end in a refusal, and
 * refuses a file whose version is not the one announced.)
 */
object ApkCheck {
    /** What is known of an app: this one, or the one in the file. [signers]: the SHA-256 of each signing certificate. */
    data class App(val packageName: String, val versionCode: Long, val signers: Set<String>)

    enum class Verdict {
        OK,
        /** Android could not read the file as an app (cut short, or not an app). */
        UNREADABLE,
        /** Another app. */
        OTHER_APP,
        /** Minhad's name, another key: not from Minhad's builds. */
        OTHER_SIGNATURE,
        /** Not newer than the Minhad on this watch. */
        NOT_NEWER,
        /** Its version is not the one the phone announced. */
        NOT_ANNOUNCED,
    }

    /** [file]: what Android read from the file (null: nothing); [announced]: the version code the phone announced. */
    fun verdict(running: App, file: App?, announced: Long): Verdict = when {
        file == null -> Verdict.UNREADABLE
        file.packageName != running.packageName -> Verdict.OTHER_APP
        file.signers.isEmpty() || file.signers != running.signers -> Verdict.OTHER_SIGNATURE
        file.versionCode <= running.versionCode -> Verdict.NOT_NEWER
        file.versionCode != announced -> Verdict.NOT_ANNOUNCED
        else -> Verdict.OK
    }
}
