package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.magpie.LiveReply
import dev.hermeskotlin.core.magpie.OverviewReply
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Puzzle
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.ui.PageFoot
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.admin.AdminStatement
import dev.hermeskotlin.ui.admin.AdminStatementLoading
import dev.hermeskotlin.ui.arrowFocus
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.gateways.savedLabel
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import dev.hermeskotlin.ui.settings.LunaLinkRow
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * The Magpie page: the router between the apps and the models, read from the magpie-stats plugin on the gateway, so the
 * phone needs no Magpie key and works wherever it reaches Hermes.
 */
@Composable
internal fun MagpiePage(
    gateway: SavedGateway,
    profile: String?,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
    viewModel: MagpieViewModel = koinViewModel(),
) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    // A tab asks for its replies the moment it shows, and only a view model bound to this gateway reads them.
    var bound by remember(gateway.gatewayUrl, profile) { mutableStateOf(false) }
    LaunchedEffect(gateway, profile) {
        viewModel.bind(gateway, profile)
        bound = true
    }
    // Consume before the callback: the view model outlives the screen, so a stale flag must not bounce the next
    // mount after signing in again.
    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) {
            viewModel.consumeSessionExpired()
            onSessionExpired()
        }
    }
    CompositionLocalProvider(LocalMagpie provides viewModel) {
        MagpieView(
            state,
            onBack = onBack,
            onSelect = viewModel::select,
            onRefresh = viewModel::refreshAll,
            place = gateway.savedLabel(),
            now = { if (bound) magpieNow() else MagpieNow() },
            content = { if (bound) MagpieTabContent(it) },
        )
    }
}

/**
 * The page's layout apart from its view model. A phone starts on the list of every tab, under what the router does at this
 * moment ([now]), and opens each as a page of its own; [startsOpen] starts it on the open tab instead. A wide window has
 * the list at its side and the open tab beside it. [place] is the gateway's name.
 */
@Composable
internal fun MagpieView(
    state: MagpieUiState,
    onBack: () -> Unit,
    onSelect: (MagpieTab) -> Unit,
    onRefresh: () -> Unit,
    place: String? = null,
    startsOpen: Boolean = false,
    now: @Composable () -> MagpieNow = { magpieNow() },
    content: @Composable (MagpieTab) -> Unit = { MagpieTabContent(it) },
) {
    val name = stringResource(Res.string.app_page_magpie)
    val refresh: @Composable RowScope.() -> Unit = {
        IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.magpie_refresh), onClick = onRefresh)
    }
    if (state.installed == false) {
        Column(Modifier.fillMaxSize()) {
            LunaPageHead(name, onBack, subtitle = place, actions = refresh)
            EmptyState(Glyphs.Puzzle, stringResource(Res.string.magpie_not_installed), stringResource(Res.string.magpie_not_installed_detail)) {
                Button(stringResource(Res.string.magpie_retry), onClick = onRefresh, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
            }
        }
        return
    }
    var trail by rememberSaveable(stateSaver = TrailSaver) { mutableStateOf(if (startsOpen) listOf(state.tab) else emptyList()) }
    var seen by rememberSaveable { mutableStateOf(state.tab) }
    // A tab can be picked by a link in another one: it opens as well, and Back returns to where the link was.
    LaunchedEffect(state.tab) {
        if (state.tab != seen) {
            seen = state.tab
            trail = magpieTrail(trail, state.tab)
        }
    }
    val open = { tab: MagpieTab ->
        trail = listOf(tab)
        onSelect(tab)
    }
    // Each tab, and the list of them, comes back as it was left: how far it was scrolled, what was picked in it.
    val places = rememberSaveableStateHolder()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= SIDE_FROM
        val shown = if (wide) state.tab else trail.lastOrNull()
        val back = {
            trail = trail.dropLast(1)
            trail.lastOrNull()?.let(onSelect)
            Unit
        }
        PlatformBackHandler(enabled = !wide && shown != null, onBack = back)
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(SIDE_WIDTH).fillMaxHeight()) {
                    LunaPageHead(name, onBack, subtitle = now().words, over = place, large = false)
                    MagpieSideList(state.tab, open, Modifier.weight(1f))
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    MagpieTabHead(state.tab, onBack = null, over = stringResource(MagpiePart.of(state.tab).label), actions = refresh)
                    Box(Modifier.weight(1f).fillMaxWidth()) { places.SaveableStateProvider(state.tab.name) { content(state.tab) } }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                if (shown == null) LunaPageHead(name, onBack, subtitle = place, actions = refresh)
                else MagpieTabHead(shown, onBack = back, over = name, actions = refresh)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    places.SaveableStateProvider(shown?.name ?: LIST) {
                        if (shown == null) MagpieIndex(now(), open) else content(shown)
                    }
                }
            }
        }
    }
}

