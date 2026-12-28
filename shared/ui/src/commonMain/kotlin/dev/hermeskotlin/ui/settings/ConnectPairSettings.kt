package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.QrCode
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.gateway.ConnectLink
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.backup.FootKey
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.connect.ConnectQrCode
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Settings › Account: a setup QR code for the gateway in use, for another device to scan (a phone's camera opens it in
 * Luna, which fills in the address and asks before it connects). It carries the address, the address on the
 * gateway's own network and its name; the session token only when this device signs in with one and the switch says so.
 */
@Composable
internal fun ConnectPairRow(gateway: SavedGateway?) {
    if (gateway == null) return
    var open by remember { mutableStateOf(false) }
    Divider()
    NavRow(
        title = stringResource(Res.string.port2_pair_title),
        detail = stringResource(Res.string.port2_pair_detail),
        icon = Glyphs.QrCode,
        onClick = { open = true },
    )
    ConnectPairSheet(gateway, visible = open, onDismiss = { open = false })
}

@Composable
private fun ConnectPairSheet(gateway: SavedGateway, visible: Boolean, onDismiss: () -> Unit) {
    var token by remember(gateway.url) { mutableStateOf<String?>(null) }
    var withToken by remember(gateway.url) { mutableStateOf(false) }
    LaunchedEffect(gateway.url, visible) {
        if (!visible) return@LaunchedEffect
        token = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<AuthApi>()?.sessionToken(gateway.gatewayUrl) }.getOrNull()
    }
    val link = ConnectLink(
        url = gateway.url,
        localUrl = gateway.localUrl,
        name = gateway.name,
        sessionToken = token?.takeIf { withToken },
    ).toUri()
    ConnectPairView(link, gateway.label, token != null, withToken, visible, onDismiss, onIncludeToken = { withToken = it })
}

/**
 * The sheet to hold up to the other device: the code as large as there is room for, the gateway's name and what to do with
 * it, then whether the code signs its reader in. The code is the light here, so the key at the foot isn't lit.
 */
@Composable
internal fun ConnectPairView(
    link: String,
    gatewayLabel: String,
    tokenAvailable: Boolean,
    includeToken: Boolean,
    visible: Boolean,
    onDismiss: () -> Unit,
    onIncludeToken: (Boolean) -> Unit,
) {
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        SheetHeader(stringResource(Res.string.port2_pair_title))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            val room = maxWidth - SheetGutter * 2
            val beside = room >= BESIDE_ROOM
            // Never taller than what's in view: a camera has to see the whole of it at once.
            val side = minOf(if (beside) CODE_BESIDE else room, maxHeight)
            Column(Modifier.fillMaxWidth().verticalScrollWithBar()) {
                PairCode(link, gatewayLabel, side, beside)
                if (tokenAvailable) TokenSwitch(includeToken, onIncludeToken)
            }
        }
        Box(Modifier.padding(start = SheetGutter, end = SheetGutter, top = 14.dp)) {
            FootKey(stringResource(Res.string.port2_common_close), onDismiss, ButtonVariant.Secondary)
        }
    }
}

/** The code, [side] across, with the gateway it leads to and how to scan it: [beside] it on a wide sheet, else under it. */
@Composable
private fun PairCode(link: String, gatewayLabel: String, side: Dp, beside: Boolean) {
    val picture: @Composable () -> Unit = {
        ConnectQrCode(link, stringResource(Res.string.port2_pair_qr_description, gatewayLabel), Modifier.size(side))
    }
    val words: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(gatewayLabel, style = Theme[typography][section], color = Theme[colors][text])
            Text(stringResource(Res.string.port2_pair_scan_hint), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
    }
    if (beside) {
        Row(
            Modifier.padding(horizontal = SheetGutter),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            picture()
            words()
        }
    } else {
        Column(Modifier.padding(horizontal = SheetGutter), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            picture()
            words()
        }
    }
}

/** Whether the code carries this device's session token as well. What that means is never folded away, as a row's line is. */
@Composable
private fun TokenSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Column(Modifier.padding(top = 14.dp)) {
        Box(Modifier.padding(horizontal = PageCardSide)) {
            SwitchRow(stringResource(Res.string.port2_pair_with_token), detail = null, checked = on, onCheckedChange = onChange)
        }
        Text(
            stringResource(Res.string.port2_pair_with_token_detail),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
            modifier = Modifier.padding(horizontal = SheetGutter),
        )
    }
}

/** From here on a sheet has room for the words beside the code. */
private val BESIDE_ROOM = 440.dp

/** How large the code is with its words beside it. */
private val CODE_BESIDE = 240.dp
