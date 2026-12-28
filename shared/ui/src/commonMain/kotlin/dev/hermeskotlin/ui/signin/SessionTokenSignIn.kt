package dev.hermeskotlin.ui.signin

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.input.ImeAction
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The field for the gateway's deployment session token (`HERMES_DASHBOARD_SESSION_TOKEN`), as Hermes Desktop's "Session
 * token" connection takes it. What went wrong with it is said [onField] where nothing else could have failed.
 */
@Composable
internal fun SessionTokenField(token: TextFieldState, enabled: Boolean, onField: String?, onGo: () -> Unit) {
    TextField(
        state = token,
        label = stringResource(Res.string.port2_connect_token_label),
        supportingText = stringResource(Res.string.port2_connect_token_help),
        password = true,
        enabled = enabled,
        error = onField,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
        onKeyboardAction = { onGo() },
    )
}

/**
 * Whether a setup link brought [host]'s session token along: [token] is filled in while its field is out of sight
 * ([hidden]). It stays so whatever becomes of the field after that, which then never moves while someone types in it. A
 * token left over from another gateway's sign-in doesn't count.
 */
@Composable
internal fun rememberTokenGiven(host: String, token: TextFieldState?, hidden: Boolean): Boolean {
    var given by rememberSaveable(host) { mutableStateOf(false) }
    val outOfSight by rememberUpdatedState(hidden)
    val before = remember(host, token) { token?.text?.toString() }
    LaunchedEffect(host, token) {
        if (token == null) return@LaunchedEffect
        snapshotFlow { token.text.toString() }.collect { if (outOfSight && it.isNotBlank() && it != before) given = true }
    }
    return given
}
