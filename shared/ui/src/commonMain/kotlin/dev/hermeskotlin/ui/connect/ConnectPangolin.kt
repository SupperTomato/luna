package dev.hermeskotlin.ui.connect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.gateway.ProbeResult
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.KeyRound
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/*
 * "Behind Pangolin?" on the connect page (endpoints4), ported from upstream PR #714 (MIT): a Pangolin resource
 * access token per address, saved before the test so the test, the sign-in and the chat all go through Pangolin.
 */

/** The Pangolin resource access token fields, and whether one is saved for this address already. */
internal class PangolinToken(
    val tokenId: TextFieldState,
    val tokenSecret: TextFieldState,
    val saved: Boolean,
    val onForget: () -> Unit,
)

/**
 * The "Behind Pangolin?" row under Cloudflare Access's, opened by itself when Pangolin turned the test down, the token
 * typed is half filled, or one is saved for the address.
 */
@Composable
internal fun ConnectPangolinRow(pangolin: PangolinToken, result: ProbeResult?, error: AccessTokenProblem?, onTest: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(result, error, pangolin.saved) {
        if (result is ProbeResult.PangolinAccessBlocked || error != null || pangolin.saved) open = true
    }
    LunaOnboardingRow(Glyphs.KeyRound, LunaOnbTint.key, stringResource(Res.string.port4_endpoints4_pangolin_behind), onClick = { open = !open }, expanded = open)
    if (open) PangolinTokenFields(pangolin, error, onTest, EntryOpenedForm)
}

/**
 * A Pangolin resource access token, sent with every request to this gateway's address. [explained]: with the sentence
 * that says where one comes from, which the page leaves out where it has just said what's wrong with the one it has.
 */
@Composable
internal fun PangolinTokenFields(
    pangolin: PangolinToken,
    error: AccessTokenProblem?,
    onTest: () -> Unit,
    modifier: Modifier = Modifier,
    explained: Boolean = true,
) {
    Column(modifier.broughtIntoView(error), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (explained) EntryHint(stringResource(Res.string.port4_endpoints4_pangolin_hint))
        if (pangolin.saved) {
            EntrySaved(
                stringResource(Res.string.port4_endpoints4_pangolin_saved),
                forget = stringResource(Res.string.port4_polish9_pangolin_forget),
                onForget = pangolin.onForget,
                hint = stringResource(Res.string.connect_access_keep),
            )
        }
        val halfFilled = error?.let { stringResource(Res.string.port4_endpoints4_pangolin_half_filled) }
        // Half filled: the message goes on the field that's still empty.
        val secretEmpty = pangolin.tokenSecret.text.isBlank() && pangolin.tokenId.text.isNotBlank()
        TextField(
            state = pangolin.tokenId,
            label = stringResource(Res.string.port4_endpoints4_pangolin_token_id),
            error = halfFilled.takeUnless { secretEmpty },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
        )
        TextField(
            state = pangolin.tokenSecret,
            label = stringResource(Res.string.port4_endpoints4_pangolin_token_secret),
            password = true,
            error = halfFilled.takeIf { secretEmpty },
            supportingText = stringResource(if (isDesktop) Res.string.connect_client_secret_detail_desktop else Res.string.connect_client_secret_detail),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            onKeyboardAction = { onTest() },
        )
    }
}
