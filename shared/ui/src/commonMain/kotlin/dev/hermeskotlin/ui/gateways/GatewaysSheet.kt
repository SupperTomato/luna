package dev.hermeskotlin.ui.gateways

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Ellipsis
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Route
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.transport.TransportChoice
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.GatewayChoices
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.components.clientCertificatesAvailable
import dev.hermeskotlin.ui.components.rememberClientCertPicker
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.NameField
import dev.hermeskotlin.ui.sessions.NameWorld
import dev.hermeskotlin.ui.sessions.RowContextMenu
import dev.hermeskotlin.ui.sessions.RowMenuItem
import dev.hermeskotlin.ui.sessions.SheetHairline
import dev.hermeskotlin.ui.sessions.SheetKeys
import dev.hermeskotlin.ui.sessions.onSecondaryPress
import dev.hermeskotlin.ui.sessions.resetTo
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.transport.TransportPage
import dev.hermeskotlin.ui.transport.TransportPages
import dev.hermeskotlin.ui.transport.WayLine
import dev.hermeskotlin.ui.transport.savedTransport
import dev.hermeskotlin.ui.transport.wayWords
import org.jetbrains.compose.resources.stringResource

/**
 * The saved gateways, each with the world its name has: the one in use first and larger, then the primary and the others.
 * Tapping one switches to it (its sign-in when it holds no session); the key at a row's end turns to that gateway's own page
 * in the same sheet, with its address, the way to it and what can be done with it.
 */
@Composable
fun GatewaysSheet(
    visible: Boolean,
    choices: GatewayChoices,
    /** The gateway on screen, which may not be saved yet (signing in to a new one). */
    activeUrl: String?,
    /** The address the live socket is on, when one is connected: the gateway's own-network one while at home. */
    connectedAt: String? = null,
    onDismiss: () -> Unit,
    onSwitch: (SavedGateway) -> Unit,
    onAdd: () -> Unit,
    onSetPrimary: (SavedGateway) -> Unit,
    onRename: (SavedGateway, String) -> Unit,
    onRemove: (SavedGateway) -> Unit,
    onSetClientCert: (SavedGateway, String?) -> Unit,
    /** Saves the first as the same machine as the second; null takes it out of its group. */
    onSetSameMachine: (SavedGateway, SavedGateway?) -> Unit,
    /** The address this gateway is reached at on its own network; blank goes back to the public one. */
    onSetLocalUrl: (SavedGateway, String?) -> Unit = { _, _ -> },
) {
    var renameTarget by remember { mutableStateOf<SavedGateway?>(null) }
    var machineTarget by remember { mutableStateOf<SavedGateway?>(null) }
    var removeTarget by remember { mutableStateOf<SavedGateway?>(null) }
    var certTarget by remember { mutableStateOf<SavedGateway?>(null) }
    var homeTarget by remember { mutableStateOf<SavedGateway?>(null) }
    // The gateway whose own page shows in place of the list; the sheet always opens on the list.
    var openUrl by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(visible) { if (visible) openUrl = null }
    val list = choices.list
    val open = list.find(openUrl)

    BottomSheet(visible = visible, onDismiss = onDismiss, onEscape = if (open != null) ({ openUrl = null }) else null) {
        if (open != null) {
            if (!isDesktop) PlatformBackHandler(enabled = visible) { openUrl = null }
        } else {
            SheetHeader(stringResource(Res.string.gateways_title), stringResource(Res.string.gateways_detail))
        }
        GatewaysSheetList(
            choices = choices,
            activeUrl = activeUrl,
            connectedAt = connectedAt,
            onSwitch = { onDismiss(); onSwitch(it) },
            onSetPrimary = onSetPrimary,
            onRename = { renameTarget = it },
            onRemove = { removeTarget = it },
            onClientCert = { certTarget = it },
            onSameMachine = { machineTarget = it },
            onLocalUrl = { homeTarget = it },
            // The list gives way in a short window, never what stands under it.
            modifier = Modifier.weight(1f, fill = false),
            open = open,
            onMore = { openUrl = it.url },
            onWays = { onDismiss(); TransportPages.show(TransportPage.Gateway(it.url)) },
        )
        if (open == null) {
            GatewayLine(onClick = { onDismiss(); onAdd() }, mark = { TintedIcon(Glyphs.Plus, Theme[colors][textSecondary]) }) {
                Text(stringResource(Res.string.connect_add_gateway), style = lunaRowWords, color = Theme[colors][text])
            }
        } else if (open.url == activeUrl) {
            SheetKeys { Button(stringResource(Res.string.common_back), onClick = { openUrl = null }, variant = ButtonVariant.Secondary, size = ButtonSize.Large) }
        } else {
            SheetKeys(quiet = { Button(stringResource(Res.string.common_back), onClick = { openUrl = null }, variant = ButtonVariant.Ghost, size = ButtonSize.Large) }) {
                Button(
                    stringResource(if (open.url in choices.signedIn) Res.string.moon_lists_gw_switch else Res.string.signin_title),
                    onClick = { onDismiss(); onSwitch(open) },
                    size = ButtonSize.Large,
                )
            }
        }
    }

    RenameGatewayDialog(renameTarget, onDismiss = { renameTarget = null }, onRename = onRename)
    RemoveGatewayDialog(removeTarget, onDismiss = { removeTarget = null }, onRemove = { onDismiss(); onRemove(it) })
    ClientCertDialog(certTarget, onDismiss = { certTarget = null }, onSet = { gateway, alias -> certTarget = null; onSetClientCert(gateway, alias) })
    SameMachineDialog(
        machineTarget,
        others = machineTarget?.let { target -> list.ordered.filter { it.url != target.url } }.orEmpty(),
        partners = machineTarget?.let { target -> list.sameMachine(target.url).mapTo(mutableSetOf()) { it.url } }.orEmpty(),
        onDismiss = { machineTarget = null },
        onPick = { gateway, other -> machineTarget = null; onSetSameMachine(gateway, other) },
    )
    HomeAddressDialog(homeTarget, onDismiss = { homeTarget = null }, onSet = { gateway, url -> homeTarget = null; onSetLocalUrl(gateway, url) })
}

