package com.noor.app.ui.watch.studio

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.Slot

/** What the editor can do; the screen itself holds no state of the design, so every state renders in tests. */
class StudioActions(
    val edit: ((FaceDesign) -> FaceDesign) -> Unit = {},
    val undo: () -> Unit = {},
    val redo: () -> Unit = {},
    val select: (Slot?) -> Unit = {},
    val ambient: (Boolean) -> Unit = {},
    val use: (FaceDesign) -> Unit = {},
    val save: (String) -> Unit = {},
    val delete: (String) -> Unit = {},
    val send: () -> Unit = {},
    /** 0.33: a saved design's new name; and a deleted one put back ("Undo"). */
    val rename: (String, String) -> Unit = { _, _ -> },
    val restore: (FaceDesign) -> Unit = {},
)

/**
 * Minhad Studio, the watch-face editor (0.18; made again in 0.33: [StudioHome], two modes round one watch). This is its
 * door: the view model's state, and the watch as the phone sees it now, handed to the page.
 */
@Composable
fun StudioScreen(contentPadding: PaddingValues, onBack: () -> Unit, vm: StudioViewModel = viewModel(), startCustomising: Boolean = false) {
    val s by vm.state.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val watches by vm.watches.collectAsStateWithLifecycle()
    StudioHome(
        contentPadding, s, config, studioStatus(s, watches), watchLink(watches),
        StudioActions(vm::edit, vm::undo, vm::redo, vm::select, vm::ambient, vm::use, vm::save, vm::delete, { vm.send() }, vm::rename, vm::restore),
        onBack, startCustomising = startCustomising, doneLeaves = startCustomising,
    )
}
