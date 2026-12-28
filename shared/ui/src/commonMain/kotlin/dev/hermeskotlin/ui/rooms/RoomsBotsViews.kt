package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.DropdownMenuPanelScope
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.rooms.ROOM_BOT_ROUNDS_CHOICES
import dev.hermeskotlin.core.rooms.ROOM_BOT_ROUNDS_OFF
import dev.hermeskotlin.core.rooms.ROOM_MAX_BOT_MESSAGES_PER_SEND
import dev.hermeskotlin.core.rooms.ROOM_MEMBER_RANGE
import dev.hermeskotlin.core.rooms.RoomAttachment
import dev.hermeskotlin.core.rooms.RoomContext
import dev.hermeskotlin.core.rooms.RoomLine
import dev.hermeskotlin.core.rooms.RoomMember
import dev.hermeskotlin.core.rooms.RoomPendingAction
import dev.hermeskotlin.core.rooms.RoomRouting
import dev.hermeskotlin.core.rooms.RoomsBotsNote
import dev.hermeskotlin.core.rooms.roomMemberEdit
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.SheetSection
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Repeat
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.designsystem.icons.Users
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.bots.DialogBody
import dev.hermeskotlin.ui.bots.PlainField
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetDivider
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.chat.rememberMediaActions
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.memorybots.SheetItemTitle
import dev.hermeskotlin.ui.memorybots.SheetKey
import dev.hermeskotlin.ui.memorybots.SheetReading
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** What rooms-bots' part of a room's menu has open. */
internal sealed interface RoomsBotsAsk {
    data object Settings : RoomsBotsAsk
    data object Members : RoomsBotsAsk
    data object Rounds : RoomsBotsAsk
    data class Discard(val action: RoomPendingAction) : RoomsBotsAsk
}

/** The open room's controls for lines drawn deeper in the screen (a user line's files). */
internal class RoomsBotsLocal(val actions: RoomsBotsActions, val extras: RoomExtras)

internal val LocalRoomsBots = compositionLocalOf<RoomsBotsLocal?> { null }

/** Rooms-bots' rows in a room's menu: settings and members where the gateway has them, and the bot rounds. */
@Composable
internal fun DropdownMenuPanelScope.RoomsBotsMenuActions(extras: RoomExtras, onAsk: (RoomsBotsAsk) -> Unit) {
    if (extras.contextSupported) MenuAction(stringResource(Res.string.roomsbots_settings), Glyphs.SlidersHorizontal) { onAsk(RoomsBotsAsk.Settings) }
    if (extras.membersMethod != null) MenuAction(stringResource(Res.string.roomsbots_members), Glyphs.Users) { onAsk(RoomsBotsAsk.Members) }
    MenuAction(
        if (extras.maxRounds <= ROOM_BOT_ROUNDS_OFF) stringResource(Res.string.roomsbots_rounds_menu_off)
        else stringResource(Res.string.roomsbots_rounds_menu, extras.maxRounds),
        Glyphs.Repeat,
    ) { onAsk(RoomsBotsAsk.Rounds) }
}

/** The sheet for [ask]: room settings, members or bot rounds; or a Discard to confirm. */
@Composable
internal fun RoomsBotsDialogs(ask: RoomsBotsAsk?, room: OpenRoom, faces: BotFaces, actions: RoomsBotsActions, onDismiss: () -> Unit) {
    Asked(ask) { asked, open ->
        when (asked) {
            RoomsBotsAsk.Settings -> RoomSettingsSheet(open, room, faces, onDismiss) { purpose, notes, routing, lead ->
                onDismiss()
                actions.saveSettings(purpose, notes, routing, lead)
            }
            RoomsBotsAsk.Members -> RoomMembersSheet(open, room, faces, onDismiss) { picked ->
                onDismiss()
                actions.updateMembers(picked)
            }
            RoomsBotsAsk.Rounds -> RoomRoundsSheet(open, room.extras.maxRounds, onDismiss) { rounds ->
                onDismiss()
                actions.setMaxRounds(rounds)
            }
            is RoomsBotsAsk.Discard -> Dialog(
                visible = open,
                onDismissRequest = onDismiss,
                title = stringResource(Res.string.roomsbots_discard_title),
                message = stringResource(Res.string.roomsbots_discard_detail),
                actions = {
                    Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                    Button(stringResource(Res.string.roomsbots_discard), onClick = { onDismiss(); actions.discard(asked.action) }, variant = ButtonVariant.Danger, size = ButtonSize.Small)
                },
            )
        }
    }
}