/** The saved gateways straight on the sheet, the one in use first; it scrolls only when there are more than fit. */
@Composable
internal fun GatewaysSheetList(
    choices: GatewayChoices,
    activeUrl: String?,
    connectedAt: String?,
    onSwitch: (SavedGateway) -> Unit,
    onSetPrimary: (SavedGateway) -> Unit,
    onRename: (SavedGateway) -> Unit,
    onRemove: (SavedGateway) -> Unit,
    onClientCert: (SavedGateway) -> Unit,
    onSameMachine: (SavedGateway) -> Unit,
    onLocalUrl: (SavedGateway) -> Unit,
    modifier: Modifier = Modifier,
    /** The one whose own page shows instead of the list. */
    open: SavedGateway? = null,
    /** Turns to a gateway's own page. */
    onMore: (SavedGateway) -> Unit = {},
    /** Goes to the ways in to a gateway, where they are set up. */
    onWays: (SavedGateway) -> Unit = {},
) {
    val list = choices.list
    fun act(gateway: SavedGateway, action: GatewayAction) = when (action) {
        GatewayAction.MakePrimary -> onSetPrimary(gateway)
        GatewayAction.Rename -> onRename(gateway)
        GatewayAction.SameMachine -> onSameMachine(gateway)
        GatewayAction.HomeAddress -> onLocalUrl(gateway)
        GatewayAction.ClientCertificate -> onClientCert(gateway)
        GatewayAction.Remove -> onRemove(gateway)
    }
    val certificates = clientCertificatesAvailable()
    @Composable
    fun look(gateway: SavedGateway): GatewayLook {
        val primary = gateway.url == list.primary?.url
        // With one gateway saved, "primary" says nothing, and there's no other address to pick.
        val others = list.gateways.size > 1
        val active = gateway.url == activeUrl
        val signedIn = gateway.url in choices.signedIn
        return GatewayLook(
            facts = gatewayFacts(gateway, active, primary && others, signedIn, connectedAt),
            active = active,
            signedIn = signedIn,
            // The words say it; the moon beside the world repeats it. One that needs nothing said has none.
            mark = when {
                active && signedIn && connectedAt != null -> WorldMark(1f, PhaseTone.Lit)
                active || !signedIn -> WorldMark(0f, PhaseTone.Quiet)
                else -> null
            },
            actions = gatewayActions(gateway, primary, others, certificates, desktop = isDesktop),
        )
    }
    if (open != null) {
        GatewayPage(
            open, look(open), modifier,
            connectedAt = connectedAt.takeIf { open.url == activeUrl },
            sameMachine = list.sameMachine(open.url).map { it.label },
            onWays = { onWays(open) },
            onAction = { act(open, it) },
        )
        return
    }
    Column(modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScrollWithBar()) {
        for (gateway in list.ordered.sortedBy { it.url != activeUrl }) key(gateway.url) {
            GatewayRow(gateway, look(gateway), onClick = { onSwitch(gateway) }, onMore = { onMore(gateway) }, onAction = { act(gateway, it) })
        }
    }
}

