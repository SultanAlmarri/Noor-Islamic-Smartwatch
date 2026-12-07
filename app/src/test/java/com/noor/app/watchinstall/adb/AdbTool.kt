package com.noor.app.watchinstall.adb

import java.io.File
import java.util.Properties
import java.util.concurrent.TimeUnit

/** The SDK's own adb program, for the tests that check Minhad's adb against it (skipped where there is no SDK). */
internal object AdbTool {
    val binary: File? by lazy {
        val dirs = listOfNotNull(
            System.getenv("ANDROID_HOME"), System.getenv("ANDROID_SDK_ROOT"),
            listOf(File("local.properties"), File("../local.properties")).firstOrNull { it.isFile }
                ?.let { f -> Properties().apply { f.inputStream().use { load(it) } }.getProperty("sdk.dir") },
        )
        dirs.map { File(it, "platform-tools/adb") }.firstOrNull { it.canExecute() }
    }

    /** Runs adb with its own home and server port, so nothing of the machine's adb (keys, server) is touched. */
    fun run(home: File, port: Int, vararg args: String, timeoutS: Long = 60): Pair<Int, String> {
        val p = ProcessBuilder(listOf(binary!!.absolutePath) + args).redirectErrorStream(true).apply {
            environment()["HOME"] = home.absolutePath
            environment()["ANDROID_USER_HOME"] = File(home, ".android").absolutePath
            environment()["ANDROID_ADB_SERVER_PORT"] = port.toString()
            environment()["ADB_MDNS"] = "0"
        }.start()
        val out = StringBuilder()
        val reader = Thread { out.append(p.inputStream.bufferedReader().readText()) }.apply { start() }
        if (!p.waitFor(timeoutS, TimeUnit.SECONDS)) { p.destroyForcibly(); reader.join(2000); return -1 to "timed out: $out" }
        reader.join(2000)
        return p.exitValue() to out.toString()
    }

    fun freePort(): Int = java.net.ServerSocket(0).use { it.localPort }
}