/** The pages one came through to the open one, which is the last, with [tab] opened from there. None is in it twice. */
internal fun magpieTrail(trail: List<MagpieTab>, tab: MagpieTab): List<MagpieTab> = if (trail.lastOrNull() == tab) trail else trail - tab + tab

private val TrailSaver = listSaver<List<MagpieTab>, String>(save = { trail -> trail.map { it.name } }, restore = { names -> names.map { MagpieTab.valueOf(it) } })

/** What the list of tabs is kept under among the tabs' own names. */
private const val LIST = "list"

/** From this width the list stands beside the open tab, which still has a phone's width and more for itself. */
private val SIDE_FROM = 820.dp
private val SIDE_WIDTH = 248.dp

/** The head of an open tab: its name under what it belongs to ([over]), and what it holds in a line. */
@Composable
private fun MagpieTabHead(tab: MagpieTab, onBack: (() -> Unit)?, over: String, actions: @Composable RowScope.() -> Unit) =
    LunaPageHead(stringResource(tab.label), onBack, subtitle = stringResource(tab.hint), over = over, large = false, actions = actions)

/** Every tab as a row that says what it holds, by what one comes for, under how the router stands. */
@Composable
private fun MagpieIndex(now: MagpieNow, onOpen: (MagpieTab) -> Unit) {
    val scroll = rememberScrollState()
    ScrollbarBox(scroll, Modifier.fillMaxSize(), bottomInset = PageFoot) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(start = PageCardSide, end = PageCardSide, top = 6.dp, bottom = PageFoot)
                .wrapContentWidth(Alignment.Start)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .arrowFocus(),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            if (now.words == null) {
                AdminStatementLoading()
            } else {
                AdminStatement(now.words, now.line) {
                    if (now.busy) PhaseMark(0.5f, size = STANDING_MOON, tone = PhaseTone.Working) else MagpieDot(now.tone, size = STANDING_MOON)
                }
            }
            for (part in MagpiePart.entries) {
                LunaGroup(stringResource(part.label), flat = true) {
                    for (tab in part.tabs) {
                        LunaLinkRow(stringResource(tab.label), stringResource(tab.hint), tab.icon, onClick = { onOpen(tab) }, lead = tab == MagpieTab.Overview)
                    }
                }
            }
        }
    }
}

/** The moon at the end of the page's first sentence, as tall as a line of it. */
private val STANDING_MOON = 22.dp

/** The same list at the side of a wide window: names alone, as what a tab holds stands over it once it is open. */
@Composable
private fun MagpieSideList(open: MagpieTab, onOpen: (MagpieTab) -> Unit, modifier: Modifier = Modifier) {
    val all = stringResource(Res.string.obsidian_insights_all_tabs)
    val scroll = rememberScrollState()
    ScrollbarBox(scroll, modifier.fillMaxWidth().semantics { contentDescription = all }, bottomInset = PageFoot) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(start = PageCardSide, end = PageCardSide, bottom = PageFoot)
                .selectableGroup()
                .arrowFocus(),
        ) {
            for (part in MagpiePart.entries) {
                Spacer(Modifier.height(if (part.ordinal == 0) 6.dp else 20.dp))
                LunaGroupLabel(stringResource(part.label))
                Spacer(Modifier.height(4.dp))
                for (tab in part.tabs) MagpieSideRow(tab, tab == open) { onOpen(tab) }
            }
        }
    }
}

