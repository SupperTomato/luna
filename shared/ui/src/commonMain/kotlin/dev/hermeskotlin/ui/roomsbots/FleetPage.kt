package dev.hermeskotlin.ui.roomsbots

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.chat.AttentionTracker
import dev.hermeskotlin.core.chat.Waiting
import dev.hermeskotlin.core.chats3.AllProfilesChatsApi
import dev.hermeskotlin.core.chats3.ProfiledChat
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.profiles.ProfileRoster
import dev.hermeskotlin.core.roomsbots.FLEET_REFRESH_MS
import dev.hermeskotlin.core.roomsbots.FleetCard
import dev.hermeskotlin.core.roomsbots.FleetLive
import dev.hermeskotlin.core.roomsbots.FleetState
import dev.hermeskotlin.core.roomsbots.fleetBoard
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.Bot
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Send
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.bots.DialogBody
import dev.hermeskotlin.ui.bots.PeopleFace
import dev.hermeskotlin.ui.bots.PeopleGutter
import dev.hermeskotlin.ui.bots.PeopleHeader
import dev.hermeskotlin.ui.bots.PeopleNotice
import dev.hermeskotlin.ui.bots.PlainField
import dev.hermeskotlin.ui.bots.peopleRow
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.chats3.Chats3Opener
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.LocalPageEnd
import dev.hermeskotlin.ui.home.LunaGutter
import dev.hermeskotlin.ui.home.worldSeed
import dev.hermeskotlin.ui.memorybots.SheetKey
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.rooms.Asked
import dev.hermeskotlin.ui.rooms.WorkingSheet
import dev.hermeskotlin.ui.sessions.RowStatus
import dev.hermeskotlin.ui.sessions.SubpageHeader
import dev.hermeskotlin.ui.sessions.chatListTitle5
import dev.hermeskotlin.ui.sessions.shortAge
import dev.hermeskotlin.ui.sessions.waitingWord
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Fleet: every bot's chats that wait for the user, are at work or were done within the last half hour, then the last
 * idle ones, each kind under its name. What goes on in them comes from the statuses the app follows anyway, and the list of
 * chats is read only while the page is on screen. A prompt can go to any of them from here.
 */