/** What the list and a gateway's own page both show of it: the [facts] in words, a line each, and what can be done with it. */
private class GatewayLook(val facts: List<String>, val active: Boolean, val signedIn: Boolean, val mark: WorldMark?, val actions: List<GatewayAction>)

/**
 * What sets a gateway apart, in words. For the one in use two facts, that it is and how it is connected; for another at most
 * one, that it is the primary or has to be signed in to.
 */
@Composable
private fun gatewayFacts(gateway: SavedGateway, active: Boolean, primary: Boolean, signedIn: Boolean, connectedAt: String?): List<String> {
    val home = gateway.localGatewayUrl?.value
    return listOfNotNull(
        when {
            active -> if (primary) Res.string.moon_lists_gw_in_use_primary else Res.string.luna_onb_gw_in_use
            primary -> if (signedIn) Res.string.gateways_primary else Res.string.moon_lists_gw_primary_signed_out
            else -> Res.string.gateways_signed_out.takeIf { !signedIn }
        },
        when {
            !active -> null
            !signedIn -> Res.string.gateways_signed_out
            connectedAt == null -> Res.string.app_not_connected
            home == null -> Res.string.app_connected
            // Through the parsed address: the socket's is normalised, the setting is as typed.
            connectedAt == home -> Res.string.moon_lists_gw_connected_home
            else -> Res.string.moon_lists_gw_connected_public
        },
    ).map { stringResource(it) }
}

