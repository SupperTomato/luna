package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.OutboxEntry
import dev.hermeskotlin.core.chat.SendOutcome
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.sync86.TransferDesk86
import dev.hermeskotlin.core.sync86.TransferFailure86
import dev.hermeskotlin.core.sync86.TransferItem86
import dev.hermeskotlin.core.sync86.TransferReview86
import dev.hermeskotlin.core.sync86.TransferSource86
import dev.hermeskotlin.core.sync86.Transfers86
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.composer3.Composer3Chat
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Opened from composer tools. Not even a capability probe until the user taps Refresh. */
@Composable
internal fun TransferSheet86(composer: Composer3Chat, close: () -> Unit) {
    val model = composer.actions as? ChatViewModel ?: return
    val service = remember { KoinPlatform.getKoinOrNull()?.getOrNull<Transfers86>() } ?: return
    val bound by model.outboxSession.collectAsState()
    val owner by model.transferHost86.ownerVersion.collectAsState()
    val current by model.transferHost86.session.collectAsState()
    val chat = bound?.takeIf { it === current && it.ownerVersion == owner } ?: return
    val open = model.targetFor(chat) ?: return
    val link by model.connectionState.collectAsState()
    val prefs by model.transferSettings86.collectAsState()
    val temps by service.temporary.chats.collectAsState()
    val armed by service.temporary.armed.collectAsState()
    val secret by service.incognito.armed.collectAsState()
    val marks by service.incognito.marked.collectAsState()
    val blocked = remember(chat, open, composer.sessionId, prefs, temps, armed, secret, marks) {
        service.blocked(chat, open.nonce) || prefs == null || open.bot != null || chat.durableStoredId == null && open.cwd != null
    }
    val socket = (link as? ConnectionState.Connected)?.takeIf { it.gateway == chat.gateway }?.client
    key(chat, open, owner, socket, composer.sessionId, blocked) {
        LunaChatSheet(visible = true, onDismiss = close) {
            if (blocked) {
                SheetHead(stringResource(Res.string.sync86_title), note = stringResource(Res.string.sync86_private))
            } else {
                val desk = remember { service.open(model.transferHost86, chat, open.nonce) { model.transferOpen86(chat, open) } }
                TransferPage86(model, chat, open, desk, socket != null, close)
            }
        }
    }
}

/**
 * What can change places between the user's devices: what waits on this one and what is on the gateway, each a line of the
 * ledger. Moving a draft away and taking one back both show it whole first, on a page of their own.
 */
