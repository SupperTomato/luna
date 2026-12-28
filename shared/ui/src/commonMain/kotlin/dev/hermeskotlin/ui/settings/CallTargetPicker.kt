@file:OptIn(kotlinx.coroutines.FlowPreview::class)

package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.core.profiles.Profile
import dev.hermeskotlin.core.sessions.SessionPage
import dev.hermeskotlin.core.settings.CallTarget
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.Bot
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessageSquarePlus
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.bots.BotAvatar
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.PageBack
import dev.hermeskotlin.ui.home.worldSeed
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.stringResource

/** Where Call Hermes goes: a new chat, a saved one or a bot, kept for each gateway. */
@Composable
internal fun CallTargetPicker(
    gateway: SavedGateway,
    viewModel: SettingsViewModel,
    faces: BotFaces,
    onDismiss: () -> Unit,
    onSelect: (CallTarget) -> Unit,
) {
    val prefs by viewModel.settings.collectAsStateWithLifecycle()
    ChatPicker(
        words = ChatPickerWords(
            title = stringResource(Res.string.call_target_title),
            fresh = stringResource(Res.string.call_target_new_session),
            freshDetail = stringResource(Res.string.call_target_new_session_detail),
            chatDetail = stringResource(Res.string.call_target_existing_detail),
            botDetail = stringResource(Res.string.call_target_bot_detail),
        ),
        gateway = gateway,
        viewModel = viewModel,
        faces = faces,
        picked = (prefs.callTargets[gateway.url] ?: CallTarget()).takeIf { it.valid },
        onDismiss = onDismiss,
        onSelect = onSelect,
    )
}

/**
 * What a [ChatPicker] says where Call Hermes and the phone's assistant differ: its title, a new chat and what that means,
 * and the lines under the saved chats and the bots.
 */
internal class ChatPickerWords(val title: String, val fresh: String, val freshDetail: String, val chatDetail: String, val botDetail: String)

/** The ways to go a [ChatPicker] starts with, and the two lists behind them. */
private enum class ChatPickerStep { Start, Chats, Bots }

/**
 * Picks who talking goes to, from the lists the sidebars have too: a new chat, one of the [gateway]'s saved chats, found
 * by its title or words said in it, or a bot. The sheet starts with the ways to go, the one in use naming what is picked;
 * a list is a step behind its way, with Back before the title. [onSetUp] adds a last row that makes a bot for it.
 */
