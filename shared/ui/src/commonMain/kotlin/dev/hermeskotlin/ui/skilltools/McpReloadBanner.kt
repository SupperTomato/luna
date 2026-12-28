package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminConfirmSheet
import dev.hermeskotlin.ui.admin.AdminNoticeLine
import dev.hermeskotlin.ui.admin.LunaHermesCard
import dev.hermeskotlin.ui.admin.rememberAdminConfirm
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Over the MCP servers, on a pane of its own as it waits for the user: which of them the running gateway hasn't loaded as
 * they are set, with the key that loads them. Shows nothing while all match, or when the gateway can't say.
 */
@Composable
fun McpReloadBanner(gateway: SavedGateway, profile: String?, refreshKey: Any?) {
    val model: McpReloadViewModel = koinViewModel(key = "st3-mcp-reload-${profile ?: "default"}")
    LaunchedEffect(gateway, profile) { model.bind(gateway.gatewayUrl, profile) }
    LaunchedEffect(refreshKey) { model.refresh() }
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    if (state.pending.isEmpty() && notice == null) return
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AdminNoticeLine(notice)
        if (state.pending.isNotEmpty()) {
            val names = state.pending.joinToString(", ")
            val reload = stringResource(Res.string.st3_mcp_reload)
            val ask = AdminAsk(reload, stringResource(Res.string.st3_mcp_reload_ask, names), reload) { model.reload() }
            LunaHermesCard(padding = LunaRowInset, spacing = 4.dp) {
                Text(
                    pluralStringResource(Res.plurals.st3_mcp_pending, state.pending.size, state.pending.size),
                    style = Theme[typography][section], color = Theme[colors][text], modifier = Modifier.padding(top = 4.dp),
                )
                Text(names, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                Button(
                    reload, onClick = { confirm.ask(ask) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    enabled = busy == null, loading = busy == "reload", leadingIcon = Glyphs.RefreshCw,
                )
            }
        }
    }
    AdminConfirmSheet(confirm)
}
