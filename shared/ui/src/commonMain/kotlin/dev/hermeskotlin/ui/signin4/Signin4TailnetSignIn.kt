package dev.hermeskotlin.ui.signin4

import androidx.compose.runtime.Composable
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Network
import dev.hermeskotlin.ui.connect.EntryHint
import dev.hermeskotlin.ui.connect.EntryUnderRow
import dev.hermeskotlin.ui.connect.LunaOnbTint
import dev.hermeskotlin.ui.connect.LunaOnboardingRow
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The tailnet way in beside another, for a gateway that lists the tailnet-identity sign-in: a row that signs in as the
 * device's tailnet identity, with no password.
 */
@Composable
internal fun Signin4TailnetRow(enabled: Boolean, onSignIn: () -> Unit) {
    LunaOnboardingRow(
        Glyphs.Network,
        LunaOnbTint.connect,
        stringResource(Res.string.port4_signin4_tailnet_button),
        stringResource(Res.string.port4_signin4_tailnet_detail),
        onClick = onSignIn,
        enabled = enabled,
    )
}

/** On a tailnet address whose gateway doesn't list that way in: what it's missing for it, on the line of the rows' words. */
@Composable
internal fun Signin4TailnetMissing() {
    EntryHint(stringResource(Res.string.port4_signin4_tailnet_missing), EntryUnderRow)
}