/** A gateway to switch to; the one in use is larger, its name in the serif under the word that it is. */
@Composable
private fun GatewayRow(gateway: SavedGateway, look: GatewayLook, onClick: () -> Unit, onMore: () -> Unit, onAction: (GatewayAction) -> Unit) {
    // The page's choices at the pointer too, from a right-click on the desktop.
    var contextOpen by remember { mutableStateOf(false) }
    if (isDesktop) {
        val names = GatewayAction.entries.associateWith { gatewayActionText(it) }
        RowContextMenu(contextOpen, onDismiss = { contextOpen = false }) {
            look.actions.map { action ->
                RowMenuItem(names.getValue(action), action.icon, destructive = action == GatewayAction.Remove) { onAction(action) }
            }
        }
    }
    GatewayLine(
        onClick = onClick,
        modifier = Modifier
            .then(if (isDesktop) Modifier.onSecondaryPress { contextOpen = true } else Modifier)
            .semantics { selected = look.active },
        mark = { World(gateway.label, size = if (look.active) MARK_WIDTH else 36.dp, mark = look.mark) },
        end = {
            IconButton(
                Glyphs.Ellipsis, contentDescription = stringResource(Res.string.gateways_more_for, gateway.label), onClick = onMore,
                tint = Theme[colors][textTertiary],
            )
        },
    ) {
        if (look.active) Text(look.facts.first(), style = Theme[typography][caption], color = Theme[colors][textTertiary])
        Text(
            gateway.label,
            style = if (look.active) Theme[typography][heading] else lunaRowWords,
            color = Theme[colors][text],
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        // One with a name says where it is; one without is called by its address already.
        val address = gateway.url.substringAfter("://").takeIf { !look.active && look.signedIn && it != gateway.label }
        val quiet = (if (look.active) look.facts.drop(1) else look.facts) + listOfNotNull(address)
        if (quiet.isNotEmpty()) {
            Text(quiet.joinToString(", "), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A row of the sheet: the [mark] in the column of the worlds, the [words] beside it, and the key its [end] holds. */
@Composable
private fun GatewayLine(
    onClick: () -> Unit,
    mark: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    end: (@Composable () -> Unit)? = null,
    words: @Composable ColumnScope.() -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = ROW_SIDE)
            .clip(shape)
            .background(pressFill(press))
            .handCursor()
            .clickable(press, rememberHoverIndication(Theme[colors][text], shape), role = Role.Button, onClick = onClick)
            .then(modifier)
            .heightIn(min = 60.dp)
            // An icon key's glyph ends on the sheet's margin; its target reaches on to the row's own edge.
            .padding(start = SheetGutter - ROW_SIDE, end = if (end == null) SheetGutter - ROW_SIDE else 1.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(MARK_WIDTH), contentAlignment = Alignment.Center) { mark() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp), content = words)
        end?.invoke()
    }
}

/** How far a row's light stops short of the sheet's sides, as the kit's own rows do. */
private val ROW_SIDE = 10.dp

/** The column of the worlds, as wide as the one in use: every row's words start on the line its name does. */
private val MARK_WIDTH = 52.dp

/**
 * A gateway's own page: its name, how it stands and its address, the way to it as a line of moons, then what can be done with
 * it, each with what is set, and last taking it off the list.
 */
@Composable
private fun GatewayPage(
    gateway: SavedGateway,
    look: GatewayLook,
    modifier: Modifier,
    /** The address the live socket is on, when this is the gateway in use and one is connected. */
    connectedAt: String?,
    /** What the other addresses for the same machine are called; empty when it's in no group. */
    sameMachine: List<String>,
    onWays: () -> Unit,
    onAction: (GatewayAction) -> Unit,
) {
    val choice = savedTransport(gateway.url)
    val unset = stringResource(Res.string.config_not_set)
    Column(modifier.fillMaxWidth().verticalScrollWithBar()) {
        SheetHeader(gateway.label, look.facts.joinToString("\n").ifEmpty { null })
        CopyableOnDesktop {
            Column(Modifier.fillMaxWidth().padding(horizontal = SheetGutter), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(gateway.url, style = Theme[typography][code], color = Theme[colors][textSecondary])
                // Which of its two addresses the socket is on, where that isn't the one above.
                if (connectedAt != null && connectedAt == gateway.localGatewayUrl?.value) {
                    Text(stringResource(Res.string.gateways_connected_at, connectedAt), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                }
            }
        }
        WayLine(gateway.url, gateway.label, choice ?: TransportChoice(), Modifier.padding(horizontal = SheetGutter, vertical = 20.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = LunaSheetCardEdge)) {
            if (choice != null) {
                LunaSheetRow(stringResource(Res.string.t4_section), subtitle = wayWords(gateway.url, choice), icon = Glyphs.Route, onClick = onWays, subtitleMaxLines = 2)
            }
            for (action in look.actions) {
                if (action == GatewayAction.Remove) continue
                LunaSheetRow(
                    gatewayActionText(action),
                    subtitle = when (action) {
                        GatewayAction.MakePrimary -> stringResource(Res.string.moon_lists_gw_primary_detail)
                        GatewayAction.SameMachine -> sameMachine.joinToString(", ").ifEmpty { unset }
                        GatewayAction.HomeAddress -> gateway.localUrl?.ifBlank { null } ?: unset
                        GatewayAction.ClientCertificate -> gateway.clientCertAlias ?: unset
                        GatewayAction.Rename, GatewayAction.Remove -> null
                    },
                    icon = action.icon,
                    onClick = { onAction(action) },
                    titleMaxLines = 2,
                    subtitleMaxLines = 2,
                )
            }
        }
        SheetHairline()
        Column(Modifier.fillMaxWidth().padding(horizontal = LunaSheetCardEdge)) {
            LunaSheetRow(gatewayActionText(GatewayAction.Remove), icon = GatewayAction.Remove.icon, danger = true, onClick = { onAction(GatewayAction.Remove) })
        }
    }
}

/** Gives [gateway] a name, typed beside the world it will have by it; without one it goes by its address. */
@Composable
internal fun RenameGatewayDialog(gateway: SavedGateway?, onDismiss: () -> Unit, onRename: (SavedGateway, String) -> Unit) {
    var shown by remember { mutableStateOf(gateway) }
    if (gateway != null) shown = gateway
    val g = shown ?: return
    val name = rememberTextFieldState(g.name.orEmpty())
    val inputMode = LocalInputModeManager.current
    // On every open, so a cancelled edit doesn't come back.
    LaunchedEffect(gateway != null, g.url) { if (gateway != null) name.resetTo(g.name.orEmpty(), inputMode) }
    val submit = {
        onDismiss()
        onRename(g, name.text.toString())
    }
    Dialog(
        visible = gateway != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.gateways_rename_title),
        message = stringResource(Res.string.gateways_rename_detail),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.app_save), onClick = submit)
        },
    ) {
        val address = g.url.substringAfter("://")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            NameWorld(name.text.toString().trim().ifEmpty { address }, size = 44.dp)
            NameField(
                name, label = stringResource(Res.string.gateways_rename_title), hint = address,
                modifier = Modifier.weight(1f), autofocus = true, onDone = submit,
            )
        }
    }
}

