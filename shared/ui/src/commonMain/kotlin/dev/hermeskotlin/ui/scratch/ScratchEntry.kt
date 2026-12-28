package dev.hermeskotlin.ui.scratch

import androidx.compose.runtime.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.PenLine
import dev.hermeskotlin.core.auth.AuthUser
import dev.hermeskotlin.core.auth.SignInGate
import dev.hermeskotlin.core.chats3.TemporaryChats
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.memorybots.IncognitoChats
import dev.hermeskotlin.core.scratch.ScratchChat
import dev.hermeskotlin.core.scratch.Scratchpads
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.ChatTarget
import dev.hermeskotlin.ui.chat.ChatViewModel
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.SessionsViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The sidebar's existing /api/auth/me answer, tied to the sign-in under which it was requested. */
internal class ScratchLogin(val gateway: GatewayUrl, val user: AuthUser, val epoch: Long)

internal expect fun scratchDialogProperties(): DialogProperties

@Composable
internal fun ScratchpadMenuAction(open: (() -> Unit)?, dismiss: () -> Unit) {
    if (open == null) return
    SheetAction(stringResource(Res.string.scratch86_title), Glyphs.PenLine, { dismiss(); open() })
}

/** The chat options menu is the only entry. A room, temporary chat, guarded profile or changing owner gets no editor. */
@Composable
internal fun rememberScratchpad(
    target: ChatTarget, sessionId: String?, launchProfile: String?, chat: ChatViewModel, sessions: SessionsViewModel,
): (() -> Unit)? {
    if (sessionId == null) return null
    val gateway = remember(target.gateway) { target.gateway.gatewayUrl }
    val profile = target.profile ?: launchProfile
    val privateProfiles = LocalAppSettings.current.chats3.privateProfiles
    if ((target.profile ?: "default") in privateProfiles || profile in privateProfiles) return null
    val koin = remember { KoinPlatform.getKoinOrNull() } ?: return null
    val temps = remember(koin) { koin.getOrNull<TemporaryChats>() } ?: return null
    val incognito = remember(koin) { koin.getOrNull<IncognitoChats>() } ?: return null
    val armed by temps.armed.collectAsState()
    val hidden by incognito.armed.collectAsState()
    val temporary by temps.chats.collectAsState()
    val marked by incognito.marked.collectAsState()
    if ((target.storedSessionId == null && (armed == target.nonce || hidden == target.nonce)) ||
        temporary.any { it.gateway == gateway.value && it.sessionId == sessionId } ||
        (marked.isNotEmpty() && incognito.result(gateway, sessionId) != null)
    ) return null

    val epoch by SignInGate.epochs.collectAsState()
    var opened by remember(gateway, target.storedSessionId, target.profile, target.nonce, sessionId, epoch) { mutableStateOf(false) }
    if (opened) {
        val login by sessions.scratchLogin.collectAsState()
        val link by chat.connectionState.collectAsState()
        val transcript by chat.transcript.collectAsState()
        val owner = transcript.owner
        if (owner == null || owner.copy(readUpTo = null) != target.copy(readUpTo = null) ||
            transcript.state.storedSessionId != sessionId || link == ConnectionState.SessionExpired ||
            (link as? ConnectionState.Connected)?.gateway?.let { it != gateway } == true
        ) {
            LaunchedEffect(Unit) { opened = false }
            return null
        }
        val bound = login?.takeIf { it.gateway == gateway && it.epoch == epoch }
        val pad = remember(bound, profile, sessionId) {
            ScratchChat.bind(gateway, bound?.user, profile, sessionId, epoch, privateChat = false)
        }
        val scope = rememberCoroutineScope()
        val dismiss = { opened = false }
        if (pad == null) {
            var checking by remember { mutableStateOf(false) }
            Dialog(dismiss, properties = scratchDialogProperties()) {
                ScratchLocked(checking, dismiss) {
                    if (!checking) {
                        checking = true
                        scope.launch {
                            try {
                                if (profile == null) sessions.refreshProfiles()
                                sessions.verifyScratchLogin(gateway)
                            } finally {
                                checking = false
                            }
                        }
                    }
                }
            }
        } else {
            // A profile switch or a new account answer must not carry the open page into another scope.
            if (remember { pad } !== pad) {
                LaunchedEffect(pad) { opened = false }
                return null
            }
            val notes = remember { koin.get<Scratchpads>() }
            val editor = remember {
                ScratchEditor(scope, notes, pad, prepare = { temps.load() }) {
                    val live = chat.transcript.value
                    opened && sessions.scratchLogin.value === bound && SignInGate.epochs.value == pad.epoch &&
                        live.owner?.copy(readUpTo = null) == owner.copy(readUpTo = null) && live.state.storedSessionId == pad.session &&
                        (target.profile ?: sessions.roster.value?.takeIf { it.launchKnown }?.launch) == pad.profile &&
                        chat.connectionState.value != ConnectionState.SessionExpired &&
                        !temps.isTemporary(gateway.value, sessionId) && incognito.result(gateway, sessionId) == null
                }
            }
            LaunchedEffect(editor) { editor.open() }
            val back: () -> Unit = {
                if (editor.question != null) editor.cancel() else if (editor.canLeave) dismiss()
            }
            Dialog(back, properties = scratchDialogProperties()) { ScratchPage(editor, gateway.host, pad.profile, back) }
        }
    }
    return { opened = true }
}
