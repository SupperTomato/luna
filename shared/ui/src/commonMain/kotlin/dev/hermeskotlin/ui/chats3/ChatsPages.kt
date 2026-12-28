package dev.hermeskotlin.ui.chats3

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.chat.AttentionTracker
import dev.hermeskotlin.core.chats3.AllProfilesChatsApi
import dev.hermeskotlin.core.chats3.AllProfilesFilter
import dev.hermeskotlin.core.chats3.AllProfilesState
import dev.hermeskotlin.core.chats3.CachedChatHit
import dev.hermeskotlin.core.chats3.CachedChatSearch
import dev.hermeskotlin.core.chats3.ProfiledChat
import dev.hermeskotlin.core.chats3.SavedMessage
import dev.hermeskotlin.core.chats3.SavedMessagesStore
import dev.hermeskotlin.core.chats3.allProfilesState
import dev.hermeskotlin.core.chats3.keeps
import dev.hermeskotlin.core.chats3.searchSavedMessages
import dev.hermeskotlin.core.chats3.searchSnippet
import dev.hermeskotlin.core.chats3.searchWords
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.profiles.ProfileRoster
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.voice.speakableText
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.sidewaysScroll
import dev.hermeskotlin.designsystem.icons.Bookmark
import dev.hermeskotlin.designsystem.icons.BookmarkMinus
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessageSquare
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.LocalPageEnd
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.relativeTime
import dev.hermeskotlin.ui.home.LunaGutter
import dev.hermeskotlin.ui.home.LunaListSide
import dev.hermeskotlin.ui.home.LunaSectionLabel
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.ListWords
import dev.hermeskotlin.ui.sessions.RowStatus
import dev.hermeskotlin.ui.sessions.SessionDateBucket
import dev.hermeskotlin.ui.sessions.SheetHairline
import dev.hermeskotlin.ui.sessions.SheetKeys
import dev.hermeskotlin.ui.sessions.SubpageHeader
import dev.hermeskotlin.ui.sessions.groupByDateBucket
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The chats3 pages the sidebar opens in place of its list. */
enum class Chats3Page { AllProfiles, Saved }

private inline fun <reified T : Any> koinOrNull(): T? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<T>() }.getOrNull()

/**
 * Opens a chat of [profile] (a profile name): in the list's own profile as any of its chats, in another one as that
 * profile's chat (the way a bot's other chats open).
 */
class Chats3Opener(
    val activeProfile: String?,
    val openHere: (SessionSummary) -> Unit,
    val openInProfile: (Bot, String, String) -> Unit,
) {
    fun open(profile: String?, session: SessionSummary) {
        if (profile == null || profile == activeProfile) openHere(session)
        else openInProfile(Bot(name = profile), session.id, session.displayTitle)
    }
}

@Composable
internal fun Chats3PageView(
    page: Chats3Page,
    gateway: SavedGateway,
    profile: String?,
    roster: ProfileRoster?,
    opener: Chats3Opener,
    statuses: Map<String, RowStatus>,
    onBack: () -> Unit,
) {
    when (page) {
        Chats3Page.AllProfiles -> AllProfilesPage(gateway, roster, opener, statuses, onBack)
        Chats3Page.Saved -> SavedMessagesPage(gateway, profile, opener, onBack)
    }
}