/** The room's purpose, shared notes and who answers; Save first says what changes, then sends it. */
@Composable
private fun RoomSettingsSheet(open: Boolean, room: OpenRoom, faces: BotFaces, onDismiss: () -> Unit, onSave: (String, String, String, String?) -> Unit) {
    val current = room.extras.context ?: RoomContext()
    val purpose = remember { TextFieldState(current.purpose) }
    val notes = remember { TextFieldState(current.notes) }
    var routing by remember { mutableStateOf(current.routing) }
    var lead by remember { mutableStateOf(current.leadMemberId.ifBlank { room.room.members.firstOrNull()?.memberId.orEmpty() }) }
    var confirming by remember { mutableStateOf(false) }
    val purposeText = purpose.text.toString().trim()
    val notesText = notes.text.toString().trim()
    val noteBytes = notesText.encodeToByteArray().size
    val tooLong = purposeText.length > RoomContext.MAX_PURPOSE_CHARS || noteBytes > RoomContext.MAX_NOTES_BYTES
    val leadId = lead.takeIf { routing == RoomRouting.LEAD && it.isNotBlank() }
    val changes = roomSettingsChanges(current, purposeText, notesText, routing, leadId, room.room.members)
    val ready = room.canAct && changes.isNotEmpty() && !tooLong && (routing != RoomRouting.LEAD || leadId != null) && !room.extras.saving
    LunaChatSheet(visible = open, onDismiss = onDismiss, onEscape = if (confirming) ({ confirming = false }) else null) {
        if (confirming) {
            WhatChanges(
                stringResource(Res.string.roomsbots_settings_confirm_title),
                changes.map { roomSettingsChangeText(it) },
                stringResource(Res.string.roomsbots_settings_confirm_detail),
                onBack = { confirming = false },
            )
            SheetKey(stringResource(Res.string.roomsbots_save_to_gateway), onClick = { onSave(purposeText, notesText, routing, leadId) }, enabled = ready)
            return@LunaChatSheet
        }
        LunaSheetTitle(stringResource(Res.string.roomsbots_settings_title))
        DialogBody(spacing = 0.dp) {
            Surface(Modifier.fillMaxWidth().padding(horizontal = LunaSheetCardEdge), color = Theme[colors][surface2]) {
                Column {
                    LimitedField(purpose, stringResource(Res.string.roomsbots_purpose), stringResource(Res.string.roomsbots_purpose_hint), purposeText.length, RoomContext.MAX_PURPOSE_CHARS, lines = 3)
                    LunaSheetDivider(start = LunaSheetRowEdge)
                    LimitedField(notes, stringResource(Res.string.roomsbots_notes), stringResource(Res.string.roomsbots_notes_hint), noteBytes, RoomContext.MAX_NOTES_BYTES, lines = 8)
                }
            }
            SheetSection(stringResource(Res.string.roomsbots_routing)) {
                Column(Modifier.selectableGroup()) {
                    room.extras.routingModes.forEach { mode ->
                        ChoiceRow(routingLabel(mode), routingDetail(mode), selected = routing == mode) { routing = mode }
                    }
                }
            }
            if (routing == RoomRouting.LEAD) SheetSection(stringResource(Res.string.roomsbots_lead)) {
                Column(Modifier.selectableGroup()) {
                    room.room.members.filter { it.memberId != null }.forEach { member ->
                        ChoiceRow(
                            member.label,
                            null,
                            selected = lead == member.memberId,
                            face = { RoomMemberFace(faces.roomBot(member.profile ?: member.memberId), faces, 36.dp) },
                        ) { lead = member.memberId.orEmpty() }
                    }
                }
            }
        }
        SheetKey(stringResource(Res.string.roomsbots_save), onClick = { confirming = true }, enabled = ready)
    }
}

/** A field of the room's settings that takes at most [most]; it says how much of that is [used] once half of it is. */
@Composable
private fun LimitedField(state: TextFieldState, label: String, hint: String, used: Int, most: Int, lines: Int) {
    val count = "$used / $most"
    PlainField(
        state,
        label,
        Modifier.padding(horizontal = LunaSheetRowEdge),
        placeholder = hint,
        note = count.takeIf { used * 2 > most },
        error = if (used > most) stringResource(Res.string.roomsbots_too_long) + ", " + count else null,
        maxLines = lines,
    )
}

