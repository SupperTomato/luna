package dev.hermeskotlin.ui.sync5

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.hermeskotlin.designsystem.icons.CircleCheckBig
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowStatus
import dev.hermeskotlin.ui.sessions.SheetRowInset
import dev.hermeskotlin.ui.sessions.sheetRow
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/*
 * Done today (sync5, B1-11): the chats in which Hermes finished answering today and that the user hasn't opened since,
 * as a chip with their count beside Catch up, and a list. The list is the day's: at local midnight it empties. What
 * differs from Catch up (chatnav4): only finished replies (nothing waiting on the user), only today's, and a plain list
 * to open from rather than a letter to read. The "Done: <title>" hint while another chat is open is OtherChatBanner's
 * reply toast, already there. Read state is the shared one (the gateway's watermark, SeenStore), so a chat read on
 * another device leaves the list too.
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

/** The list as drawn, from plain data (snapshots draw this): a ledger of the day, each chat with how its reply begins. */
@Composable
internal fun ColumnScope.Sync5DoneTodayList(done: List<SessionSummary>, onOpen: (SessionSummary) -> Unit) {
    if (done.isEmpty()) {
        SheetHeader(stringResource(Res.string.port5_sync5_done_title))
        LunaSheetEmpty(Glyphs.CircleCheckBig, stringResource(Res.string.port5_sync5_done_none))
        return
    }
    SheetHeader(stringResource(Res.string.port5_sync5_done_title), subtitle = stringResource(Res.string.port5_sync5_done_subtitle, done.size))
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
        done.forEach { chat ->
            LedgerRow(
                time = ledgerTime(chat.activityAt),
                title = chat.displayTitle,
                modifier = Modifier.sheetRow { onOpen(chat) },
                detail = (chat.snippet ?: chat.preview)?.replace('\n', ' ')?.trim()?.takeIf { it.isNotEmpty() },
                fresh = true,
                detailLines = 2,
                gutter = SheetRowInset,
            )
        }
    }
}