/** Every profile's chats in one list, newest first under the days as Home has its own, each with its profile and state. */
@Composable
private fun AllProfilesPage(gateway: SavedGateway, roster: ProfileRoster?, opener: Chats3Opener, statuses: Map<String, RowStatus>, onBack: () -> Unit) {
    val api = remember { koinOrNull<AllProfilesChatsApi>() }
    val attention = remember { koinOrNull<AttentionTracker>() }
    val waiting by (attention?.waiting ?: MutableStateFlow(emptyMap())).collectAsState()
    var chats by remember(gateway.url) { mutableStateOf<List<ProfiledChat>?>(null) }
    var failed by remember(gateway.url) { mutableStateOf<List<String>>(emptyList()) }
    var error by remember(gateway.url) { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf(AllProfilesFilter.All) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(gateway.url, reload) {
        val read = api ?: return@LaunchedEffect
        error = null
        when (val result = read.list(gateway.gatewayUrl) { roster?.profiles?.map { it.name }.orEmpty() }) {
            is ApiResult.Success -> {
                chats = result.value.chats
                failed = result.value.failedProfiles
            }
            is ApiResult.Failed -> error = result.message
            is ApiResult.Unavailable -> error = result.message
            else -> error = ""
        }
    }
    val labels = remember(roster) { roster?.profiles?.associate { it.name to it.label }.orEmpty() }
    val stated = remember(chats, waiting, statuses) {
        chats.orEmpty().map {
            val status = statuses[it.session.id]
            it to allProfilesState(it, status?.running == true, waiting[it.session.id] != null || status?.waiting != null)
        }
    }
    Column(Modifier.fillMaxSize()) {
        SubpageHeader(title = stringResource(Res.string.chats3_all_profiles), onBack = onBack, actions = {
            IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.chats3_refresh), onClick = { reload++ })
        })
        Row(Modifier.fillMaxWidth().sidewaysScroll().padding(horizontal = PageGutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (f in AllProfilesFilter.entries) {
                Chip(
                    text = stringResource(filterLabel(f)),
                    count = stated.count { (chat, state) -> f.keeps(chat, state) }.takeIf { f != AllProfilesFilter.All && it > 0 },
                    selected = filter == f,
                    onClick = { filter = f },
                )
            }
        }
        if (failed.isNotEmpty()) {
            Box(Modifier.padding(horizontal = LunaListSide)) { ListWords(stringResource(Res.string.chats3_all_profiles_failed, failed.joinToString(", ") { labels[it] ?: it })) }
        }
        val shown = remember(stated, filter) { byDay(stated.filter { (chat, state) -> filter.keeps(chat, state) }) { it.first.session } }
        when {
            chats == null && error == null -> ListSkeleton()
            error != null -> EmptyState(Glyphs.CloudOff, stringResource(Res.string.chats3_all_profiles_error), error.orEmpty(), error = true) {
                Button(stringResource(Res.string.chats3_refresh), onClick = { reload++ }, variant = ButtonVariant.Secondary)
            }
            shown.isEmpty() -> EmptyState(Glyphs.MessageSquare, stringResource(Res.string.chats3_all_profiles_empty), body = "")
            else -> FadingColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = LunaListSide, end = LunaListSide, bottom = LocalPageEnd.current + 16.dp)) {
                shown.forEach { (day, rows) ->
                    item(key = day, contentType = "day") { LunaSectionLabel(stringResource(day.words)) }
                    items(rows, key = { it.first.key }, contentType = { "chat" }) { (chat, state) ->
                        AllProfilesRow(chat, labels[chat.profile] ?: chat.profile, state) { opener.open(chat.profile, chat.session) }
                    }
                }
            }
        }
    }
}

private fun filterLabel(filter: AllProfilesFilter) = when (filter) {
    AllProfilesFilter.All -> Res.string.chats3_filter_all
    AllProfilesFilter.Active -> Res.string.chats3_filter_active
    AllProfilesFilter.Unread -> Res.string.chats3_filter_unread
}

/** [items] under the days Home groups its chats by, each item by when its [chat] was last active; they keep their order. */
internal fun <T> byDay(items: List<T>, nowMillis: Long = Clock.System.now().toEpochMilliseconds(), chat: (T) -> SessionSummary): List<Pair<SessionDateBucket, List<T>>> =
    items.groupBy { groupByDateBucket(listOf(chat(it)), nowMillis).single().first }.toList().sortedBy { (day, _) -> day }

/** A day's name, as Home's list has it. */
private val SessionDateBucket.words: StringResource
    get() = when (this) {
        SessionDateBucket.Today -> Res.string.luna_shell_section_today
        SessionDateBucket.Yesterday -> Res.string.luna_shell_section_yesterday
        SessionDateBucket.Previous7Days -> Res.string.luna_shell_section_week
        SessionDateBucket.Older -> Res.string.luna_shell_section_earlier
    }

/** A chat of one of the profiles: when it was last active, its title, then whose it is and what goes on in it. */
@Composable
private fun AllProfilesRow(chat: ProfiledChat, profileLabel: String, state: AllProfilesState, onOpen: () -> Unit) {
    val doing = when (state) {
        AllProfilesState.Working -> Res.string.chats3_state_working
        AllProfilesState.NeedsYou -> Res.string.chats3_state_needs_you
        AllProfilesState.NewReply -> Res.string.chats3_state_new_reply
        AllProfilesState.Ready -> null
    }
    LedgerRow(
        time = ledgerTime(chat.session.activityAt),
        title = chat.session.displayTitle,
        modifier = Modifier.opens(onOpen),
        detail = listOfNotNull(profileLabel, doing?.let { stringResource(it) }).joinToString(", "),
        fresh = state == AllProfilesState.NewReply,
        detailColor = when (state) {
            AllProfilesState.NeedsYou -> PhaseTone.NeedsYou.color()
            AllProfilesState.Ready -> Theme[colors][textTertiary]
            else -> Theme[colors][textSecondary]
        },
        gutter = LunaGutter,
        // The line says it in words; the moon only repeats it.
        mark = when (state) {
            AllProfilesState.Working -> ({ PhaseMark(0.5f, tone = PhaseTone.Working) })
            AllProfilesState.NeedsYou -> ({ PhaseMark(1f, tone = PhaseTone.NeedsYou) })
            AllProfilesState.NewReply -> ({ PhaseMark(1f, size = 11.dp) })
            AllProfilesState.Ready -> null
        },
    )
}