/** What is about to change, a line for each, and for whom, with the way back to where it was chosen. */
@Composable
private fun ColumnScope.WhatChanges(title: String, changes: List<String>, detail: String, onBack: () -> Unit) {
    SheetItemTitle(title, subtitle = null, onBack = onBack)
    SheetReading {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            changes.forEach { Text(it, style = Theme[typography][body], color = Theme[colors][text]) }
            Text(detail, modifier = Modifier.padding(top = 8.dp), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
    }
}

/** One setting the room's Save changes. */
internal sealed interface RoomSettingsChange {
    data object Purpose : RoomSettingsChange
    data object Notes : RoomSettingsChange
    data class Routing(val routing: String, val lead: String?) : RoomSettingsChange
}

/** What saving [purpose], [notes], [routing] and [leadId] changes against [current]. */
internal fun roomSettingsChanges(current: RoomContext, purpose: String, notes: String, routing: String, leadId: String?, members: List<RoomMember>): List<RoomSettingsChange> =
    buildList {
        if (purpose != current.purpose.trim()) add(RoomSettingsChange.Purpose)
        if (notes != current.notes.trim()) add(RoomSettingsChange.Notes)
        val leadChanged = routing == RoomRouting.LEAD && leadId != current.leadMemberId
        if (routing != current.routing || leadChanged) {
            add(RoomSettingsChange.Routing(routing, leadId?.let { id -> members.firstOrNull { it.memberId == id }?.label ?: id }))
        }
    }

@Composable
private fun roomSettingsChangeText(change: RoomSettingsChange): String = when (change) {
    RoomSettingsChange.Purpose -> stringResource(Res.string.roomsbots_change_purpose)
    RoomSettingsChange.Notes -> stringResource(Res.string.roomsbots_change_notes)
    is RoomSettingsChange.Routing -> stringResource(Res.string.roomsbots_change_routing, routingLabel(change.routing) + (change.lead?.let { " ($it)" } ?: ""))
}

@Composable
private fun routingLabel(mode: String): String = when (mode) {
    RoomRouting.LEAD -> stringResource(Res.string.roomsbots_routing_lead)
    RoomRouting.AUTO -> stringResource(Res.string.roomsbots_routing_auto)
    RoomRouting.EVERYONE -> stringResource(Res.string.roomsbots_routing_everyone)
    else -> mode
}

@Composable
private fun routingDetail(mode: String): String? = when (mode) {
    RoomRouting.LEAD -> stringResource(Res.string.roomsbots_routing_lead_detail)
    RoomRouting.AUTO -> stringResource(Res.string.roomsbots_routing_auto_detail)
    RoomRouting.EVERYONE -> stringResource(Res.string.roomsbots_routing_everyone_detail)
    else -> null
}

/** Which bots are in the room (2 to 6); Save first says who comes in and who goes, then sends it. */
@Composable
private fun RoomMembersSheet(open: Boolean, room: OpenRoom, faces: BotFaces, onDismiss: () -> Unit, onSave: (List<Bot>) -> Unit) {
    val bots = faces.bots
    val members = room.room.members
    val selected = remember(room.room.roomId, members) {
        members.mapNotNull { it.profile ?: it.memberId }.toMutableStateList()
    }
    var confirming by remember { mutableStateOf(false) }
    // A member whose bot this gateway no longer lists still shows, so it can be kept or let go.
    val choices = remember(bots, members) {
        bots + members.mapNotNull { member -> (member.profile ?: member.memberId)?.takeIf { p -> bots.none { it.name == p } }?.let { Bot(name = it, displayName = member.label) } }
    }
    val picked = choices.filter { it.name in selected }
    val edit = roomMemberEdit(members, picked.map { it.name to it.label })
    val ready = edit.changes && picked.size in ROOM_MEMBER_RANGE && !room.extras.saving
    LunaChatSheet(visible = open, onDismiss = onDismiss, onEscape = if (confirming) ({ confirming = false }) else null) {
        if (confirming) {
            WhatChanges(
                stringResource(Res.string.roomsbots_members_confirm_title),
                listOfNotNull(
                    edit.added.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.roomsbots_members_adding, it.joinToString(", ")) },
                    edit.removed.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.roomsbots_members_removing, it.joinToString(", ")) },
                ),
                stringResource(Res.string.roomsbots_members_confirm_detail),
                onBack = { confirming = false },
            )
            SheetKey(stringResource(Res.string.roomsbots_save_to_gateway), onClick = { onSave(picked) }, enabled = ready)
            return@LunaChatSheet
        }
        LunaSheetTitle(
            stringResource(Res.string.roomsbots_members_title),
            stringResource(Res.string.roomsbots_members_detail, ROOM_MEMBER_RANGE.first, ROOM_MEMBER_RANGE.last),
        )
        DialogBody(spacing = 2.dp) {
            BotPicks(choices, selected, faces)
            // A bot of another signed-in gateway, where both gateways can (projects5, RoomPeers5Ui.kt).
            // RoomLink seats on the launch profile only. Never send it a profile-scoped room id.
            if (room.room.route == null) RoomPeers5AddRow(room.room.roomId, onDismiss)
        }
        PickedCount(picked.size)
        SheetKey(stringResource(Res.string.roomsbots_save), onClick = { confirming = true }, enabled = ready)
    }
}