@Composable
private fun TransferPage86(
    model: ChatViewModel, chat: ChatSession, open: ChatTarget, desk: TransferDesk86, connected: Boolean, close: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val state by chat.state.collectAsState()
    val attachments by model.attachments.collectAsState()
    val text = model.composer.text.toString()
    val outbox = model.offlineOutbox
    val waiting = if (outbox == null) emptyList() else remember(outbox, chat) { outbox.editable(chat) }
        .collectAsState(initial = emptyList()).value
    var items by remember { mutableStateOf<List<TransferItem86>?>(null) }
    var unfinished by remember { mutableStateOf<TransferItem86?>(null) }
    var review by remember { mutableStateOf<TransferReview86?>(null) }
    var moving by remember { mutableStateOf<TransferSource86?>(null) }
    var notice by remember { mutableStateOf<StringResource?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun act(sending: Boolean = false, work: suspend () -> Unit) {
        if (busy) return
        busy = true
        notice = null
        // session.create gives a new chat its id and can dismiss this sheet before submit returns.
        (if (sending) model.viewModelScope else scope).launch {
            try {
                work()
            } catch (e: Exception) {
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                items = null
                unfinished = null
                review = null
                moving = null
                notice = if (sending) Res.string.sync86_uncertain else when ((e as? TransferFailure86)?.reason) {
                    TransferFailure86.Reason.Changed -> Res.string.sync86_changed
                    TransferFailure86.Reason.Invalid -> Res.string.sync86_invalid
                    TransferFailure86.Reason.Unsupported -> Res.string.sync86_unsupported
                    TransferFailure86.Reason.Private -> Res.string.sync86_private
                    else -> Res.string.sync86_unavailable
                }
            } finally {
                busy = false
            }
        }
    }

    val refresh = {
        act {
            val list = desk.refresh()
            items = list.items
            unfinished = list.unfinished
        }
    }

    val restored = review
    val source = moving
    val title = if (chat.durableStoredId == null) stringResource(Res.string.chat_new_chat)
        else state.title ?: open.title ?: stringResource(Res.string.app_untitled_session)
    // Which chat this is about, and how the last thing asked for went: over every page.
    val head: @Composable () -> Unit = {
        SheetHead(stringResource(Res.string.sync86_title), note = listOfNotNull(open.gateway.label, chat.profile, title.take(120)).joinToString(", "))
        notice?.let { TransferStatus86(stringResource(it), failed = it != Res.string.sync86_published) }
    }
    TallSheet {
        when {
            busy -> {
                head()
                TransferStatus86(stringResource(Res.string.common_checking))
                LunaSheetSkeleton(rows = 2)
            }
            restored != null -> TransferReviewPanel86(
                restored.text, restored.files.map { fileLine86(it.name, it.mime, it.size.toLong()) },
                claimed = restored.item.state == "claimed",
                canSend = connected && !state.running && state.inputRequests.isEmpty() && state.connectionRequest == null,
                onSend = {
                    act(sending = true) {
                        if (desk.send(restored) == SendOutcome.Sent) close()
                        else {
                            review = null
                            items = null
                            notice = Res.string.sync86_uncertain
                        }
                    }
                },
                onRemove = {
                    act {
                        desk.discard(restored.item)
                        items = items.orEmpty() - restored.item
                        review = null
                    }
                },
                onBack = { review = null },
                head = head,
            )
            source != null -> PageOverFoot(
                foot = {
                    SheetKeys {
                        Button(stringResource(Res.string.sync86_publish), onClick = {
                            act {
                                val result = desk.publish(source) { model.retireTransfer86(chat, open, source) }
                                items = items.orEmpty() + result
                                moving = null
                                notice = Res.string.sync86_published
                            }
                        }, size = ButtonSize.Large)
                        Button(stringResource(Res.string.common_back), onClick = { moving = null }, variant = ButtonVariant.Ghost)
                    }
                },
            ) {
                head()
                SheetNote(stringResource(Res.string.sync86_move_detail))
                TransferBody86(source.text, source.files.map { fileLine86(it.name, it.mimeType, it.size) })
            }
            else -> {
                val retry = unfinished
                val drafted = text.isNotBlank() || attachments.isNotEmpty()
                val movable = drafted && model.transferDraftAllowed86(chat)
                PageOverFoot(
                    // One key at a time, for what comes next. Once the list is there it is refreshed from its own heading.
                    foot = {
                        when {
                            retry != null -> SheetKeys {
                                Button(stringResource(Res.string.sync86_finish), onClick = {
                                    act {
                                        items = items.orEmpty() + desk.finish(retry)
                                        unfinished = null
                                        notice = Res.string.sync86_published
                                    }
                                }, size = ButtonSize.Large)
                            }
                            items == null && connected -> SheetKeys {
                                Button(stringResource(Res.string.sync86_refresh), onClick = refresh, size = ButtonSize.Large)
                            }
                            items != null && movable -> SheetKeys {
                                Button(stringResource(Res.string.sync86_move), onClick = {
                                    moving = TransferSource86(text, attachments)
                                }, size = ButtonSize.Large)
                            }
                        }
                    },
                ) {
                    head()
                    SheetNote(stringResource(Res.string.sync86_intro))
                    if (chat.durableStoredId == null) SheetNote(stringResource(Res.string.sync86_new), Modifier.padding(top = 10.dp))
                    if (!connected) SheetNote(stringResource(Res.string.sync86_offline), Modifier.padding(top = 10.dp), Theme[colors][textColor])
                    if (items != null && retry == null && drafted && !movable) {
                        SheetNote(stringResource(Res.string.sync86_plain), Modifier.padding(top = 10.dp), Theme[colors][textColor])
                    }
                    val held = waiting.filter { outbox?.transferable(chat, it) == true }
                    if (held.isNotEmpty()) LunaSheetLabel(stringResource(Res.string.chats3_search_on_device))
                    held.forEach { row ->
                        PendingTransfer86(row, items != null && retry == null,
                            pause = {
                                act {
                                    if (outbox?.pauseForTransfer(chat, row) != true) notice = Res.string.sync86_changed
                                }
                            },
                            move = { moving = TransferSource86(row.text, emptyList(), row) },
                        )
                    }
                    items?.let { remote ->
                        LunaSheetLabel(
                            stringResource(Res.string.obsidian_sheets_transfer_gateway),
                            count = remote.size.takeIf { it > 0 },
                            trailing = if (connected) ({
                                IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.sync86_refresh), onClick = refresh)
                            }) else null,
                        )
                        if (remote.isEmpty()) SheetNote(stringResource(Res.string.sync86_empty))
                        remote.forEach { item -> RemoteTransfer86(item) { act { review = desk.restore(item) } } }
                    }
                }
            }
        }
    }
}