@Composable
internal fun FleetPage(gateway: SavedGateway, roster: ProfileRoster?, opener: Chats3Opener, statuses: Map<String, RowStatus>, onBack: () -> Unit) {
    val api = remember { koinOrNull<AllProfilesChatsApi>() }
    val bots = remember { koinOrNull<BotsApi>() }
    val attention = remember { koinOrNull<AttentionTracker>() }
    val waiting by (attention?.waiting ?: MutableStateFlow(emptyMap())).collectAsState()
    var chats by remember(gateway.url) { mutableStateOf<List<ProfiledChat>?>(null) }
    var error by remember(gateway.url) { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    // Ages and the waning moons go on with each read, whether or not it brought anything.
    var reads by remember { mutableIntStateOf(0) }
    LaunchedEffect(gateway.url, reload) {
        val read = api ?: return@LaunchedEffect
        // Only while the page is on screen: leaving it ends this loop.
        while (true) {
            when (val result = read.list(gateway.gatewayUrl) { roster?.profiles?.map { it.name }.orEmpty() }) {
                is ApiResult.Success -> { chats = result.value.chats; error = null }
                is ApiResult.Failed -> error = result.message
                is ApiResult.Unavailable -> error = result.message
                else -> error = ""
            }
            reads++
            delay(FLEET_REFRESH_MS)
        }
    }
    val labels = remember(roster) { roster?.profiles?.associate { it.name to it.label }.orEmpty() }
    val waitsFor = { chat: ProfiledChat -> waiting[chat.session.id] ?: statuses[chat.session.id]?.waiting }
    val cards = remember(chats, waiting, statuses, reads) {
        val live = chats.orEmpty().associate { chat ->
            val status = statuses[chat.session.id]
            chat.session.id to FleetLive(
                running = status?.running == true,
                waitingOn = waitsFor(chat)?.label,
                subagents = status?.background?.subagents ?: 0,
            )
        }
        fleetBoard(chats.orEmpty(), live, Clock.System.now().toEpochMilliseconds() / 1000.0)
    }

    val scope = rememberCoroutineScope()
    // The chat a prompt is written for, whether it is on its way, why it didn't go, and the chat the last one went to.
    var asked by remember(gateway.url) { mutableStateOf<ProfiledChat?>(null) }
    var sending by remember(gateway.url) { mutableStateOf(false) }
    var failure by remember(gateway.url) { mutableStateOf<String?>(null) }
    var sentTo by remember(gateway.url) { mutableStateOf<String?>(null) }
    LaunchedEffect(sentTo) {
        if (sentTo != null) {
            delay(SENT_SHOWN_MS)
            sentTo = null
        }
    }
    val failed = stringResource(Res.string.fleet_send_failed)
    val send = { to: BotsApi, chat: ProfiledChat, words: String ->
        sending = true
        failure = null
        scope.launch {
            try {
                to.sendToChat(chat.profile, chat.session.id, words)
                sentTo = chat.key
                asked = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = listOfNotNull(failed, e.message).joinToString(" ")
            } finally {
                sending = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        SubpageHeader(title = stringResource(Res.string.fleet_title), onBack = onBack, subtitle = stringResource(Res.string.fleet_detail), actions = {
            IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.fleet_refresh), onClick = { reload++ })
        })
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                chats == null && error == null -> ListSkeleton()
                chats == null -> EmptyState(Glyphs.CloudOff, stringResource(Res.string.fleet_error), error.orEmpty(), error = true) {
                    Button(stringResource(Res.string.fleet_refresh), onClick = { reload++ }, variant = ButtonVariant.Secondary)
                }
                cards.isEmpty() -> EmptyState(Glyphs.Bot, stringResource(Res.string.fleet_empty), stringResource(Res.string.moon_people_fleet_empty))
                else -> ScrollbarBox(Modifier.fillMaxSize()) { list ->
                    LazyColumn(
                        state = list,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = PeopleGutter, end = PeopleGutter, bottom = 24.dp + LocalPageEnd.current),
                    ) {
                        // The chats of the last read that went well are still there.
                        if (error != null) item(key = "error") { PeopleNotice(Glyphs.CloudOff, stringResource(Res.string.fleet_error), trouble = true) }
                        cards.groupBy { it.state }.entries.forEachIndexed { i, (state, group) ->
                            // Of the idle ones only the last few are here, so how many isn't told.
                            item(key = state.name) { PeopleHeader(stringResource(state.word), count = if (state == FleetState.Idle) 0 else group.size, top = if (i == 0) 0.dp else 12.dp) }
                            items(group, key = { it.chat.key }) { card ->
                                val chat = card.chat
                                FleetRow(
                                    card,
                                    bot = labels[chat.profile] ?: chat.profile,
                                    waitsFor = waitsFor(chat),
                                    sent = sentTo == chat.key,
                                    onOpen = { opener.open(chat.profile, chat.session) },
                                    onPrompt = if (bots == null) null else {
                                        {
                                            failure = null
                                            asked = chat
                                        }
                                    },
                                    promptReady = !sending,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (bots != null) Asked(asked) { chat, open ->
        PromptSheet(chat, labels[chat.profile] ?: chat.profile, open, sending, failure, onSend = { send(bots, chat, it) }, onDismiss = { asked = null })
    }
}

/**
 * One chat: its world with how it is as a small moon, its name, what it waits for, then whose it is and when it last moved.
 * Tapping it opens it; the key at its end is for a prompt ([onPrompt]; null where none can be sent).
 */
@Composable
private fun FleetRow(card: FleetCard, bot: String, waitsFor: Waiting?, sent: Boolean, onOpen: () -> Unit, onPrompt: (() -> Unit)?, promptReady: Boolean) {
    val session = card.chat.session
    val title = chatListTitle5(session)
    Row(
        Modifier
            .fillMaxWidth()
            .peopleRow()
            .handCursor()
            .clickable(interactionSource = null, indication = rememberHoverIndication(Theme[colors][text]), role = Role.Button, onClick = onOpen)
            .heightIn(min = 68.dp)
            .padding(start = LunaGutter, end = if (onPrompt == null) LunaGutter else 0.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(session.worldSeed, size = PeopleFace, mark = fleetMark(card))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = lunaRowWords, color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (waitsFor != null) Text(stringResource(waitingWord(waitsFor)), style = Theme[typography][bodySmall], color = Theme[colors][eclipse])
            if (sent) {
                Text(
                    stringResource(Res.string.fleet_sent),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textSecondary],
                )
            } else {
                val facts = listOf(
                    bot,
                    if (card.subagents > 0) stringResource(Res.string.fleet_subagents, card.subagents) else "",
                    shortAge(session.activityAt),
                )
                Text(
                    facts.filter { it.isNotEmpty() }.joinToString(", "),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textTertiary],
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onPrompt != null) IconButton(
            Glyphs.Send,
            contentDescription = stringResource(Res.string.fleet_send_here, title),
            onClick = onPrompt,
            // Its glyph, not its target, ends where the head's keys do.
            modifier = Modifier.offset(x = if (LocalDesktopLayout.current) 0.dp else 3.dp),
            enabled = promptReady,
            tint = Theme[colors][textTertiary],
        )
    }
}

/** What to send to one chat, which takes it as if it had been typed there. */
@Composable
private fun PromptSheet(chat: ProfiledChat, bot: String, open: Boolean, sending: Boolean, failure: String?, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    val words = remember { TextFieldState() }
    WorkingSheet(open, busy = sending, onDismiss = onDismiss) {
        LunaSheetTitle(chatListTitle5(chat.session), bot, leading = { World(chat.session.worldSeed, size = 44.dp) })
        DialogBody(spacing = 0.dp) {
            PlainField(
                words,
                stringResource(Res.string.fleet_prompt_hint),
                Modifier.padding(horizontal = LunaSheetEdge),
                error = failure,
                maxLines = 6,
                enabled = !sending,
                autofocus = true,
            )
        }
        SheetKey(
            stringResource(Res.string.fleet_send),
            onClick = { onSend(words.text.toString().trim()) },
            enabled = words.text.isNotBlank() && !sending,
            loading = sending,
        )
    }
}

/**
 * The small moon a chat's world wears in the Fleet: copper while it waits for the user, half lit while it is at work, and
 * once it is done a full one that wanes over the half hour it stays.
 */
internal fun fleetMark(card: FleetCard): WorldMark? = when (card.state) {
    FleetState.NeedsYou -> WorldMark(1f, PhaseTone.NeedsYou)
    FleetState.Running -> WorldMark(0.5f, PhaseTone.Working)
    FleetState.Completed -> WorldMark(card.fade, PhaseTone.Lit)
    FleetState.Idle -> null
}

private val FleetState.word: StringResource
    get() = when (this) {
        FleetState.NeedsYou -> Res.string.fleet_state_needs_you
        FleetState.Running -> Res.string.fleet_state_running
        FleetState.Completed -> Res.string.fleet_state_completed
        FleetState.Idle -> Res.string.fleet_state_idle
    }

/** How long a chat says that a prompt went to it. */
private const val SENT_SHOWN_MS = 6_000L