/**
 * The address [gateway] is reached at on its own network — a LAN or Tailnet name — typed in. Blank, or the same as
 * its public address, goes back to using the public one everywhere.
 */
@Composable
private fun HomeAddressDialog(gateway: SavedGateway?, onDismiss: () -> Unit, onSet: (SavedGateway, String?) -> Unit) {
    var shown by remember { mutableStateOf(gateway) }
    if (gateway != null) shown = gateway
    val g = shown ?: return
    val address = rememberTextFieldState(g.localUrl.orEmpty())
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(gateway != null, g.url) { if (gateway != null) address.resetTo(g.localUrl.orEmpty(), inputMode) }
    val submit = {
        onDismiss()
        onSet(g, address.text.toString())
    }
    Dialog(
        visible = gateway != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.gateways_home_address_title),
        message = stringResource(Res.string.gateways_home_address_detail, g.url.substringAfter("://")),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.app_save), onClick = submit)
        },
    ) {
        TextField(
            state = address,
            placeholder = "http://hermes.lan",
            autofocus = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { submit() },
        )
    }
}

@Composable
internal fun RemoveGatewayDialog(gateway: SavedGateway?, onDismiss: () -> Unit, onRemove: (SavedGateway) -> Unit) {
    var shown by remember { mutableStateOf(gateway) }
    if (gateway != null) shown = gateway
    val g = shown ?: return
    Dialog(
        visible = gateway != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.gateways_remove_title),
        message = stringResource(Res.string.gateways_remove_detail, g.label),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.common_remove), onClick = { onDismiss(); onRemove(g) }, variant = ButtonVariant.Danger)
        },
    )
}

