package com.noor.wear.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.noor.prayer.WatchReport
import com.noor.wear.NoorWearApp
import com.noor.wear.data.StatusPublisher
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: WearViewModel by viewModels()

    /** A screen to open: from a tile, a complication, or the phone (noor://face/activate). */
    private var pending by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) pending = intent.destination()
        val repo = (application as NoorWearApp).config
        lifecycleScope.launch {
            // Catch up with anything the phone published while this app was not running, then report back.
            repo.pullFromDataLayer()
            StatusPublisher.publish(this@MainActivity)
        }
        setContent { NoorWearNav(vm, pending) { pending = null } }
    }

    /**
     * (25 December 2026) Opened or come back to: the Adhan's alarms are put right too, a second after the first picture is
     * there (the second frame begins when the first has been drawn): a start still at work would be slowed by it.
     */
    override fun onStart() {
        super.onStart()
        val repo = (application as NoorWearApp).config
        lifecycleScope.launch {
            awaitFrame(); awaitFrame()
            delay(1_000)
            repo.alarmsRight()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pending = intent.destination()
    }

    private fun Intent?.destination(): String? = when {
        this == null -> null
        dataString == WatchReport.LINK_ACTIVATE_FACE -> Dest.FACE
        dataString == WatchReport.LINK_STUDIO -> Dest.FACES
        // (Bug hunt, 11 December 2026) Dest.HOME too: the tiles' "All times", the next prayer's and the weather's
        // complications ask for the home screen. Until then it was ignored, and the app came back on whatever page it was
        // left on (seen on a Wear OS emulator: "All times" opened Settings → Language).
        else -> getStringExtra(EXTRA_DEST)?.takeIf { it in Dest.external || it == Dest.HOME }
    }

    companion object {
        const val EXTRA_DEST = "com.noor.wear.DEST"

        /** Opens the app on [dest] (one of [Dest.external]). */
        fun intent(context: Context, dest: String): Intent =
            Intent(context, MainActivity::class.java).putExtra(EXTRA_DEST, dest).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