/** A row that opens what it names, lit under a pointer from side to side of the list. */
@Composable
private fun Modifier.opens(onOpen: () -> Unit): Modifier {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    return clip(shape).handCursor().clickable(null, rememberHoverIndication(Theme[colors][text], shape), role = Role.Button, onClick = onOpen)
}

/** Whose chat a row is about, in a quiet word. */
@Composable
internal fun ProfileBadge(label: String) =
    Text(label, style = Theme[typography][caption], color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis)

/** The saved messages of this gateway, set as lines copied out of a book: what was said, and under it in which chat. */
@Composable
private fun SavedMessagesPage(gateway: SavedGateway, profile: String?, opener: Chats3Opener, onBack: () -> Unit) {
    val store = remember { koinOrNull<SavedMessagesStore>() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(store) { store?.load() }
    val all by (store?.saved ?: MutableStateFlow(emptyList())).collectAsState()
    val mine = all.filter { it.gateway == gateway.gatewayUrl.value }
    var shown by remember { mutableStateOf<SavedMessage?>(null) }
    var removed by remember { mutableStateOf<SavedMessage?>(null) }
    LaunchedEffect(removed) {
        if (removed != null) {
            delay(5_000)
            removed = null
        }
    }
    val end = LocalPageEnd.current
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SubpageHeader(title = stringResource(Res.string.chats3_saved), onBack = onBack, subtitle = stringResource(Res.string.chats3_saved_detail))
            if (mine.isEmpty()) {
                EmptyState(Glyphs.Bookmark, stringResource(Res.string.chats3_saved_empty), stringResource(Res.string.chats3_saved_empty_detail))
            } else FadingColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = LunaListSide, end = LunaListSide, bottom = end + 16.dp)) {
                items(mine, key = { it.id }) { saved -> SavedRow(saved) { shown = saved } }
            }
        }
        removed?.let { gone ->
            Toast(
                stringResource(Res.string.chats3_saved_removed),
                modifier = Modifier.align(Alignment.BottomCenter).padding(start = 14.dp, end = 14.dp, bottom = end + 14.dp),
                actionLabel = stringResource(Res.string.chats3_undo),
                onAction = {
                    removed = null
                    scope.launch { store?.restore(gone) }
                },
            )
        }
    }
    SavedMessageSheet(
        shown,
        onDismiss = { shown = null },
        onOpen = { saved ->
            shown = null
            opener.open(saved.profile ?: profile, SessionSummary(saved.sessionId, title = saved.chatTitle))
        },
        onRemove = { saved ->
            shown = null
            scope.launch { removed = store?.remove(saved.id) }
        },
    )
}

/** What was said, in the serif and without its formatting's marks, over its chat's world and name and when it was saved. */
@Composable
private fun SavedRow(saved: SavedMessage, onOpen: () -> Unit) {
    // Code alone has no words to it: then it's quoted as it is.
    val words = remember(saved.text) { speakableText(saved.text).ifEmpty { saved.text.trim() } }
    Column(
        Modifier.fillMaxWidth().opens(onOpen).padding(horizontal = LunaGutter, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(words, style = Theme[typography][section], color = Theme[colors][text], maxLines = 4, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            World(saved.sessionId, size = 18.dp)
            Text(
                saved.chatTitle?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.chats3_saved_untitled),
                style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(relativeTime(saved.savedAt / 1000.0), style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1)
        }
    }
}

/** A saved message whole, under its chat's name: to read, to copy, to go to where it was said, or to take off the list. */
@Composable
private fun SavedMessageSheet(saved: SavedMessage?, onDismiss: () -> Unit, onOpen: (SavedMessage) -> Unit, onRemove: (SavedMessage) -> Unit) {
    var last by remember { mutableStateOf(saved) }
    if (saved != null) last = saved
    val shown = last ?: return
    @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
    BottomSheet(visible = saved != null, onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
            SheetHeader(shown.chatTitle?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.chats3_saved_untitled), relativeTime(shown.savedAt / 1000.0))
            SelectionContainer(Modifier.padding(horizontal = SheetGutter)) {
                Text(shown.text, style = Theme[typography][body], color = Theme[colors][text])
            }
            SheetHairline()
            SheetAction(stringResource(Res.string.chats3_remove), Glyphs.BookmarkMinus, onClick = { onRemove(shown) }, destructive = true)
        }
        SheetKeys(quiet = { Button(stringResource(Res.string.chats3_copy), onClick = { clipboard.setText(AnnotatedString(shown.text)) }, variant = ButtonVariant.Ghost, size = ButtonSize.Large) }) {
            Button(stringResource(Res.string.chats3_open_in_chat), onClick = { onOpen(shown) }, size = ButtonSize.Large)
        }
    }
}

