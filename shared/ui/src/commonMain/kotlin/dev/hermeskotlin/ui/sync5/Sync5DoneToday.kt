package dev.hermeskotlin.ui.sync5

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheckBig
import com.composables.icons.lucide.Lucide
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowStatus
import dev.hermeskotlin.ui.sessions.shortAge
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/*
 * Done today (sync5, B1-11): the chats in which Hermes finished answering today and that the user hasn't opened since,
 * as a chip with their count beside Catch up, and a list. The list is the day's: at local midnight it empties. What
 * differs from Catch up (chatnav4): only finished replies (nothing waiting on the user), only today's, and a plain list
 * to open from rather than a deck to mark. The "Done: <title>" hint while another chat is open is OtherChatBanner's
 * reply toast, already there. Read state is the shared one (the gateway's watermark, SeenStore), so a chat read on
 * another device leaves the list too. The idea is kiro-app's done bell (no licence: written afresh from what it does).
 */
object Sync5DoneToday {
    /**
     * [rows] whose reply came in today ([dayOf] gives an epoch-millis time's local day) and isn't read yet, with nothing
     * waiting on the user and no turn running; newest first.
     */
    fun list(rows: List<SessionSummary>, statuses: Map<String, RowStatus>, nowMillis: Long, dayOf: (Long) -> Long): List<SessionSummary> {
        val today = dayOf(nowMillis)
        return rows.asSequence()
            .filter { !it.archived }
            .filter { statuses[it.id]?.let { s -> s.newReply && s.waiting == null } == true }
            .filter { row -> row.activityAt?.let { dayOf((it * 1000).toLong()) == today } == true }
            .distinctBy { it.id }
            .sortedByDescending { it.activityAt ?: Double.NEGATIVE_INFINITY }
            .toList()
    }
}

/** The chip over the chat list (beside Catch up) and its list; nothing while no chat is done today. */
@Composable
internal fun Sync5DoneTodayEntry(rows: List<SessionSummary>, statuses: Map<String, RowStatus>, onOpen: (SessionSummary) -> Unit) {
    // Once a minute is enough for the day to turn over at midnight.
    val now by produceState(Clock.System.now().toEpochMilliseconds()) {
        while (true) {
            delay(60_000)
            value = Clock.System.now().toEpochMilliseconds()
        }
    }
    val done = remember(rows, statuses, now) { Sync5DoneToday.list(rows, statuses, now) { localMoment(it).epochDay } }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(done.isEmpty()) { if (done.isEmpty()) open = false }
    if (done.isNotEmpty()) {
        Chip(stringResource(Res.string.port5_sync5_done_chip), selected = false, onClick = { open = true }, count = done.size)
    }
    // Composed only once opened: an idle sheet still counts as a modal.
    if (open) BottomSheet(visible = done.isNotEmpty(), onDismiss = { open = false }) {
        Sync5DoneTodayList(done, onOpen = { open = false; onOpen(it) })
    }
}

/** The list as drawn, from plain data (snapshots draw this). */
@Composable
internal fun Sync5DoneTodayList(done: List<SessionSummary>, onOpen: (SessionSummary) -> Unit) {
    SheetHeader(stringResource(Res.string.port5_sync5_done_title), subtitle = stringResource(Res.string.port5_sync5_done_subtitle, done.size))
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        if (done.isEmpty()) {
            Text(
                stringResource(Res.string.port5_sync5_done_none),
                style = Theme[typography][body],
                color = Theme[colors][textSecondary],
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            )
        }
        done.forEach { chat -> Sync5DoneRow(chat, onClick = { onOpen(chat) }) }
    }
}

@Composable
private fun Sync5DoneRow(chat: SessionSummary, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TintedIcon(Lucide.CircleCheckBig, Theme[colors][tintSky], size = TintedIconSize.Small)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(chat.displayTitle, style = Theme[typography][label], color = Theme[colors][text], maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(shortAge(chat.activityAt), style = Theme[typography][caption], color = Theme[colors][textSecondary], maxLines = 1)
            }
            val said = (chat.snippet ?: chat.preview)?.replace('\n', ' ')?.trim()?.takeIf { it.isNotEmpty() }
            if (said != null) Text(said, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
