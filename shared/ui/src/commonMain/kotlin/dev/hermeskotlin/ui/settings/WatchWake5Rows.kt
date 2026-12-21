package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Listen4WakeEngineChoice
import dev.hermeskotlin.core.voice.handsfree.*
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.chat.formatBytes
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Voice › Voice chat › Wake phrase on the watch › Watch listens with (watchwake5): the watch's own
 * recognizer (the default) or listen4's keyword model, which this phone downloads when picked, after asking, and
 * sends to the watch (core wear/WatchWake5Phone.kt). Shown under the watch's wake phrase while it's on, in builds with
 * the keyword model (`full`). Starts with its own divider.
 */
@Composable
internal fun WatchWake5ListenWithRow(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    pack: HandsFreeModelPack? = rememberListen4KeywordPack(),
) {
    if (!settings.watchWakePhrase || pack == null) return
    val state by pack.state.collectAsState()
    var asking by remember { mutableStateOf(false) }
    val keyword = settings.watchWakeListenWith == Listen4WakeEngineChoice.KeywordModel
    val labels = mapOf(
        Listen4WakeEngineChoice.Recognizer to stringResource(Res.string.listen4_engine_recognizer),
        Listen4WakeEngineChoice.KeywordModel to stringResource(Res.string.listen4_engine_keyword),
    )
    val modelName = stringResource(Res.string.watchwake5_model_title)
    Divider()
    Field(
        stringResource(Res.string.watchwake5_listen_title),
        detail = if (keyword) stringResource(Res.string.watchwake5_keyword_detail, formatBytes(pack.spec.totalBytes))
        else stringResource(Res.string.watchwake5_recognizer_detail),
    ) {
        SegmentedControl(
            options = Listen4WakeEngineChoice.entries,
            selected = settings.watchWakeListenWith,
            onSelect = { picked ->
                // Nothing downloads until the download is agreed to, with its size shown.
                val needsDownload = state == HandsFreePackState.NotInstalled || state is HandsFreePackState.Failed
                if (picked == Listen4WakeEngineChoice.KeywordModel && needsDownload) asking = true
                else onUpdate { it.copy(watchWakeListenWith = picked) }
            },
            optionLabel = { labels.getValue(it) },
        )
    }
    if (keyword) {
        if (state == HandsFreePackState.NotInstalled) {
            Text(
                stringResource(Res.string.watchwake5_needs_model),
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                style = Theme[typography][bodySmall],
                color = Theme[colors][warning],
            )
        } else {
            Divider()
            WakeListening3PackRow(
                pack = pack,
                title = modelName,
                about = stringResource(Res.string.listen4_model_detail, formatBytes(pack.spec.totalBytes)),
                // The phone's own keyword listening needs it too: without it both go back to the recognizer.
                onDeleted = {
                    onUpdate {
                        it.copy(
                            watchWakeListenWith = Listen4WakeEngineChoice.Recognizer,
                            listen4 = it.listen4.copy(wakeEngine = Listen4WakeEngineChoice.Recognizer, callCommands = false),
                        )
                    }
                },
            )
        }
    }
    WakeListening3DownloadDialog(pack, if (asking) modelName else null, onDismiss = { asking = false }) {
        pack.download()
        onUpdate { it.copy(watchWakeListenWith = Listen4WakeEngineChoice.KeywordModel) }
        asking = false
    }
}