/** A message that waits on this device for the gateway: it is held back first, then it can move. */
@Composable
private fun PendingTransfer86(row: OutboxEntry, ready: Boolean, pause: () -> Unit, move: () -> Unit) {
    val paused = row.pausedForTransfer
    TransferRow86(
        writtenAt = row.createdAtMillis,
        name = stringResource(Res.string.sync86_pending),
        words = row.text,
        note = if (paused) stringResource(Res.string.sync86_paused) else null,
        action = when {
            !paused -> stringResource(Res.string.sync86_pause)
            ready -> stringResource(Res.string.sync86_move_pending)
            else -> null
        },
        onAction = if (paused) move else pause,
    )
}

/** A draft or a message on the gateway, for any of the user's devices to take back. */
@Composable
private fun RemoteTransfer86(item: TransferItem86, restore: () -> Unit) {
    TransferRow86(
        writtenAt = item.createdAt,
        name = stringResource(if (item.kind == "draft") Res.string.sessions_status_draft else Res.string.sync86_pending),
        facts = listOfNotNull(
            if (item.files > 0) pluralStringResource(Res.plurals.moon_sheets_transfer_files, item.files, item.files) else null,
            formatBytes(item.bytes.toLong()),
        ),
        note = if (item.state == "claimed") stringResource(Res.string.sync86_claimed) else null,
        action = stringResource(Res.string.sync86_restore),
        onAction = restore,
    )
}

/**
 * One line of the ledger: the clock when it was written, its [name], how its own [words] begin, then the day where that
 * isn't today with what else there is to know, and a [note] on where it stands. The quiet [action] takes it a step on.
 */
