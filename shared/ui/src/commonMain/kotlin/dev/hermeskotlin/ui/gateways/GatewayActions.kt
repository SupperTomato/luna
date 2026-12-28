package dev.hermeskotlin.ui.gateways

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import dev.hermeskotlin.designsystem.icons.House
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Network
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.ShieldCheck
import dev.hermeskotlin.designsystem.icons.Star
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** What can be done with a saved gateway besides switching to it, in the order its page and its menu list it. */
internal enum class GatewayAction { MakePrimary, Rename, SameMachine, HomeAddress, ClientCertificate, Remove }

/**
 * What is offered for [gateway]: one list for its own page and, on a [desktop], for a right-click, so nothing is in reach
 * of one and not the other. Left out is what would do nothing: making the [primary] primary, or a machine to share when
 * there are no [others]. [certificates]: this build can present a client certificate, which a desktop does over https
 * alone.
 */
internal fun gatewayActions(gateway: SavedGateway, primary: Boolean, others: Boolean, certificates: Boolean, desktop: Boolean): List<GatewayAction> =
    GatewayAction.entries.filter { action ->
        when (action) {
            GatewayAction.MakePrimary -> !primary
            GatewayAction.SameMachine -> others
            GatewayAction.ClientCertificate -> certificates && (!desktop || gateway.url.startsWith("https://"))
            GatewayAction.Rename, GatewayAction.HomeAddress, GatewayAction.Remove -> true
        }
    }

internal val GatewayAction.icon: ImageVector
    get() = when (this) {
        GatewayAction.MakePrimary -> Glyphs.Star
        GatewayAction.Rename -> Glyphs.Pencil
        GatewayAction.SameMachine -> Glyphs.Network
        GatewayAction.HomeAddress -> Glyphs.House
        GatewayAction.ClientCertificate -> Glyphs.ShieldCheck
        GatewayAction.Remove -> Glyphs.Trash2
    }

@Composable
internal fun gatewayActionText(action: GatewayAction): String = stringResource(
    when (action) {
        GatewayAction.MakePrimary -> Res.string.gateways_make_primary
        GatewayAction.Rename -> Res.string.gateways_rename
        GatewayAction.SameMachine -> Res.string.gateways_same_machine
        GatewayAction.HomeAddress -> Res.string.gateways_home_address
        GatewayAction.ClientCertificate -> Res.string.gateways_client_cert
        GatewayAction.Remove -> Res.string.common_remove
    },
)
