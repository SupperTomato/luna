package dev.hermeskotlin.ui.chat

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import dev.hermeskotlin.ui.launchPicker
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.android_attach_no_camera
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.io.File

/** One permission request and one output per capture, even across a second tap or activity recreation. */
@Composable
internal fun rememberSystemCameraCapture(
    context: Context,
    contract: ActivityResultContract<Uri, Boolean>,
    denied: StringResource,
    failure: StringResource,
    newFile: () -> File,
    onError: (String) -> Unit,
    onSaved: (File) -> Unit,
): () -> Unit {
    val scope = rememberCoroutineScope()
    val failed by rememberUpdatedState(onError)
    var asking by rememberSaveable { mutableStateOf(false) }
    var output by rememberSaveable { mutableStateOf<String?>(null) }

    fun report(reason: StringResource) {
        scope.launch { failed(getString(reason)) }
    }

    val camera = rememberLauncherForActivityResult(contract) { saved ->
        val file = output?.let(::File) ?: return@rememberLauncherForActivityResult
        output = null
        if (saved && file.length() > 0L) onSaved(file) else {
            file.delete()
            if (saved) report(failure) // RESULT_OK with no usable output isn't a cancellation.
        }
    }

    fun launch() {
        val file = try {
            newFile()
        } catch (_: Exception) {
            return report(failure)
        }
        output = file.absolutePath
        try {
            camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.attachments", file))
        } catch (_: Exception) {
            output = null
            file.delete()
            report(Res.string.android_attach_no_camera)
        }
    }

    // Luna declares CAMERA, so Android requires it even when another app takes the picture.
    fun allowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!asking) return@rememberLauncherForActivityResult
        asking = false
        if (granted && allowed()) launch() else report(denied)
    }
    fun start() {
        if (asking || output != null) return
        if (allowed()) return launch()
        asking = true
        permission.launchPicker(Manifest.permission.CAMERA) {
            asking = false
            report(denied)
        }
    }
    return remember { ::start }
}
