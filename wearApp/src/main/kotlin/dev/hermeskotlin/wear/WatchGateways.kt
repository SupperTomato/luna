package dev.hermeskotlin.wear

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import dev.hermeskotlin.wearlink.WatchGateway

// Ported from oriolj/herald feat/wear-gateway-switch (a5a70a829), MIT.

/**
 * On the home, with more than one gateway saved on the phone: the one these chats are on, a tap from the
 * others ([WatchGatewaysScreen]). Nothing from a phone too old to say ([WatchLink.gateways] empty) or with one.
 */
@Composable
internal fun WatchGatewayRow(link: WatchLink, onGateways: () -> Unit) {
    val gateways by link.gateways.collectAsState()
    val inUse = gatewayInUse(gateways) ?: return
    WatchRow(inUse.label, onGateways, line = stringResource(R.string.wear_port_switch_gateway), lead = { World(inUse.url) })
}

/**
 * The phone's saved gateways, each with its own small world: a tap on one moves the phone, and the watch with it, there. One
 * the phone isn't signed in to is shown but can't be picked: it's signed in to on the phone.
 */
@Composable
internal fun WatchGatewaysScreen(link: WatchLink, onPicked: () -> Unit) {
    val gateways by link.gateways.collectAsState()
    LunaGatewaysView(gateways) { gateway ->
        link.switchGateway(gateway.url)
        onPicked()
    }
}

/** The page itself, from plain values (the snapshot test draws it too). */
@Composable
internal fun LunaGatewaysView(gateways: List<WatchGateway>, onPick: (WatchGateway) -> Unit) {
    LunaWatchList(rememberTransformingLazyColumnState(), spacing = 0.dp) {
        item { WatchHeading(stringResource(R.string.wear_port_gateways)) }
        gateways.forEach { gateway ->
            item(key = gateway.url) {
                WatchRow(
                    gateway.label,
                    { onPick(gateway) },
                    line = gatewayNote(gateway)?.let { stringResource(it) },
                    picked = gateway.inUse,
                    enabled = gateway.signedIn && !gateway.inUse,
                    lead = { World(gateway.url) },
                    end = if (gateway.inUse) { { StateMoon(MoonState.Lit) } } else null,
                )
            }
        }
    }
}

/** The gateway the chat list names, with more than one saved: switching needs somewhere to go. */
internal fun gatewayInUse(gateways: List<WatchGateway>): WatchGateway? =
    gateways.takeIf { it.size > 1 }?.firstOrNull { it.inUse }

/** What a gateway's row says under its name: in use, or to be signed in to on the phone first. */
@StringRes
internal fun gatewayNote(gateway: WatchGateway): Int? = when {
    gateway.inUse -> R.string.wear_port_gateway_in_use
    !gateway.signedIn -> R.string.wear_port_gateway_sign_in
    else -> null
}
