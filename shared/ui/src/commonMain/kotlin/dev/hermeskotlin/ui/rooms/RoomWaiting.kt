package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.rooms.RoomMember
import dev.hermeskotlin.core.rooms.RoomPendingAction
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.EclipsedMoon
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.earthshine
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RotateCcw
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.LocalWindowFit
import dev.hermeskotlin.ui.WindowFit
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.stringResource

// What a room has to say over its composer: what it waits for the user with, who is replying, how something went.

/**
 * Whatever the room waits for the user with, each on a pane of its own, the first under an eclipsed Moon. The one lit key
 * is the first approval's.
 */
@Composable
internal fun RoomWaiting(
    room: OpenRoom,
    onApprove: (RoomPendingAction, String) -> Unit,
    onRetry: (RoomPendingAction) -> Unit,
    onAsk: (RoomsBotsAsk) -> Unit,
) {
    val shown = roomShownActions(room.pendingActions)
    if (shown.isEmpty()) return
    val lit = shown.firstOrNull { it.kind == APPROVAL }
    Column(Modifier.fillMaxWidth().padding(start = PageCardSide, end = PageCardSide, top = 4.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEachIndexed { index, action ->
            val who = room.room.member(action.memberId)?.label
            if (action.kind == APPROVAL) {
                WaitingPane(
                    if (who == null) stringResource(Res.string.rooms_member_needs_approval) else stringResource(Res.string.rooms_needs_approval, who),
                    first = index == 0,
                ) {
                    action.approvalSummary?.let { AskedFor(it, command = action.asksForCommand) }
                    ApprovalKeys(lit = action === lit) { choice -> onApprove(action, choice) }
                }
            } else {
                WaitingPane(
                    if (who == null) stringResource(Res.string.rooms_member_turn_failed) else stringResource(Res.string.rooms_turn_failed, who),
                    first = index == 0,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        // A turn the gateway only lets go of offers no Retry.
                        if (action.kind != DISCARD) {
                            Button(
                                stringResource(Res.string.rooms_retry),
                                onClick = { onRetry(action) },
                                modifier = Modifier.weight(1f),
                                variant = ButtonVariant.Secondary,
                                leadingIcon = Glyphs.RotateCcw,
                            )
                        }
                        RoomDiscardButton(room, action, onAsk)
                    }
                }
            }
        }
    }
}

/** One thing the room waits with: [what] it is in the serif, then how to answer it. */
@Composable
private fun WaitingPane(what: String, first: Boolean, answers: @Composable ColumnScope.() -> Unit) {
    val cover = LocalWindowFit.current == WindowFit.Cover
    Surface(Modifier.fillMaxWidth(), color = Theme[colors][surface2]) {
        Column(
            Modifier.padding(start = 12.dp, end = 12.dp, top = if (cover) 10.dp else 14.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (cover) 8.dp else 12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(what, modifier = Modifier.weight(1f).semantics { heading() }, style = Theme[typography][section], color = Theme[colors][text])
                if (first) EclipsedMoon(if (cover) 26.dp else 48.dp) else PhaseMark(1f, Modifier.padding(end = 4.dp), tone = PhaseTone.NeedsYou)
            }
            answers()
        }
    }
}

/** What is to be allowed, whole: a long one scrolls by itself. A [command] is set as code, the gateway's own words as words. */
@Composable
private fun AskedFor(words: String, command: Boolean) {
    Text(
        words,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
            .background(Theme[colors][well])
            .heightIn(max = 160.dp)
            .verticalScrollWithBar()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        style = Theme[typography][if (command) code else bodySmall],
        color = Theme[colors][if (command) text else textSecondary],
    )
}

/** Approve once over the pane's whole width and Deny under it; on a cover screen side by side, so that both are in view. */
@Composable
private fun ApprovalKeys(lit: Boolean, onChoice: (String) -> Unit) {
    val approve = stringResource(Res.string.rooms_approve_once)
    val deny = stringResource(Res.string.common_deny)
    val variant = if (lit) ButtonVariant.Primary else ButtonVariant.Secondary
    if (LocalWindowFit.current == WindowFit.Cover) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(approve, onClick = { onChoice("once") }, modifier = Modifier.weight(1f), variant = variant)
            Button(deny, onClick = { onChoice("deny") }, variant = ButtonVariant.Ghost)
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Button(approve, onClick = { onChoice("once") }, modifier = Modifier.fillMaxWidth(), variant = variant, size = ButtonSize.Large)
            Button(deny, onClick = { onChoice("deny") }, modifier = Modifier.fillMaxWidth(), variant = ButtonVariant.Ghost)
        }
    }
}

/** Whether what is asked for is a command, not the gateway's words about it. */
private val RoomPendingAction.asksForCommand: Boolean
    get() = (approval?.get("command") as? JsonPrimitive)?.contentOrNull == approvalSummary

/** Who replies to the user's message, and who after them; past its first round, that the bots answer each other. */
@Composable
internal fun RoomAtWork(waiting: List<RoomMember>) {
    val now = waiting.firstOrNull()
    val next = waiting.drop(1)
    WorkingLine(
        when {
            now == null -> stringResource(Res.string.rooms_talking_it_over)
            next.isEmpty() -> stringResource(Res.string.rooms_replying, now.label)
            else -> stringResource(Res.string.moon_people_replying_then, now.label, next.joinToString(", ") { it.label })
        },
    )
}

/** What is under way in a room, beside a half lit moon. */
@Composable
internal fun WorkingLine(words: String) {
    Row(
        Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 4.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PhaseMark(0.5f, tone = PhaseTone.Working)
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][earthshine], maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** What is worth knowing over the composer and asks for nothing. */
@Composable
internal fun AsideLine(words: String) {
    Text(
        words,
        modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 4.dp),
        style = Theme[typography][caption],
        color = Theme[colors][textTertiary],
    )
}

/** How something went, said over the composer until the user puts it away. */
@Composable
internal fun RoomSaid(words: String, onDismiss: () -> Unit) {
    Row(
        // The cross, not its target, ends where the page's words do.
        Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter - (MinTouchTarget - DISMISS) / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            words,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = Theme[typography][bodySmall],
            color = Theme[colors][text],
        )
        IconButton(Glyphs.X, stringResource(Res.string.sessions_dismiss), onClick = onDismiss, iconSize = DISMISS)
    }
}

private val DISMISS = 18.dp

private const val APPROVAL = "approval"
private const val DISCARD = "discard"