/**
 * Which saved gateway [gateway] is the same machine as, from the [others] saved, or none; [partners] are the ones it
 * is already grouped with, their moons lit. The app moves between them when the one in use stops answering.
 */
@Composable
internal fun SameMachineDialog(
    gateway: SavedGateway?,
    others: List<SavedGateway>,
    partners: Set<String>,
    onDismiss: () -> Unit,
    onPick: (SavedGateway, SavedGateway?) -> Unit,
) {
    // Kept while the dialog fades out, so it doesn't empty first.
    var shown by remember { mutableStateOf(gateway) }
    var shownOthers by remember { mutableStateOf(others) }
    var shownPartners by remember { mutableStateOf(partners) }
    if (gateway != null) {
        shown = gateway
        shownOthers = others
        shownPartners = partners
    }
    val g = shown ?: return
    Dialog(
        visible = gateway != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.gateways_same_machine),
        message = stringResource(Res.string.gateways_same_machine_detail, g.label),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
        },
    ) {
        // Scrolls in a short landscape window without pushing the Cancel button out of sight.
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 280.dp).verticalScrollWithBar().selectableGroup()) {
            shownOthers.forEach { other ->
                MachineOption(other.label, selected = other.url in shownPartners, world = true) { onPick(g, other) }
            }
            MachineOption(stringResource(Res.string.gateways_same_machine_none), selected = shownPartners.isEmpty(), world = false) { onPick(g, null) }
        }
    }
}

/** One of the machines to pick from, ending in its moon: lit for the picked one. [world]: it is a gateway, with a world of its own. */
@Composable
private fun MachineOption(label: String, selected: Boolean, world: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (isDesktop) 40.dp else MinTouchTarget)
            .clip(shape)
            .handCursor()
            .selectable(selected, null, rememberHoverIndication(Theme[colors][text], shape), role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (world) World(label, size = 28.dp)
        Text(
            label,
            style = lunaRowWords,
            color = Theme[colors][if (world || selected) text else textSecondary],
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        PhaseMark(if (selected) 1f else 0f, size = 14.dp, tone = if (selected) PhaseTone.Lit else PhaseTone.Quiet)
    }
}

/**
 * The client certificate to present to [gateway], for proxies that ask for one (`ssl_verify_client`).
 * Android picks a system identity; secure Linux builds import it for this gateway's TLS hostname.
 */
@Composable
internal fun ClientCertDialog(gateway: SavedGateway?, onDismiss: () -> Unit, onSet: (SavedGateway, String?) -> Unit) {
    var shown by remember { mutableStateOf(gateway) }
    if (gateway != null) shown = gateway
    val g = shown ?: return
    val parsed = GatewayUrl.parseOrNull(g.url)
    val current by rememberUpdatedState(gateway)
    val picker = key(g.url, gateway != null) {
        val host = parsed?.takeIf { !isDesktop || it.value.startsWith("https://") }?.host
        rememberClientCertPicker(host, parsed?.port ?: -1, onPicked = { alias ->
            if (alias != null && current?.url == g.url) {
                onDismiss()
                onSet(g, alias)
            }
        })
    }
    Dialog(
        visible = gateway != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.gateways_client_cert),
        message = stringResource(if (isDesktop) Res.string.gateways_client_cert_detail_desktop else Res.string.gateways_client_cert_detail, g.label),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(if (g.clientCertAlias == null) Res.string.gateways_pick else Res.string.gateways_change), onClick = picker::pick)
        },
    ) {
        val alias = g.clientCertAlias
        if (alias != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    alias,
                    style = Theme[typography][code],
                    color = Theme[colors][textSecondary],
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Button(stringResource(if (isDesktop) Res.string.client_cert_clear_selection else Res.string.gateways_clear), onClick = { onDismiss(); onSet(g, null) }, variant = ButtonVariant.Ghost)
            }
        }
    }
}