/** The room's max bot rounds, with what each one costs. Kept on this device; nothing goes to the gateway. */
@Composable
private fun RoomRoundsSheet(open: Boolean, current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var picked by remember { mutableStateOf(current) }
    LunaChatSheet(visible = open, onDismiss = onDismiss) {
        LunaSheetTitle(stringResource(Res.string.roomsbots_rounds_title))
        DialogBody(spacing = 12.dp) {
            // Scrolls with the choices: it's long enough to fill a short window by itself.
            SheetWords(stringResource(Res.string.roomsbots_rounds_detail, ROOM_MAX_BOT_MESSAGES_PER_SEND))
            Column(Modifier.selectableGroup()) {
                ROOM_BOT_ROUNDS_CHOICES.forEach { rounds ->
                    ChoiceRow(
                        if (rounds <= ROOM_BOT_ROUNDS_OFF) stringResource(Res.string.roomsbots_rounds_off) else stringResource(Res.string.roomsbots_rounds_up_to, rounds),
                        if (rounds <= ROOM_BOT_ROUNDS_OFF) stringResource(Res.string.roomsbots_rounds_off_detail)
                        else stringResource(Res.string.roomsbots_rounds_cost, rounds - 1),
                        selected = picked == rounds,
                    ) { picked = rounds }
                }
            }
        }
        SheetKey(stringResource(Res.string.roomsbots_save), onClick = { onPick(picked) }, enabled = picked != current)
    }
}

/**
 * Above the composer: Continue when the discussion stopped at its round limit, and where the bot rounds stand
 * while a chain of follow-ups runs (with Stop beside the composer as always).
 */
@Composable
internal fun RoomRoundsBar(room: OpenRoom, actions: RoomsBotsActions?) {
    val extras = room.extras
    val paused = extras.pausedDiscussion.takeIf { actions != null && !room.working }
    val chained = extras.maxRounds > ROOM_BOT_ROUNDS_OFF && extras.round > 1
    if (chained) AsideLine(stringResource(Res.string.roomsbots_round_of, extras.round.coerceAtMost(extras.maxRounds), extras.maxRounds))
    if (paused != null && actions != null) {
        Surface(Modifier.fillMaxWidth().padding(start = PageCardSide, end = PageCardSide, top = 4.dp, bottom = 10.dp), color = Theme[colors][surface2]) {
            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.roomsbots_continue_detail),
                    modifier = Modifier.weight(1f),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textSecondary],
                )
                // Never lit: every further round is paid for.
                Button(stringResource(Res.string.roomsbots_continue), onClick = actions::continueDiscussion, variant = ButtonVariant.Secondary)
            }
        }
    }
}

/** Discard beside Retry, for a failed turn the gateway lets go of. */
@Composable
internal fun RoomDiscardButton(room: OpenRoom, action: RoomPendingAction, onAsk: (RoomsBotsAsk) -> Unit) {
    if (!room.extras.discardSupported) return
    val discard = room.pendingActions.firstOrNull { it.kind == DISCARD && it.taskId == action.taskId } ?: action.takeIf { it.kind == DISCARD } ?: return
    Button(stringResource(Res.string.roomsbots_discard), onClick = { onAsk(RoomsBotsAsk.Discard(discard)) }, variant = ButtonVariant.Ghost)
}

