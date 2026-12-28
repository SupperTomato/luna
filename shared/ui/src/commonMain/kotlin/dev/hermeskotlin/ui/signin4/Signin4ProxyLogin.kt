package dev.hermeskotlin.ui.signin4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.gateway.ProbeResult
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.signin4.ProxyBasicLogin
import dev.hermeskotlin.core.signin4.ProxyBasicLogins
import dev.hermeskotlin.core.signin4.signin4ProxyLoginAllowedFor
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Lock
import dev.hermeskotlin.ui.connect.EntryHint
import dev.hermeskotlin.ui.connect.EntryOpenedForm
import dev.hermeskotlin.ui.connect.EntryProblem
import dev.hermeskotlin.ui.connect.EntrySaved
import dev.hermeskotlin.ui.connect.LunaOnbTint
import dev.hermeskotlin.ui.connect.LunaOnboardingRow
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.NavRow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * The user name and password a reverse proxy in front of the gateway at [address] asks for with HTTP basic auth: what is
 * typed, whose is [saved], and how to keep or forget it. For this address only (signin4/ProxyBasicAuth.kt).
 */
internal class Signin4ProxyLogin(
    val address: String,
    val user: TextFieldState,
    val pass: TextFieldState,
    /** The user name kept for the address, if one is. */
    val saved: String?,
    private val onKeep: (String, String) -> Unit,
    val onForget: () -> Unit,
) {
    /** Whether a password may be sent to the address at all: not over plain http to a host off this network. */
    val allowed: Boolean = signin4ProxyLoginAllowedFor(address)

    /** Whether there's something to keep that may be sent. */
    val ready: Boolean get() = allowed && user.text.isNotBlank()

    fun keep() {
        onKeep(user.text.toString(), pass.text.toString())
        pass.clearText()
    }
}

/** The [Signin4ProxyLogin] for [address], whose [onKept] checks the address again with it; null where the app keeps none. */
@Composable
internal fun rememberSignin4ProxyLogin(address: String, onKept: () -> Unit): Signin4ProxyLogin? {
    val logins = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ProxyBasicLogins>() }.getOrNull() } ?: return null
    val scope = rememberCoroutineScope()
    var saved by remember(address) { mutableStateOf<String?>(null) }
    LaunchedEffect(address) { saved = logins.get(address)?.username }
    val user = remember { TextFieldState() }
    val pass = remember { TextFieldState() }
    return Signin4ProxyLogin(
        address,
        user,
        pass,
        saved,
        onKeep = { name, secret ->
            scope.launch {
                if (logins.set(address, ProxyBasicLogin(name, secret))) saved = name.trim()
                onKept()
            }
        },
        onForget = {
            scope.launch {
                logins.set(address, null)
                saved = null
            }
        },
    )
}

/**
 * The connect screen's "Behind a proxy with a password?", for whoever knows of the proxy before the check runs into it.
 * Once it does, the page has the fields under the address instead.
 */
@Composable
internal fun Signin4ProxyLoginRow(login: Signin4ProxyLogin) {
    var open by rememberSaveable { mutableStateOf(false) }
    LunaOnboardingRow(Glyphs.Lock, LunaOnbTint.key, stringResource(Res.string.port4_signin4_proxy_row), onClick = { open = !open }, expanded = open)
    if (!open) return
    Column(EntryOpenedForm, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Signin4ProxyLoginFields(login, demanded = null)
        if (login.allowed) {
            Button(
                text = stringResource(Res.string.port4_signin4_proxy_save),
                onClick = login::keep,
                enabled = login.ready,
                variant = ButtonVariant.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * The proxy login's fields: what they're for, unless the proxy has just asked ([demanded]) and the page says so, the
 * login that's kept, and why one can't be sent. The key that keeps it is the page's or the dialog's.
 */
@Composable
internal fun Signin4ProxyLoginFields(login: Signin4ProxyLogin, demanded: ProbeResult.ProxyLoginRequired?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (demanded == null) EntryHint(stringResource(Res.string.port4_signin4_proxy_hint))
        if (login.saved != null) {
            val refused = demanded?.loginSent == true
            EntrySaved(
                stringResource(if (refused) Res.string.port4_signin4_proxy_saved_refused else Res.string.port4_signin4_proxy_saved, login.saved),
                forget = stringResource(Res.string.connect_forget),
                onForget = login.onForget,
                refused = refused,
            )
        }
        if (!login.allowed) {
            EntryProblem(stringResource(Res.string.port4_signin4_proxy_https_only))
            return@Column
        }
        TextField(
            state = login.user,
            label = stringResource(Res.string.port4_signin4_proxy_user),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
        )
        TextField(
            state = login.pass,
            label = stringResource(Res.string.port4_signin4_proxy_password),
            password = true,
            supportingText = stringResource(Res.string.port4_signin4_proxy_kept),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
            onKeyboardAction = { if (login.ready) login.keep() },
        )
    }
}

/**
 * Settings, the gateway's group: its saved proxy login, to change or forget, once one is saved (the connect screen is
 * where a first one is entered, when the proxy asks).
 */
@Composable
internal fun Signin4ProxyLoginSettingsRow(gateway: SavedGateway?) {
    if (gateway == null) return
    val logins = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ProxyBasicLogins>() }.getOrNull() } ?: return
    val scope = rememberCoroutineScope()
    var saved by remember(gateway.url) { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(gateway.url, open) { saved = logins.get(gateway.url)?.username }
    val name = saved ?: return
    Divider()
    NavRow(
        title = stringResource(Res.string.port4_signin4_proxy_settings),
        detail = stringResource(Res.string.port4_signin4_proxy_saved, name),
        icon = Glyphs.Lock,
        onClick = { open = true },
    )
    if (!open) return
    val user = remember { TextFieldState() }
    val pass = remember { TextFieldState() }
    val login = Signin4ProxyLogin(
        gateway.url,
        user,
        pass,
        saved = name,
        onKeep = { other, secret -> scope.launch { logins.set(gateway.url, ProxyBasicLogin(other, secret)); open = false } },
        onForget = { scope.launch { logins.set(gateway.url, null); open = false } },
    )
    Dialog(
        visible = true,
        onDismissRequest = { open = false },
        title = stringResource(Res.string.port4_signin4_proxy_settings),
        actions = {
            Button(text = stringResource(Res.string.port2_common_close), onClick = { open = false }, variant = ButtonVariant.Ghost)
            // Nothing is checked from here, only kept for the next time the gateway is reached.
            Button(text = stringResource(Res.string.reach_save), onClick = login::keep, enabled = login.ready)
        },
    ) {
        // Scrolls in a short window, or over the keyboard, so the keys stay in reach.
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
            Signin4ProxyLoginFields(login, demanded = null)
        }
    }
}
