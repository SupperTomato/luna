package dev.hermeskotlin.ui.proactive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ComposeDraft
import dev.hermeskotlin.core.chat.DraftStart
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.proactive.ProactiveIdea
import dev.hermeskotlin.core.proactive.ProactiveIdeas
import dev.hermeskotlin.core.proactive.ProactiveIdeasState
import dev.hermeskotlin.core.proactive.ProactiveSettings
import dev.hermeskotlin.core.proactive.SessionsProactiveSource
import dev.hermeskotlin.core.proactive.proactiveChatOf
import dev.hermeskotlin.core.proactive.proactiveChatRef
import dev.hermeskotlin.core.proactive.proactiveSummaryModel
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ThumbsDown
import dev.hermeskotlin.designsystem.icons.ThumbsUp
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.inbox.LunaFeedInset
import dev.hermeskotlin.ui.inbox.LunaFeedSkeleton
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.Field
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaValueRow
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The ideas (off by default), each a sentence one can say yes to: written from only the chats the user allows, at most once
 * in the chosen hours, each run a paid model turn. A yes asks a bot to act on one; Open chat goes to the chat it came
 * from; Dismiss keeps it away for 90 days; thumbs up and down steer the next run. How they are written is set below them.
 */
@Composable
internal fun IdeasView(gateway: GatewayUrl, profile: String?, opener: ProactiveOpener, onBack: () -> Unit) {
    val ideas = remember { proactiveKoin<ProactiveIdeas>() } ?: return TodayUnavailable(TodayTab.Ideas, onBack)
    val source = remember { proactiveKoin<SessionsProactiveSource>() }
    val settingsStore = rememberProactiveSettingsStore() ?: return TodayUnavailable(TodayTab.Ideas, onBack)
    val app = settingsStore.settings.collectAsState().value ?: return TodaySubpage(TodayTab.Ideas, onBack) {}
    val settings = app.proactive
    val scope = rememberCoroutineScope()
    var state by remember(gateway) { mutableStateOf<ProactiveIdeasState?>(null) }
    var writing by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var chats by remember(gateway, profile) { mutableStateOf<List<SessionSummary>>(emptyList()) }

    suspend fun refresh(force: Boolean) {
        val allowed = settings.ideasChats.mapNotNull { ref ->
            val (p, id) = proactiveChatOf(ref) ?: return@mapNotNull null
            ref to (chats.firstOrNull { it.id == id && p == profile }?.displayTitle ?: id)
        }
        if (allowed.isEmpty()) return
        writing = true
        state = runCatching {
            ideas.refresh(gateway, allowed, emptyList(), settings.ideasEveryHours, proactiveToday(), app.proactiveSummaryModel(), profile, ::proactiveStamp, force)
        }.getOrNull() ?: state
        writing = false
    }
    fun change(to: (ProactiveSettings) -> ProactiveSettings) = settingsStore.update { it.copy(proactive = to(it.proactive)) }
    LaunchedEffect(gateway, profile) {
        chats = source?.newest(gateway, profile, 30).orEmpty().filter { it.source != "cron" }
    }
    LaunchedEffect(gateway, settings.ideas, settings.ideasChats) {
        state = ideas.state(gateway)
        if (settings.ideas) refresh(force = false)
    }
    val s = state
    val written = s?.at?.takeIf { it > 0 }
    TodaySubpage(
        TodayTab.Ideas,
        onBack,
        subtitle = if (written == null) stringResource(Res.string.luna_today_ideas_detail) else stringResource(Res.string.proactive_brief_written, messageTime(written / 1000.0, uses24HourClock())),
    ) {
        when {
            writing && s?.shown.isNullOrEmpty() -> LunaFeedSkeleton(cards = 1, rows = 3, inset = false)
            s == null -> Unit
            s.shown.isEmpty() -> if (settings.ideas || s.problem) TodayNote(stringResource(if (s.problem) Res.string.proactive_ideas_failed else Res.string.proactive_ideas_none))
            else -> s.shown.forEachIndexed { i, card ->
                key(card.id) {
                    val chat = card.chat?.let(::proactiveChatOf)
                    IdeaPart(
                        card,
                        rating = s.ratingOf(card),
                        lead = i == 0,
                        onYes = { opener.open(chat?.first ?: profile, null, card.title, ComposeDraft(ideaTry(card), start = DraftStart.Send)) },
                        onOpen = if (chat != null) ({ opener.open(chat.first, chat.second, card.title) }) else null,
                        onDismiss = { scope.launch { state = ideas.change(gateway) { st, at -> st.dismiss(card, at) } } },
                        onRate = { score -> scope.launch { state = ideas.change(gateway) { st, at -> st.rate(card, score, at) } } },
                    )
                }
            }
        }
        IdeasSettings(settings, onChange = { change(it) }, onPick = { picking = true })
        if (settings.ideas && settings.ideasChats.isNotEmpty()) {
            Button(
                stringResource(Res.string.proactive_ideas_now), onClick = { scope.launch { refresh(force = true) } }, variant = ButtonVariant.Secondary, size = ButtonSize.Small,
                loading = writing, enabled = !writing, modifier = Modifier.padding(start = LunaFeedInset, top = 14.dp).heightIn(min = MinTouchTarget),
            )
        }
    }
    BottomSheet(visible = picking, onDismiss = { picking = false }) {
        SheetHeader(stringResource(Res.string.proactive_ideas_pick), stringResource(Res.string.proactive_ideas_pick_detail))
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar().padding(bottom = 12.dp)) {
            if (chats.isEmpty()) TodayNote(stringResource(Res.string.fleet_empty), Modifier.padding(horizontal = SheetGutter - LunaFeedInset))
            for (chat in chats) key(chat.id) {
                val ref = proactiveChatRef(profile, chat.id)
                AllowedChat(chat, ref in settings.ideasChats) { on -> change { it.copy(ideasChats = if (on) it.ideasChats + ref else it.ideasChats - ref) } }
            }
        }
    }
}