@Composable
private fun TransferRow86(
    writtenAt: Long,
    name: String,
    words: String? = null,
    facts: List<String> = emptyList(),
    note: String? = null,
    action: String?,
    onAction: () -> Unit,
) {
    val use24Hour = uses24HourClock()
    val times = ledgerClockWidth(use24Hour)
    val clock = remember(writtenAt, use24Hour) { clockTime(localMoment(writtenAt), use24Hour, TimeWords.current) }
    val day = dayHeading(writtenAt / 1000).takeIf { it != TimeWords.current.today }
    val known = (listOfNotNull(day) + facts).joinToString(", ")
    val quiet = Theme[typography][bodySmall]
    val line: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {}
                .padding(horizontal = LunaSheetEdge, vertical = if (LocalDesktopLayout.current) 6.dp else 11.dp),
        ) {
            Text(
                clock,
                style = Theme[typography][caption],
                color = Theme[colors][textMuted],
                singleLine = true,
                overflow = TextOverflow.Clip,
                modifier = Modifier.width(times).alignByBaseline(),
            )
            Column(Modifier.weight(1f).alignByBaseline(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = lunaRowWords, color = Theme[colors][textColor])
                if (words != null) Text(words, style = quiet, color = Theme[colors][textSecondary], maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (known.isNotEmpty()) Text(known, style = quiet, color = Theme[colors][textTertiary])
                if (note != null) Text(note, style = quiet, color = Theme[colors][textSecondary])
            }
        }
    }
    if (action == null) {
        line()
    } else {
        LineAndKey(LunaSheetEdge + times, line) {
            Button(action, onClick = onAction, modifier = Modifier.heightIn(min = MinTouchTarget), variant = ButtonVariant.Ghost, size = ButtonSize.Small)
        }
    }
}

/**
 * A transfer taken back from the gateway, to look over: what it brings along and what it says, then the keys that send it
 * from here, once, or take it off the gateway, which is asked about first. One already [claimed] can only be read or
 * removed. [head] stands over it all.
 */
@Composable
internal fun TransferReviewPanel86(
    text: String, files: List<String>, claimed: Boolean, canSend: Boolean, onSend: () -> Unit, onRemove: () -> Unit, onBack: () -> Unit,
    head: @Composable () -> Unit = {},
) {
    var confirming by remember { mutableStateOf(false) }
    PageOverFoot(
        foot = {
            // Remove comes last here and the way back comes last in its question: a second tap doesn't delete. What is said
            // over the keys keeps both feet about as tall, so that this holds where the foot scrolls with the page too.
            if (confirming) {
                TransferAsk86(stringResource(Res.string.sync86_delete_detail))
                SheetKeys {
                    Button(stringResource(Res.string.sync86_delete), onClick = onRemove, variant = ButtonVariant.Danger)
                    Button(stringResource(Res.string.common_back), onClick = { confirming = false }, variant = ButtonVariant.Ghost)
                }
            } else {
                if (claimed || !canSend) TransferAsk86(stringResource(if (claimed) Res.string.sync86_claimed else Res.string.sync86_busy))
                SheetKeys {
                    if (!claimed) Button(stringResource(Res.string.sync86_send), onClick = onSend, size = ButtonSize.Large, enabled = canSend)
                    Button(stringResource(Res.string.common_back), onClick = onBack, variant = ButtonVariant.Ghost)
                    EndingWords(stringResource(Res.string.common_remove)) { confirming = true }
                }
            }
        },
    ) {
        head()
        if (!claimed) SheetNote(stringResource(Res.string.sync86_review))
        TransferBody86(text, files)
    }
}

/** What moves, whole: its files, then its words as they were written. */
@Composable
private fun TransferBody86(text: String, files: List<String>) {
    if (files.isNotEmpty()) {
        LunaSheetCard(Modifier.padding(top = 6.dp)) { files.forEach { LunaSheetRow(it, icon = Glyphs.FileText, titleMaxLines = 3) } }
    }
    if (text.isNotEmpty()) PlainText(text, Theme[typography][section], Modifier.padding(horizontal = LunaSheetEdge, vertical = 12.dp))
}

/** A file on one line: its name, what kind it is and how large. */
private fun fileLine86(name: String, type: String, bytes: Long): String = "$name, $type, ${formatBytes(bytes)}"

/** What goes on, or how the last thing asked for went. It is read out as it appears. */
@Composable
private fun TransferStatus86(words: String, failed: Boolean = false) = SheetNote(
    words,
    Modifier.padding(bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
    Theme[colors][if (failed) danger else textColor],
)

/** What to know before one of the keys right under it. */
@Composable
private fun TransferAsk86(words: String) = SheetNote(words, Modifier.padding(top = 14.dp), Theme[colors][textColor])