@Composable
internal fun ChatPicker(
    words: ChatPickerWords,
    gateway: SavedGateway,
    viewModel: SettingsViewModel,
    faces: BotFaces,
    picked: CallTarget?,
    onDismiss: () -> Unit,
    onSetUp: (() -> Unit)? = null,
    onSelect: (CallTarget) -> Unit,
) {
    var step by remember(gateway.url) { mutableStateOf(ChatPickerStep.Start) }
    var offset by remember(gateway.url) { mutableStateOf(0) }
    var profiles by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var chats by remember { mutableStateOf(SessionPage()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }
    val query = rememberTextFieldState()
    var searched by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        // Typing settles before the gateway is asked.
        snapshotFlow { query.text.toString().trim() }.distinctUntilChanged().debounce(CHAT_SEARCH_SETTLE_MS).collect { searched = it }
    }
    LaunchedEffect(gateway.url, step, offset, retry, searched) {
        if (step == ChatPickerStep.Start) return@LaunchedEffect
        loading = true
        error = null
        if (step == ChatPickerStep.Bots) {
            val result = viewModel.callProfiles(gateway)
            if (result is ApiResult.Success) profiles = result.value.profiles else error = result.errorMessage
        } else if (searched.isNotEmpty()) {
            // What a search finds comes as one list; the pages are the latest chats'.
            val result = viewModel.assistantChats(gateway, searched)
            if (result is ApiResult.Success) chats = SessionPage(sessions = result.value, total = result.value.size) else error = result.errorMessage
        } else {
            val result = viewModel.callSessions(gateway, offset)
            if (result is ApiResult.Success) chats = result.value else error = result.errorMessage
        }
        loading = false
    }
    // On its way from the tap on: a list says that it's empty only once it has been asked for.
    val go: (ChatPickerStep) -> Unit = { to ->
        loading = to != ChatPickerStep.Start
        error = null
        offset = 0
        step = to
    }
    val back: (() -> Unit)? = if (step == ChatPickerStep.Start) null else ({ go(ChatPickerStep.Start) })
    // The bot or the chat in use, named by its way: a bot may have another name since it was picked.
    val chosen = picked?.let { now -> now.profile?.let { name -> faces.bots.firstOrNull { it.name == name }?.label } ?: now.label }
    BottomSheet(visible = true, onDismiss = onDismiss, onEscape = back) {
        CompositionLocalProvider(LocalIndication provides rememberLunaPress()) {
            // As tall without Back as with it, so the title keeps its line from step to step.
            LunaSheetTitle(words.title, modifier = Modifier.heightIn(min = 64.dp), leading = if (back == null) null else ({ PickerBack(back) }))
            val searches = step == ChatPickerStep.Chats
            if (searches) {
                TextField(
                    query,
                    Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, bottom = 8.dp),
                    placeholder = stringResource(Res.string.port4_gl_call_search),
                    leadingIcon = Glyphs.Search,
                    clearable = true,
                )
            }
            // Under the search the list keeps its height, so the field stays where it is while what it finds comes and goes.
            Box(Modifier.fillMaxWidth().weight(1f, fill = false).then(if (searches) Modifier.height(LIST_MOST) else Modifier.heightIn(max = LIST_MOST))) {
                val trouble = error
                when {
                    loading -> LunaSheetSkeleton(rows = 5)
                    trouble != null -> LunaSheetEmpty(
                        icon = Glyphs.CloudOff,
                        title = stringResource(if (searches) Res.string.sessions_load_failed else Res.string.bots_load_failed),
                        body = trouble,
                        modifier = Modifier.verticalScrollWithBar(),
                        error = true,
                        action = { Button(stringResource(Res.string.call_target_try_again), onClick = { retry++ }, variant = ButtonVariant.Secondary) },
                    )
                    searches && chats.sessions.isEmpty() && offset == 0 -> LunaSheetEmpty(
                        icon = Glyphs.MessagesSquare,
                        title = stringResource(if (searched.isEmpty()) Res.string.call_target_no_sessions else Res.string.port4_gl_call_no_matches),
                    )
                    step == ChatPickerStep.Bots && profiles.isEmpty() -> LunaSheetEmpty(Glyphs.Bot, stringResource(Res.string.call_target_no_bots))
                    // Each list, page and search starts at its top.
                    else -> FadingColumn(Modifier.fillMaxWidth().selectableGroup(), state = remember(step, offset, searched) { LazyListState() }) {
                        when (step) {
                            ChatPickerStep.Start -> {
                                item {
                                    ChatPickRow(words.fresh, words.freshDetail, picked != null && picked.sessionId == null && picked.profile == null, onClick = { onSelect(CallTarget()) }) {
                                        LunaIconTile(Glyphs.MessageSquarePlus)
                                    }
                                }
                                item {
                                    val inUse = picked?.sessionId != null
                                    ChatPickRow(stringResource(Res.string.call_target_existing), if (inUse) chosen else words.chatDetail, inUse, onClick = { go(ChatPickerStep.Chats) }) {
                                        LunaIconTile(Glyphs.MessagesSquare)
                                    }
                                }
                                item {
                                    val inUse = picked?.profile != null
                                    ChatPickRow(stringResource(Res.string.call_target_bot), if (inUse) chosen else words.botDetail, inUse, onClick = { go(ChatPickerStep.Bots) }) {
                                        LunaIconTile(Glyphs.Bot)
                                    }
                                }
                                if (onSetUp != null) item {
                                    ChatPickRow(stringResource(Res.string.port_ae_setup_title), stringResource(Res.string.port_ae_setup_card_detail), picked = null, onClick = onSetUp) {
                                        LunaIconTile(Glyphs.AudioLines)
                                    }
                                }
                            }
                            ChatPickerStep.Bots -> items(profiles) { profile ->
                                val bot = faces.bots.firstOrNull { it.name == profile.name } ?: Bot(
                                    name = profile.name,
                                    displayName = if (profile.isDefault) profile.displayName else profile.label,
                                )
                                ChatPickRow(bot.label, null, picked?.profile == bot.name, onClick = { onSelect(CallTarget(profile = bot.name, label = bot.label)) }) {
                                    BotAvatar(bot, faces.picture(bot), size = LunaMarkColumn)
                                }
                            }
                            ChatPickerStep.Chats -> {
                                items(chats.sessions) { chat ->
                                    // The words that were found; an untitled chat is named by its first ones already.
                                    val said = ((if (searched.isEmpty()) null else chat.snippet) ?: chat.preview)?.takeIf { it.isNotBlank() && it != chat.displayTitle }
                                    ChatPickRow(
                                        chat.displayTitle,
                                        said ?: stringResource(Res.string.call_target_continue),
                                        picked?.sessionId == chat.id,
                                        onClick = { onSelect(CallTarget(sessionId = chat.id, label = chat.displayTitle)) },
                                    ) { World(chat.worldSeed, size = LunaMarkColumn) }
                                }
                                // Pinned rows can be backfilled outside the requested 50-session window.
                                val more = offset + CHAT_PAGE < chats.total
                                if (searched.isEmpty() && (offset > 0 || more)) item {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = SheetGutter, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (offset > 0) {
                                            Button(
                                                stringResource(Res.string.call_target_previous),
                                                onClick = { offset = (offset - CHAT_PAGE).coerceAtLeast(0) },
                                                variant = ButtonVariant.Secondary,
                                                size = ButtonSize.Small,
                                            )
                                        }
                                        if (more) {
                                            Button(stringResource(Res.string.call_target_next), onClick = { offset += CHAT_PAGE }, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Someone or something talking can go to: its [mark], its name and a quiet line, and the moon at the end, full for the
 * one [picked]. Without that it's a row that does something, and has no moon.
 */
@Composable
private fun ChatPickRow(name: String, detail: String?, picked: Boolean?, onClick: () -> Unit, mark: @Composable () -> Unit) {
    val tap = if (picked == null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.selectable(selected = picked, role = Role.RadioButton, onClick = onClick)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = SheetGutter - LunaRowInset)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .then(tap)
            .heightIn(min = 60.dp)
            .padding(horizontal = LunaRowInset, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        mark()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(name, style = lunaRowWords, color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail != null) {
                Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (picked != null) {
            PhaseMark(if (picked) 1f else 0f, size = 18.dp, contentDescription = if (picked) stringResource(Res.string.call_target_selected) else null)
        }
    }
}

/** Back before a sheet's title: its tip on the margin, as on a page, and the title after it over the words of the rows. */
@Composable
private fun PickerBack(onBack: () -> Unit) {
    val out = if (LocalDesktopLayout.current) (-14).dp else (-20).dp
    Box(Modifier.width(30.dp).wrapContentWidth(Alignment.Start, unbounded = true).offset(x = out)) { PageBack(onBack) }
}

/** The most height a list has in its sheet. */
private val LIST_MOST = 440.dp

/** How many of the saved chats the gateway sends at a time. */
private const val CHAT_PAGE = 50

/** How long typing in the search settles before the gateway is asked. */
private const val CHAT_SEARCH_SETTLE_MS = 300L