/**
 * One idea: what kind it is, the thing itself as a sentence, why, and the words of the user's it goes back to; then the yes,
 * which is lit on the one that [lead]s, and the ways round it.
 */
@Composable
internal fun IdeaPart(card: ProactiveIdea, rating: Int, lead: Boolean, onYes: () -> Unit, onOpen: (() -> Unit)?, onDismiss: () -> Unit, onRate: (Int) -> Unit) {
    Column(Modifier.widthIn(max = TodayWordsMost).fillMaxWidth().padding(bottom = 18.dp)) {
        // The key's glyph stands on the margin, its target reaches past it.
        Row(Modifier.fillMaxWidth().padding(start = LunaFeedInset), verticalAlignment = Alignment.CenterVertically) {
            Text(ideaKind(card.kind), style = Theme[typography][eyebrow], color = Theme[colors][textTertiary], modifier = Modifier.weight(1f))
            IconButton(Glyphs.X, contentDescription = stringResource(Res.string.proactive_dismiss), onClick = onDismiss, tint = Theme[colors][textTertiary], iconSize = 18.dp)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = LunaFeedInset), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(card.title, style = Theme[typography][section], color = Theme[colors][text], modifier = Modifier.semantics { heading() })
            card.detail?.let { Text(it, style = Theme[typography][body], color = Theme[colors][textSecondary]) }
            card.quote?.let { Text("“$it”", style = Theme[typography][bodySmall], color = Theme[colors][textTertiary]) }
        }
        Beside(
            start = {
                Row(Modifier.padding(start = LunaFeedInset), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val tall = Modifier.heightIn(min = MinTouchTarget)
                    Button(stringResource(Res.string.moon_feed_yes), onClick = onYes, modifier = tall, variant = if (lead) ButtonVariant.Primary else ButtonVariant.Secondary, size = ButtonSize.Small)
                    if (onOpen != null) Button(stringResource(Res.string.proactive_ideas_open), onClick = onOpen, modifier = tall, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                }
            },
            end = {
                Row {
                    RateKey(up = true, given = rating > 0) { onRate(if (rating > 0) 0 else 1) }
                    RateKey(up = false, given = rating < 0) { onRate(if (rating < 0) 0 else -1) }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            gap = 0.dp,
            onBaseline = false,
        )
    }
}

/** More or less like this one, in the page's light once it is [given]; a second tap takes it back. */
@Composable
private fun RateKey(up: Boolean, given: Boolean, onClick: () -> Unit) = IconButton(
    if (up) Glyphs.ThumbsUp else Glyphs.ThumbsDown,
    contentDescription = stringResource(if (up) Res.string.proactive_ideas_up else Res.string.proactive_ideas_down),
    onClick = onClick,
    modifier = Modifier.semantics { selected = given },
    tint = Theme[colors][if (given) accentText else textTertiary],
    iconSize = 19.dp,
)

/** Whether ideas are written, how often at most, and from which chats. */
@Composable
private fun IdeasSettings(settings: ProactiveSettings, onChange: ((ProactiveSettings) -> ProactiveSettings) -> Unit, onPick: () -> Unit) {
    val hours = IDEA_HOURS.associateWith { stringResource(Res.string.proactive_hours, it) }
    LunaGroup(stringResource(Res.string.proactive_ideas_title), Modifier.padding(top = 14.dp)) {
        SwitchRow(
            stringResource(Res.string.proactive_ideas_switch), stringResource(Res.string.proactive_ideas_cost, settings.ideasEveryHours),
            checked = settings.ideas, onCheckedChange = { on -> onChange { it.copy(ideas = on) } },
        )
        Divider()
        Field(stringResource(Res.string.proactive_settings_overview_gap)) {
            SegmentedControl(IDEA_HOURS, settings.ideasEveryHours, { picked -> onChange { it.copy(ideasEveryHours = picked) } }, optionLabel = { hours.getValue(it) })
        }
        Divider()
        LunaValueRow(stringResource(Res.string.proactive_ideas_pick), stringResource(Res.string.proactive_ideas_pick_detail), settings.ideasChats.size.toString(), onClick = onPick)
    }
}

private val IDEA_HOURS = listOf(4, 8, 12, 24)

/** A chat ideas may be written from, or not. */
@Composable
private fun AllowedChat(chat: SessionSummary, allowed: Boolean, onChange: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val said = stringResource(if (allowed) Res.string.proactive_allowed else Res.string.proactive_not_allowed)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = SheetGutter - LunaFeedInset)
            .clip(shape)
            .handCursor()
            .toggleable(allowed, interactionSource = null, indication = rememberHoverIndication(Theme[colors][text], shape), role = Role.Switch, onValueChange = onChange)
            .semantics { stateDescription = said }
            .heightIn(min = 56.dp)
            .padding(horizontal = LunaFeedInset, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(chat.id, size = 32.dp)
        Text(chat.displayTitle, style = lunaRowWords, color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Switch(allowed)
    }
}

@Composable
private fun ideaKind(kind: String): String = stringResource(
    when (kind) {
        "clash" -> Res.string.proactive_idea_clash
        "follow_up" -> Res.string.proactive_idea_follow_up
        "read" -> Res.string.proactive_idea_read
        "offer" -> Res.string.proactive_idea_offer
        else -> Res.string.proactive_idea_step
    },
)

/** What a yes sends: the card's action, or the card itself, for a bot to act on. */
internal fun ideaTry(card: ProactiveIdea): String = buildString {
    append("Please go ahead with this suggestion: ").append(card.action ?: card.title)
    card.detail?.let { append("\n\n(Why: ").append(it).append(')') }
}