@Composable
private fun MagpieSideRow(tab: MagpieTab, open: Boolean, onClick: () -> Unit) {
    val ink = Theme[colors][text]
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val press = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .clip(shape)
            .background(pressFill(press, if (open) Theme[colors][surface2] else Color.Transparent))
            .handCursor()
            .clickable(press, rememberHoverIndication(ink, shape), role = Role.Tab, onClick = onClick)
            .semantics { selected = open }
            .padding(horizontal = LunaRowInset, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnstyledIcon(tab.icon.duotone(), contentDescription = null, tint = Theme[colors][if (open) accentText else textSecondary], modifier = Modifier.size(20.dp))
        Text(
            stringResource(tab.label),
            style = lunaRowWords.copy(fontSize = 14.5.sp, lineHeight = 20.sp),
            color = if (open) ink else Theme[colors][textSecondary],
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * What the router does at this moment, as the page says it first: a sentence ([words]), what it means for the reader
 * ([line]) and how it stands ([tone], or [busy] with requests under way). Without words it is still being read.
 */
internal class MagpieNow(val words: String? = null, val line: String? = null, val tone: MagpieTone = MagpieTone.Good, val busy: Boolean = false)

/** [MagpieNow] from the two replies the Overview reads as well: once as the page opens and on a refresh, as a list doesn't poll. */
@Composable
internal fun magpieNow(): MagpieNow {
    val summary = rememberMagpie("summary") { it.decodeMagpie<OverviewReply>() }
    val live = rememberMagpie("live") { it.decodeMagpie<LiveReply>() }
    val reply = summary.value
    return when {
        reply == null && summary.error != null -> MagpieNow(stringResource(Res.string.magpie_load_failed), summary.error, MagpieTone.Bad)
        reply == null || (live.value == null && live.error == null) -> MagpieNow()
        else -> magpieNow(reply, live.value)
    }
}

/** How the router stands, the worst it can say first. */
internal enum class MagpieStanding { Offline, Looping, Limited, Errors, Busy, Quiet }

/** How the router stands by its [summary] and what is under way ([live], null when that couldn't be read). */
internal fun magpieStanding(summary: OverviewReply, live: LiveReply?): MagpieStanding = when {
    !summary.magpie.answering -> MagpieStanding.Offline
    live != null && live.loops.now -> MagpieStanding.Looping
    live != null && live.limit.limited -> MagpieStanding.Limited
    summary.accounts.any { it.error.isNotBlank() } -> MagpieStanding.Errors
    live != null && magpieUnderWay(live) > 0 -> MagpieStanding.Busy
    else -> MagpieStanding.Quiet
}

/** The requests under way: every app's where the gateway counts them, and never fewer than Hermes's own. */
internal fun magpieUnderWay(live: LiveReply): Int = maxOf(live.gateway.inflight ?: 0, live.hermes.count)

/** The sentence for [magpieStanding]. It only speaks of the accounts when there are some, and of what is under way when that is known. */
@Composable
internal fun magpieNow(summary: OverviewReply, live: LiveReply?): MagpieNow {
    val accounts = summary.accounts.isNotEmpty()
    return when (magpieStanding(summary, live)) {
        MagpieStanding.Offline -> MagpieNow(stringResource(Res.string.moon_magpiea_state_offline), tone = MagpieTone.Bad)
        MagpieStanding.Looping -> {
            val chats = live?.loops?.chats?.size ?: 0
            MagpieNow(
                stringResource(Res.string.magpie_live_looping),
                if (chats > 0) pluralStringResource(Res.plurals.magpie_live_looping_detail, chats, chats) else null,
                MagpieTone.Warn,
            )
        }
        MagpieStanding.Limited -> MagpieNow(
            stringResource(Res.string.magpie_overview_alert_limited),
            stringResource(Res.string.magpie_overview_alert_limited_detail),
            MagpieTone.Warn,
        )
        MagpieStanding.Errors -> {
            val broken = summary.accounts.count { it.error.isNotBlank() }
            MagpieNow(pluralStringResource(Res.plurals.moon_magpiea_state_errors, broken, broken), tone = MagpieTone.Warn)
        }
        MagpieStanding.Busy -> {
            val count = live?.let(::magpieUnderWay) ?: 0
            val words = if (accounts) Res.plurals.moon_magpiea_state_busy else Res.plurals.magpie_live_requests_in_flight
            MagpieNow(pluralStringResource(words, count, count), busy = true)
        }
        MagpieStanding.Quiet -> MagpieNow(
            stringResource(
                when {
                    live == null -> if (accounts) Res.string.moon_magpiea_state_accounts else Res.string.moon_magpiea_state_up
                    accounts -> Res.string.moon_magpiea_state_quiet
                    else -> Res.string.magpie_overview_nothing_in_flight
                },
            ),
        )
    }
}

/** The open tab. Each lives in its own file, `Magpie<Tab>Tab.kt`. */
@Composable
internal fun MagpieTabContent(tab: MagpieTab) {
    when (tab) {
        MagpieTab.Overview -> MagpieOverviewTab()
        MagpieTab.Live -> MagpieLiveTab()
        MagpieTab.Traffic -> MagpieTrafficTab()
        MagpieTab.Models -> MagpieModelsTab()
        MagpieTab.Chats -> MagpieChatsTab()
        MagpieTab.Context -> MagpieContextTab()
        MagpieTab.Requests -> MagpieRequestsTab()
        MagpieTab.Quotas -> MagpieQuotasTab()
        MagpieTab.Providers -> MagpieProvidersTab()
        MagpieTab.Routing -> MagpieRoutingTab()
        MagpieTab.Gateway -> MagpieGatewayTab()
        MagpieTab.Agents -> MagpieAgentsTab()
        MagpieTab.Tools -> MagpieToolsTab()
        MagpieTab.Library -> MagpieLibraryTab()
        MagpieTab.Privacy -> MagpiePrivacyTab()
        MagpieTab.Voice -> MagpieVoiceTab()
        MagpieTab.Playground -> MagpiePlaygroundTab()
        MagpieTab.Catalogue -> MagpieCatalogueTab()
    }
}

