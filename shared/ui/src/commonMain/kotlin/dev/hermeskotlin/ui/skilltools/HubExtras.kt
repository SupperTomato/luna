package dev.hermeskotlin.ui.skilltools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.capabilities.HubSkill
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Link
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** Which of the hub page's extra sheets is open. */
class HubExtrasState {
    var updates by mutableStateOf(false)
    var import by mutableStateOf(false)
}

@Composable
fun rememberHubExtras(): HubExtrasState = remember { HubExtrasState() }

/** The keys in the hub's head: installing from a link, and the update check, which asks before anything is updated. */
@Composable
fun HubExtrasActions(extras: HubExtrasState) {
    IconButton(Glyphs.Link, contentDescription = stringResource(Res.string.st3_import_title), onClick = { extras.import = true })
    IconButton(Glyphs.Download, contentDescription = stringResource(Res.string.st3_updates_title), onClick = { extras.updates = true })
}

/**
 * The hub page's sheets: the update check with Update all, and installing from a link or zip. [openInHub] shows a
 * linked skill on the hub's own page (preview, scan findings, then Install).
 */
@Composable
fun HubExtrasSheets(extras: HubExtrasState, gateway: SavedGateway, profile: String?, openInHub: (HubSkill) -> Unit, onSkillsChanged: () -> Unit) {
    if (extras.updates) HubUpdatesSheet(gateway, profile, onDismiss = { extras.updates = false }, onUpdated = onSkillsChanged)
    if (extras.import) SkillImportSheet(gateway, profile, onDismiss = { extras.import = false }, openInHub = { skill ->
        extras.import = false
        openInHub(skill)
    }, onInstalled = onSkillsChanged)
}