/** The waiting actions the room's list draws: a Discard row rides with its Retry, unless it stands alone. */
internal fun roomShownActions(actions: List<RoomPendingAction>): List<RoomPendingAction> =
    actions.filter { it.kind != DISCARD || actions.none { other -> other.kind != DISCARD && other.taskId == it.taskId } }

private const val DISCARD = "discard"

/** The files of the user's [line], each with Open and Save, read whole from the room when tapped. */
@Composable
internal fun RoomAttachmentDownloads(line: RoomLine.Message) {
    val local = LocalRoomsBots.current ?: return
    if (!local.extras.downloadSupported || line.attachments.isEmpty()) return
    val media = rememberMediaActions()
    val notify = LocalRoomMedia.current?.notify ?: {}
    val scope = rememberCoroutineScope()
    var loading by remember(line.eventId) { mutableStateOf<String?>(null) }
    val failed = stringResource(Res.string.roomsbots_download_failed)
    fun fetch(file: RoomAttachment, then: suspend (ByteArray, String) -> Unit) {
        if (loading != null) return
        loading = file.attachmentId
        scope.launch {
            try {
                local.actions.download(line.eventId, file)
                    .onSuccess { then(it.bytes, it.name) }
                    .onFailure { notify(it.message?.let { why -> "$failed $why" } ?: failed) }
            } finally {
                loading = null
            }
        }
    }
    Column {
        line.attachments.forEach { file ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    file.name,
                    modifier = Modifier.weight(1f, fill = false),
                    style = Theme[typography][caption],
                    color = Theme[colors][textTertiary],
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (loading == file.attachmentId) Spinner(Modifier.size(14.dp))
                IconButton(Glyphs.ExternalLink, contentDescription = stringResource(Res.string.roomsbots_open_file, file.name), iconSize = 18.dp, onClick = {
                    fetch(file) { bytes, name -> media.open(bytes, name)?.let(notify) }
                })
                IconButton(Glyphs.Download, contentDescription = stringResource(Res.string.roomsbots_save_file, file.name), iconSize = 18.dp, onClick = {
                    fetch(file) { bytes, name -> media.saveOutcome(bytes, name)?.let { notify(it.text) } }
                })
            }
        }
    }
}

/** [note] in the app's language; names and the gateway's reasons stay as written. */
@Composable
internal fun roomsBotsNoteText(note: RoomsBotsNote): String = when (note) {
    is RoomsBotsNote.AutoFollowUp -> stringResource(Res.string.moon_people_note_follow_up, note.summary)
    is RoomsBotsNote.MembersChanged -> when {
        note.added.isNotEmpty() && note.removed.isNotEmpty() ->
            stringResource(Res.string.roomsbots_note_members_both, note.added.joinToString(", "), note.removed.joinToString(", "))
        note.added.isNotEmpty() -> stringResource(Res.string.roomsbots_note_members_added, note.added.joinToString(", "))
        note.removed.isNotEmpty() -> stringResource(Res.string.roomsbots_note_members_removed, note.removed.joinToString(", "))
        else -> stringResource(Res.string.roomsbots_note_members_changed)
    }
    is RoomsBotsNote.MemberUnavailable -> stringResource(
        Res.string.roomsbots_note_unavailable,
        note.member ?: stringResource(Res.string.rooms_note_member),
        note.error ?: stringResource(Res.string.rooms_note_unknown_error),
    )
    is RoomsBotsNote.SettingsChanged -> stringResource(Res.string.moon_people_note_settings, routingLabel(note.routing) + (note.lead?.let { " ($it)" } ?: ""))
    RoomsBotsNote.RoundLimit -> stringResource(Res.string.roomsbots_note_round_limit)
    RoomsBotsNote.Continued -> stringResource(Res.string.roomsbots_note_continued)
    is RoomsBotsNote.Routed -> if (note.members.isEmpty()) stringResource(Res.string.roomsbots_note_routed_everyone)
    else stringResource(Res.string.roomsbots_note_routed, note.members.joinToString(", "))
}