/**
 * Over the sidebar's search results: saved messages that match, and (when the gateway's search couldn't answer, or
 * always while it's out of reach) matches in the chats kept on this device.
 */
@Composable
internal fun Chats3SearchExtras(gateway: SavedGateway, profile: String?, query: String, gatewayFailed: Boolean, opener: Chats3Opener) {
    val words = searchWords(query)
    if (query.trim().length < 2) return
    val saved = remember { koinOrNull<SavedMessagesStore>() }
    val search = remember { koinOrNull<CachedChatSearch>() }
    val all by (saved?.saved ?: MutableStateFlow(emptyList())).collectAsState()
    LaunchedEffect(saved) { saved?.load() }
    val savedHits = remember(all, query) { searchSavedMessages(all, gateway.gatewayUrl.value, query).take(5) }
    var local by remember(gateway.url, profile) { mutableStateOf<List<CachedChatHit>>(emptyList()) }
    LaunchedEffect(query, gatewayFailed, gateway.url, profile) {
        local = emptyList()
        if (!gatewayFailed || search == null) return@LaunchedEffect
        delay(250)
        local = search.search(gateway.gatewayUrl, profile, query)
    }
    if (savedHits.isEmpty() && local.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Over a list that scrolls by itself it takes part of the height and scrolls too, on that list's margin; in a list
        // it is more of the same page.
        val over = Modifier.heightIn(max = 320.dp).verticalScrollWithBar().padding(horizontal = LunaListSide)
        Column(Modifier.fillMaxWidth().then(if (constraints.hasBoundedHeight) over else Modifier)) {
            if (savedHits.isNotEmpty()) {
                LunaSectionLabel(stringResource(Res.string.chats3_search_saved))
                savedHits.forEach { hit ->
                    HitRow(hit.chatTitle, hit.savedAt / 1000.0, searchSnippet(hit.text, words) ?: hit.preview) {
                        opener.open(hit.profile ?: profile, SessionSummary(hit.sessionId, title = hit.chatTitle))
                    }
                }
            }
            if (local.isNotEmpty()) {
                LunaSectionLabel(stringResource(Res.string.chats3_search_on_device))
                local.forEach { hit ->
                    HitRow(hit.title, hit.at, hit.snippet) { opener.open(profile, SessionSummary(hit.sessionId, title = hit.title)) }
                }
            }
        }
    }
}

/** A place the search's words were found: when, in which chat, and what stands there. */
@Composable
private fun HitRow(title: String?, at: Double?, snippet: String, onOpen: () -> Unit) = LedgerRow(
    time = ledgerTime(at),
    title = title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.chats3_saved_untitled),
    modifier = Modifier.opens(onOpen),
    detail = snippet,
    detailLines = 2,
    gutter = LunaGutter,
)

/**
 * The chips over the chat list that open this port's pages: every profile's chats (where there's more than one
 * profile) and the saved messages (once there are any).
 */
@Composable
internal fun Chats3ListEntries(gateway: SavedGateway, roster: ProfileRoster?, onOpen: (Chats3Page) -> Unit) {
    val saved = remember { koinOrNull<SavedMessagesStore>() }
    LaunchedEffect(saved) { saved?.load() }
    val all by (saved?.saved ?: MutableStateFlow(emptyList())).collectAsState()
    val savedCount = all.count { it.gateway == gateway.gatewayUrl.value }
    val profiles = roster?.profiles?.size ?: 0
    if (profiles < 2 && savedCount == 0) return
    // Chips alone: the chat list puts them in its one row of chips.
    if (profiles >= 2) Chip(text = stringResource(Res.string.chats3_all_profiles), selected = false, onClick = { onOpen(Chats3Page.AllProfiles) })
    if (savedCount > 0) Chip(text = stringResource(Res.string.chats3_saved), count = savedCount, selected = false, onClick = { onOpen(Chats3Page.Saved) })
}
