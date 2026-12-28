package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.capabilities.CapabilitiesApi
import dev.hermeskotlin.core.capabilities.McpServer
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.AdminNotice
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.admin.AdminSheet
import dev.hermeskotlin.ui.admin.AdminWorldSize
import dev.hermeskotlin.ui.admin.comesIntoSight
import dev.hermeskotlin.ui.admin.noticeText
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetGroup
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.mp.KoinPlatform

/** Whether the chat menu's Tools & MCP sheet is open. */
class ToolsQuickPanel {
    var open by mutableStateOf(false)
}

@Composable
fun rememberToolsQuickPanel(): ToolsQuickPanel = remember { ToolsQuickPanel() }

/** Only where the app's graph has the Capabilities client (a host test's partial one has none). */
private fun quickToolsAvailable(): Boolean = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<CapabilitiesApi>() != null }.getOrDefault(false)

/** The chat menu's row: Tools & MCP. [dismiss] closes the menu first. */
@Composable
fun ToolsQuickMenuAction(panel: ToolsQuickPanel, dismiss: () -> Unit) {
    if (!remember { quickToolsAvailable() }) return
    SheetAction(stringResource(Res.string.st3_quick_menu), Glyphs.SlidersHorizontal, {
        dismiss()
        panel.open = true
    })
}

/**
 * The chat's Tools & MCP sheet: the profile's toolsets and MCP servers, each with a switch that applies at once and
 * flips back if the gateway refuses. The switches are the profile's, so they hold for its other chats too. Nothing is
 * read before the sheet is first opened, and everything again each time it is.
 */
@Composable
fun ToolsQuickOverlay(panel: ToolsQuickPanel, gateway: GatewayUrl, profile: String?) {
    // From the first opening on it stays, so that it can slide out.
    var wanted by remember { mutableStateOf(false) }
    if (panel.open && !wanted) wanted = true
    if (!wanted || !remember { quickToolsAvailable() }) return
    val model: ToolsQuickViewModel = koinViewModel(key = "st3-quick-${profile ?: "default"}")
    LaunchedEffect(panel.open, gateway, profile) {
        if (panel.open) {
            model.unbind()
            model.bind(gateway, profile)
        }
    }
    val state by model.state.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    AdminSheet(of = panel.takeIf { it.open }, onDismiss = { panel.open = false }) {
        LunaSheetTitle(stringResource(Res.string.st3_quick_title), stringResource(Res.string.st3_quick_detail))
        notice?.let { Refusal(it) }
        QuickSwitches(state, model)
    }
}

/** What the gateway wouldn't switch, and why. The switch is back by then and may stand far down the sheet, so the sheet goes to the words. */
@Composable
private fun Refusal(notice: AdminNotice) =
    AdminOutcome(noticeText(notice), running = false, failed = notice.error, modifier = Modifier.comesIntoSight(notice).padding(start = LunaSheetEdge, end = LunaSheetEdge, bottom = 10.dp))

@Composable
private fun QuickSwitches(state: ToolsQuickState, model: ToolsQuickViewModel) {
    val toolsets = state.toolsets
    val servers = state.servers
    val error = state.loadError
    if (toolsets == null && servers == null) {
        if (error == null) return LunaSheetSkeleton(rows = 5)
        return LunaSheetEmpty(Glyphs.CloudOff, stringResource(Res.string.sessions_couldnt_load), noticeText(error), error = true) {
            Button(stringResource(Res.string.app_try_again), onClick = model::refresh, variant = ButtonVariant.Secondary)
        }
    }
    if (!toolsets.isNullOrEmpty()) {
        LunaSheetGroup(stringResource(Res.string.st3_quick_toolsets), count = toolsets.size) {
            for (toolset in toolsets) {
                SwitchRow(
                    toolset.label,
                    if (toolset.configured) toolset.description.trim().lineSequence().first().ifEmpty { null } else stringResource(Res.string.moon_skills_waiting),
                    checked = toolset.enabled, onCheckedChange = { on -> model.setToolset(toolset, on) },
                )
            }
        }
    }
    if (servers != null) {
        LunaSheetGroup(stringResource(Res.string.st3_quick_servers), Modifier.padding(top = 10.dp), count = servers.size.takeIf { it > 0 }) {
            if (servers.isEmpty()) QuietWords(stringResource(Res.string.moon_skills_no_servers_line))
            for (server in servers) ServerSwitch(server) { on -> model.setServer(server, on) }
            if (servers.isNotEmpty()) QuietWords(stringResource(Res.string.moon_skills_quick_reload))
        }
    }
}

/** A server by its world, with how it stands. A plugin's is the plugin's to switch, and says so. */
@Composable
private fun ServerSwitch(server: McpServer, onSwitch: (Boolean) -> Unit) {
    val plugin = server.plugin
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor(plugin == null)
            .toggleable(value = server.enabled, enabled = plugin == null, role = Role.Switch, onValueChange = onSwitch)
            .heightIn(min = PageRowLeast)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(server.name, size = AdminWorldSize, mark = serverSign(server, emptyMap(), signingIn = null).mark())
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(server.name, style = lunaRowWords, color = Theme[colors][text])
            Text(
                if (plugin == null) serverLine(server) else stringResource(Res.string.sessions_mcp_set_by_plugin, plugin).replaceFirstChar { it.uppercase() },
                style = Theme[typography][bodySmall], color = Theme[colors][textTertiary],
            )
        }
        // Only the switch is dim: the words say why it can't be turned.
        Box(Modifier.alpha(if (plugin == null) 1f else 0.45f)) { Switch(server.enabled) }
    }
}

@Composable
private fun QuietWords(words: String) =
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = LunaRowInset, vertical = 8.dp))
