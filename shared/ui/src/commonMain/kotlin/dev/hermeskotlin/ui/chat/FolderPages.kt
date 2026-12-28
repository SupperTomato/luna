package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.hermeskotlin.core.files.GatewayFolders
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.icons.FolderGit2
import dev.hermeskotlin.designsystem.icons.FolderOpen
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.House
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.files.FilesDownloadsButton
import dev.hermeskotlin.ui.files.FilesManagedList
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.SubpageHeader
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * The files under a project's folder on the gateway, as a browser: it opens at the project's root, a folder steps
 * in, Back goes up one and closes at the root, and a file opens in the viewer. Read through the project's profile,
 * so another profile's file at the same path is not this one.
 */
@Composable
internal fun ProjectFilesPage(gateway: GatewayUrl, profile: String?, title: String, folder: String, onBack: () -> Unit) {
    val folders = koinInject<GatewayFolders>()
    val media = koinInject<MediaApi>()
    val scope = rememberCoroutineScope()
    val state = remember(gateway, profile, folder) { FolderBrowserState(folders, gateway, profile, folder, root = folder, scope = scope) }
    var viewing by remember { mutableStateOf<GatewayFile?>(null) }
    PlatformBackHandler(enabled = viewing == null) { if (!state.up()) onBack() }
    FolderPageFrame {
        // Upload, new folder, rename, move and delete there too (files/FilesManagerPage.kt).
        val manager = remember { org.koin.mp.KoinPlatform.getKoinOrNull()?.getOrNull<dev.hermeskotlin.core.files.FilesManagerApi>() }
        SubpageHeader(title, onBack = { if (!state.up()) onBack() }, actions = { if (manager != null) FilesDownloadsButton() })
        FolderPath(state.dir, state.root, onGo = state::go)
        val room = Modifier.weight(1f).fillMaxWidth()
        if (manager != null) {
            FilesManagedList(state, manager, gateway, profile, onFile = { viewing = GatewayFile(it.path) }, modifier = room)
        } else {
            FolderList(state, showFiles = true, onFile = { viewing = GatewayFile(it.path) }, modifier = room)
        }
    }
    viewing?.let { open ->
        GatewayFileViewer(
            open,
            onDismiss = { viewing = null },
            load = { media.fileLoad(gateway, it, profile) },
            download = { media.fileDownload(gateway, it, profile) },
            saver = remember(media, gateway, profile) { media.fileSaver(gateway, profile) },
        )
    }
}

/**
 * A folder on the gateway picked by browsing to it (Desktop's folder picker): a chat's working folder, or where a file is
 * to go, as [title] says. Under it where things are now ([current]); over the folders quick ways to the home folder, the
 * profile's default folder and the repository [current] is in; at the foot Use this folder, which hands the one shown to
 * [onPick]. Files are left out: only a folder can be picked.
 */
@Composable
internal fun WorkingFolderPicker(
    gateway: GatewayUrl,
    profile: String?,
    current: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(Res.string.portmedia_cwd_title),
) {
    val folders = koinInject<GatewayFolders>()
    val scope = rememberCoroutineScope()
    val state = remember(gateway, profile) { FolderBrowserState(folders, gateway, profile, current ?: "~/", root = null, scope = scope) }
    val defaultFolder by produceState<String?>(null, gateway, profile) { value = folders.defaultFolder(gateway, profile) }
    val repoRoot by produceState<String?>(null, gateway, profile, current) {
        value = current?.let { now -> folders.gitRoot(gateway, profile, now)?.takeIf { it.trimEnd('/') != now.trimEnd('/') } }
    }
    Dialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) {
        PlatformBackHandler(enabled = true) { if (!state.up()) onDismiss() }
        FolderPageFrame {
            SubpageHeader(
                title,
                onBack = { if (!state.up()) onDismiss() },
                subtitle = current?.let { stringResource(Res.string.portmedia_cwd_now, it) },
            )
            FolderPath(state.dir, state.root, onGo = state::go)
            FolderList(
                state,
                showFiles = false,
                onFile = {},
                modifier = Modifier.weight(1f).fillMaxWidth(),
                emptyDetail = stringResource(Res.string.moon_media_no_folders_detail),
                head = {
                    Column {
                        FolderPlaces(defaultFolder, repoRoot, onGo = state::go)
                        // Starred and recent folders (chats3/Chats3Extras.kt).
                        dev.hermeskotlin.ui.chats3.Chats3FolderMarks(gateway, state.dir, onGo = state::go)
                    }
                },
            )
            Button(
                stringResource(Res.string.portmedia_cwd_use),
                onClick = {
                    dev.hermeskotlin.ui.chats3.chats3FolderUsed(gateway, state.dir)
                    onPick(state.dir)
                },
                enabled = state.contents?.problem == null,
                modifier = Modifier.padding(start = PageGutter, end = PageGutter, top = 6.dp, bottom = 16.dp).widthIn(max = 480.dp).fillMaxWidth(),
            )
        }
    }
}

/** The places worth a jump, all in view: a second line beats one that runs off the edge. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderPlaces(defaultFolder: String?, repoRoot: String?, onGo: (String) -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(start = PageGutter, end = PageCardSide, top = 8.dp, bottom = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    FolderPlace(stringResource(Res.string.portmedia_cwd_home), Glyphs.House) { onGo("~/") }
    if (defaultFolder != null) FolderPlace(stringResource(Res.string.portmedia_cwd_default), Glyphs.FolderOpen) { onGo(defaultFolder) }
    if (repoRoot != null) FolderPlace(stringResource(Res.string.portmedia_cwd_repo), Glyphs.FolderGit2) { onGo(repoRoot) }
}

@Composable
private fun FolderPlace(name: String, icon: ImageVector, onClick: () -> Unit) =
    Button(name, onClick = onClick, variant = ButtonVariant.Secondary, size = ButtonSize.Small, leadingIcon = icon)
