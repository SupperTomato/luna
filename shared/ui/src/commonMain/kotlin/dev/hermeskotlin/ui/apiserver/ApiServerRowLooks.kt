package dev.hermeskotlin.ui.apiserver

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.apiserver.ApiServerProbe
import dev.hermeskotlin.core.apiserver.ApiServerSession
import dev.hermeskotlin.core.apiserver.ApiServerTransport
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.CalendarClock
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Server
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.ui.admin.AdminDangerWords
import dev.hermeskotlin.ui.admin.AdminHint
import dev.hermeskotlin.ui.admin.AdminLoadError
import dev.hermeskotlin.ui.admin.AdminNotice
import dev.hermeskotlin.ui.admin.AdminRow
import dev.hermeskotlin.ui.admin.AdminRowsLoading
import dev.hermeskotlin.ui.admin.AdminScaffold
import dev.hermeskotlin.ui.admin.AdminValueRow
import dev.hermeskotlin.ui.admin.LunaHermesTextInset
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import org.jetbrains.compose.resources.stringResource

/* The pages over the chat: what else the server has, with the chats it keeps, and what the server is. */

/** What is on the server beside the chat that is open: its jobs, what it is, and the chats it keeps, each with when it was last used. */
@Composable
internal fun ApiServerHistoryPage(ui: ApiServerPageUi, ok: ApiServerProbe.Ok, actions: ApiServerPageActions, onBack: () -> Unit, onOpen: (ApiServerTab) -> Unit) {
    val sessions = ui.sessions
    LaunchedEffect(Unit) { if (sessions !is ApiServerLoad.Ready) actions.loadSessions() }
    AdminScaffold(stringResource(Res.string.port4_endpoints4_api_tab_chats), onBack, subtitle = ui.title, loading = sessions is ApiServerLoad.Loading, onRefresh = actions::loadSessions) {
        LunaGroup(title = null, flat = true) {
            AdminRow(stringResource(Res.string.port4_polish9_api_jobs_heading), icon = Glyphs.CalendarClock, onClick = { onOpen(ApiServerTab.Jobs) })
            AdminRow(stringResource(Res.string.port4_endpoints4_api_tab_about), versionText(ok), icon = Glyphs.Server, onClick = { onOpen(ApiServerTab.About) })
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LunaGroupLabel(stringResource(Res.string.port4_polish9_api_chats_heading))
            when (sessions) {
                ApiServerLoad.Loading -> AdminRowsLoading(rows = 4)
                is ApiServerLoad.Failed -> AdminLoadError(AdminNotice(raw = stringResource(Res.string.port4_endpoints4_api_chats_failed, sessions.message), error = true), actions::loadSessions)
                is ApiServerLoad.Ready -> {
                    if (sessions.value.isEmpty()) AdminHint(stringResource(Res.string.port4_endpoints4_api_chats_empty))
                    for (session in sessions.value) KeptChat(session, onClick = { actions.openSession(session) })
                }
            }
        }
    }
}

/** One kept chat: when, its title, and under it how it began, or, where that is its title, how many messages it has. */
@Composable
private fun KeptChat(session: ApiServerSession, onClick: () -> Unit) {
    LedgerRow(
        ledgerTime(session.lastActive), session.title ?: session.preview ?: session.id,
        Modifier.clip(RoundedCornerShape(Theme[radii][radiusMedium])).handCursor().clickable(role = Role.Button, onClick = onClick),
        detail = session.preview.takeIf { session.title != null }?.take(120) ?: session.messageCount?.let { stringResource(Res.string.port4_endpoints4_api_messages, it) },
        detailLines = 2, gutter = LunaHermesTextInset,
    )
}

@Composable
private fun versionText(ok: ApiServerProbe.Ok): String =
    ok.version?.let { stringResource(Res.string.port4_endpoints4_api_version, it) } ?: stringResource(Res.string.port4_endpoints4_api_title)

/** What the server is: its facts on one pane, what this kind of connection doesn't have, and taking it away. */
@Composable
internal fun ApiServerAboutPage(ui: ApiServerPageUi, ok: ApiServerProbe.Ok, actions: ApiServerPageActions, voice: ApiServerVoiceSlots, onBack: () -> Unit) {
    AdminScaffold(ui.title, onBack, subtitle = versionText(ok)) {
        LunaGroup(title = null) {
            AdminValueRow(stringResource(Res.string.port4_endpoints4_api_address), ui.address, mono = true)
            ok.model?.let {
                Divider()
                AdminValueRow(stringResource(Res.string.port4_endpoints4_api_model), it, mono = true)
            }
            ui.transport?.let {
                Divider()
                AdminValueRow(stringResource(Res.string.port4_endpoints4_api_transport), transportText(it))
            }
        }
        voice.about()
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LunaGroupLabel(stringResource(Res.string.port4_endpoints4_api_missing))
            AdminHint(stringResource(Res.string.port4_endpoints4_api_missing_detail))
        }
        AdminDangerWords(stringResource(Res.string.port4_endpoints4_api_remove), onClick = actions::remove)
    }
}

@Composable
private fun transportText(transport: ApiServerTransport): String = stringResource(
    when (transport) {
        ApiServerTransport.Runs -> Res.string.port4_endpoints4_api_transport_runs
        ApiServerTransport.Responses -> Res.string.port4_endpoints4_api_transport_responses
        ApiServerTransport.ChatCompletions -> Res.string.port4_endpoints4_api_transport_completions
    },
)
