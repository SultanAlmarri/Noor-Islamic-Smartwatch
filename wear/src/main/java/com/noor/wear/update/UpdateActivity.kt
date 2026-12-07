package com.noor.wear.update

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Text
import com.noor.prayer.WatchUpdate
import com.noor.wear.NoorWearApp
import com.noor.wear.R
import com.noor.wear.WearText
import com.noor.wear.data.StatusPublisher
import com.noor.wear.ui.Footnote
import com.noor.wear.ui.Header
import com.noor.wear.ui.Ink
import com.noor.wear.ui.NoorList
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.PageScaffold
import com.noor.wear.ui.PrimaryButton
import com.noor.wear.ui.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** (0.35) What the update screen shows. */
enum class UpdateView {
    /** Nothing waiting: Minhad is as the phone last sent it. */
    NOTHING,
    /** Android needs the user's leave for Minhad to install apps (its own updates), once. */
    CONSENT,
    /** Ready: one button installs it. */
    READY,
    /** With Android's installer. */
    INSTALLING,
    /** Did not install; can be tried again. */
    FAILED,
    /** Not a newer Minhad from the phone: thrown away. */
    REFUSED;

    companion object {
        fun of(state: String?, waiting: Boolean, canInstall: Boolean): UpdateView = when {
            state == WatchUpdate.REFUSED -> REFUSED
            state == WatchUpdate.INSTALLING -> INSTALLING
            !waiting -> NOTHING
            !canInstall -> CONSENT
            state == WatchUpdate.FAILED -> FAILED
            else -> READY
        }
    }
}

/**
 * (0.35) Minhad's update screen on the watch (noor://update, opened from the phone or from the update's notification):
 * one button for whatever the update needs. "Allow" opens Android's own "Install unknown apps" page for Minhad (the
 * only way an app may be given that leave); back from it, the update installs at once.
 */
class UpdateActivity : ComponentActivity() {
    private var view by mutableStateOf(UpdateView.NOTHING)
    private var installed by mutableStateOf("")
    private var autoConfirmed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installed = runCatching { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() }.getOrDefault("")
        val repo = (application as NoorWearApp).config
        setContent {
            val config by repo.config.collectAsState(initial = null)
            NoorWearTheme(config) { t ->
                NoorScaffold { UpdateScreen(view, installed, t, ::act) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        shown = true
        refresh(afterConsent = true)
    }

    override fun onPause() { shown = false; super.onPause() }

    private fun refresh(afterConsent: Boolean = false) {
        lifecycleScope.launch {
            val (st, waiting, can) = withContext(Dispatchers.IO) {
                Triple(ApkUpdate.status(this@UpdateActivity), ApkUpdate.waiting(this@UpdateActivity), packageManager.canRequestPackageInstalls())
            }
            view = UpdateView.of(st.state, waiting, can)
            when {
                // Back from Android's page with the leave given: install now (that is what the user came for).
                afterConsent && view == UpdateView.READY && st.state == WatchUpdate.CONSENT -> install()
                // Opened from "Confirm the update": Android's confirmation, once.
                view == UpdateView.READY && st.state == WatchUpdate.CONFIRM && !autoConfirmed && ApkUpdate.confirm != null -> {
                    autoConfirmed = true; confirm()
                }
            }
        }
    }

    private fun act() {
        when (view) {
            UpdateView.CONSENT -> allow()
            UpdateView.READY, UpdateView.FAILED -> if (!confirm()) install()
            else -> finish()
        }
    }

    private fun allow() {
        val page = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
        try { startActivity(page) } catch (_: ActivityNotFoundException) {
            // A watch without that page: Minhad's page in the settings.
            runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }
        }
    }

    /** Shows the confirmation Android asked for, if it is still waiting. */
    private fun confirm(): Boolean {
        val c = ApkUpdate.confirm ?: return false
        if (ApkUpdate.status(this).state != WatchUpdate.CONFIRM) return false
        ApkUpdate.confirm = null
        return runCatching { startActivity(c) }.isSuccess
    }

    private fun install() {
        view = UpdateView.INSTALLING
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { ApkUpdate.install(this@UpdateActivity) }
            StatusPublisher.publish(this@UpdateActivity)
            refresh()
        }
    }

    companion object {
        /** Whether the update screen is in front (Android's confirmation may then open at once). */
        @Volatile var shown = false
    }
}

/** The update screen's content: a title, what is happening, and one button. */
@Composable
fun UpdateScreen(view: UpdateView, installed: String, t: WearText, act: () -> Unit) {
    val list = rememberScalingLazyListState(initialCenterItemIndex = 0)
    PageScaffold(list) {
        NoorList(list) {
            item { Header(stringResource(R.string.upd_title)) }
            item {
                val body = when (view) {
                    UpdateView.NOTHING -> stringResource(R.string.upd_current, t.digits(installed))
                    UpdateView.CONSENT -> stringResource(R.string.upd_consent)
                    UpdateView.READY -> stringResource(R.string.upd_ready)
                    UpdateView.INSTALLING -> stringResource(R.string.upd_installing)
                    UpdateView.FAILED -> stringResource(R.string.upd_failed)
                    UpdateView.REFUSED -> stringResource(R.string.upd_refused)
                }
                Text(body, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), style = Type.detail, color = Ink, textAlign = TextAlign.Center)
            }
            when (view) {
                UpdateView.CONSENT -> {
                    item { PrimaryButton(stringResource(R.string.upd_allow), act) }
                    item { Footnote(stringResource(R.string.upd_allow_how)) }
                }
                UpdateView.READY -> item { PrimaryButton(stringResource(R.string.upd_install), act) }
                UpdateView.FAILED -> item { PrimaryButton(stringResource(R.string.upd_try_again), act) }
                UpdateView.INSTALLING -> Unit
                UpdateView.NOTHING, UpdateView.REFUSED -> item { Footnote(stringResource(R.string.upd_from_phone)) }
            }
        }
    }
}
