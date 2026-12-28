package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.ContextBreakdown
import dev.hermeskotlin.core.chat.ContextFile
import dev.hermeskotlin.core.chat.SessionUsage
import dev.hermeskotlin.core.chat.compactCount
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.magpie.ChatsMatch
import dev.hermeskotlin.core.magpie.ChatsReply
import dev.hermeskotlin.core.magpie.MagpieApi
import dev.hermeskotlin.core.magpie.chatsMatch
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.core.sessions.SessionTotals
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.display
import dev.hermeskotlin.designsystem.icons.Gauge
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.ui.magpie.MagpieChatsUsageSection
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToLong

data class UsageSheetState(
    val totals: SessionTotals? = null,
    /** The provider account's limits and credits, as the gateway words them. */
    val limits: List<String> = emptyList(),
    /** What fills the context window, by category; null for a chat whose agent hasn't started. */
    val breakdown: ContextBreakdown? = null,
    val loading: Boolean = false,
    val error: String? = null,
    /**
     * What the chat cost through Magpie, from the Magpie page plugin: read after the rest, so it never holds the
     * sheet up; null without the plugin, or when the plugin doesn't list the chat.
     */
    val magpie: ChatsMatch? = null,
    /** The models that wrote this chat's replies watched on this device, and a fallback serving it now. */
    val answering: UsageAnswering = UsageAnswering(),
)

/**
 * What the open chat has used: the stored session's totals and cost, the account's limits, and with [magpie] (the
 * Magpie page plugin's API) what it cost through Magpie.
 */
class UsageController(private val sessions: SessionsApi, private val scope: CoroutineScope, private val magpie: MagpieApi? = null) {

    private val _state = MutableStateFlow(UsageSheetState())
    val state: StateFlow<UsageSheetState> = _state.asStateFlow()

    private var chat: ChatSession? = null
    private var refresh: Job? = null
    private var throughMagpie: Job? = null

    fun load(gateway: GatewayUrl, sessionId: String?, profile: String?, chat: ChatSession?) {
        this.chat = chat
        refresh?.cancel()
        throughMagpie?.cancel()
        _state.value = UsageSheetState(loading = true, answering = usageAnswering(chat))
        // A new chat has no stored row until its first prompt.
        val stored = sessionId?.let { scope.async { sessions.totals(gateway, it, profile) } }
        refresh = scope.launch {
            val limits = async { chat?.accountLimits().orEmpty() }
            val breakdown = async { chat?.contextBreakdown()?.takeUnless { it.isEmpty } }
            val totals = stored?.await()
            _state.update {
                UsageSheetState(
                    totals = (totals as? ApiResult.Success)?.value,
                    limits = limits.await(),
                    breakdown = breakdown.await(),
                    // Empty when the gateway gave no reason; the sheet then says it in the app's words.
                    error = totals?.takeIf { it !is ApiResult.Success }?.let { it.errorMessage.orEmpty() },
                    magpie = it.magpie,
                    answering = usageAnswering(chat),
                )
            }
        }
        val api = magpie ?: return
        if (sessionId == null || stored == null) return
        throughMagpie = scope.launch {
            // Quietly nothing when the plugin isn't there, can't be read or doesn't list the chat.
            val reply = (api.get(gateway, "chats", mapOf("days" to MAGPIE_DAYS), profile) as? ApiResult.Success)?.value ?: return@launch
            val chats = runCatching { reply.decodeMagpie<ChatsReply>() }.getOrNull() ?: return@launch
            val totals = (stored.await() as? ApiResult.Success)?.value
            val match = chats.chatsMatch(listOf(sessionId) + totals?.earlierIds(sessionId).orEmpty()) ?: return@launch
            _state.update { it.copy(magpie = match) }
        }
    }

    /** Fetches the context split again, as a turn moves on, so an open sheet doesn't show an old one. */
    fun refreshBreakdown() {
        val chat = chat ?: return
        if (_state.value.loading) return
        refresh?.cancel()
        refresh = scope.launch {
            val breakdown = chat.contextBreakdown()?.takeUnless { it.isEmpty } ?: return@launch
            _state.update { if (it.loading) it else it.copy(breakdown = breakdown) }
        }
    }
}

@Composable
fun UsageSheet(
    visible: Boolean,
    controller: UsageController,
    live: SessionUsage?,
    onLoad: () -> Unit,
    onDismiss: () -> Unit,
    /** When the chat's prompt cache goes cold (PromptCachePill), null while unknown. */
    promptCacheWarmUntil: Double? = null,
) {
    LaunchedEffect(visible) { if (visible) onLoad() }
    // The context split is fetched, not streamed; follow the live count so it keeps up with the turn.
    LaunchedEffect(visible, live?.contextUsed) { if (visible) controller.refreshBreakdown() }
    UsageSheetView(visible, controller.state.collectAsStateWithLifecycle().value, live, onDismiss, promptCacheWarmUntil)
}

/**
 * What a chat has used, from the figure one came for down to what is behind it: its cost, its tokens in a sentence, what
 * fills the context window, who answered, and the account it goes to. Apart from its controller, so previews can draw it
 * from sample data.
 */
@Composable
internal fun UsageSheetView(visible: Boolean, state: UsageSheetState, live: SessionUsage?, onDismiss: () -> Unit, promptCacheWarmUntil: Double? = null) {
    LunaChatSheet(visible = visible, onDismiss = onDismiss) {
        TallSheet {
            WhoseUsage(state.totals?.model?.takeIf { it.isNotBlank() })
            // Large text or many files can outgrow the screen; this then scrolls rather than cutting them off.
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScrollWithBar().padding(bottom = 8.dp)) {
                if (state.loading) UsagePending() else Used(state, live, promptCacheWarmUntil)
            }
        }
    }
}

/** The sheet's heading: whose usage this is, and the model it is on where that is known. It's read as "Usage, …". */
@Composable
private fun WhoseUsage(model: String?) {
    val spoken = if (model != null) stringResource(Res.string.chat_usage_heading_model, model) else stringResource(Res.string.chat_usage_heading)
    Column(
        Modifier.fillMaxWidth().clearAndSetSemantics {
            heading()
            contentDescription = spoken
        },
    ) {
        SheetHead(stringResource(Res.string.luna_sheets_usage_title)) {
            Text(stringResource(Res.string.chat_usage_this_chat), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        if (model != null) {
            Text(model, style = Theme[typography][code], color = Theme[colors][textSecondary], modifier = Modifier.padding(horizontal = LunaSheetEdge))
        }
    }
}

/** The cost and the sentence under it, on their way. */
@Composable
private fun UsagePending() {
    val loading = stringResource(Res.string.app_loading)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 18.dp, bottom = 14.dp)
            .semantics(mergeDescendants = true) { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Skeleton(Modifier.padding(bottom = 8.dp).size(width = 150.dp, height = 44.dp), RoundedCornerShape(Theme[radii][radiusSmall]))
        Skeleton(Modifier.fillMaxWidth(0.55f).height(12.dp), CircleShape)
        Skeleton(Modifier.fillMaxWidth(0.9f).height(12.dp), CircleShape)
        Skeleton(Modifier.fillMaxWidth(0.7f).height(12.dp), CircleShape)
    }
}

@Composable
private fun Used(state: UsageSheetState, live: SessionUsage?, promptCacheWarmUntil: Double?) {
    val breakdown = state.breakdown
    state.answering.fallbackNow?.let { FallbackNow(it) }
    state.totals?.let { totals ->
        Cost(totals)
        Tokens(totals)
    }
    state.error?.let {
        LunaSheetEmpty(Glyphs.Gauge, it.ifEmpty { stringResource(Res.string.chat_usage_load_failed) }, error = true)
    }
    if (breakdown != null && breakdown.categories.any { it.tokens > 0 }) ContextSplit(breakdown) else live?.let { LiveContext(it) }
    if (promptCacheWarmUntil != null) {
        Box(Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 16.dp)) { PromptCachePill(promptCacheWarmUntil) }
    }
    if (breakdown != null && breakdown.files.isNotEmpty()) FilesReadIn(breakdown.files)
    UsageAnsweredBy(state.answering.models)
    if (state.limits.isNotEmpty()) {
        LunaSheetLabel(stringResource(Res.string.chat_usage_account), Modifier.padding(top = 10.dp))
        for (limit in state.limits) SheetNote(limit, Modifier.padding(vertical = 3.dp))
    }
    // Last, as it arrives after the rest: what's above doesn't move when it does.
    state.magpie?.let { match ->
        MagpieChatsUsageSection(match, Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 24.dp))
    }
    if (state.totals == null && state.error == null && live == null && breakdown == null && state.limits.isEmpty() && state.magpie == null) {
        LunaSheetEmpty(Glyphs.Gauge, stringResource(Res.string.chat_usage_nothing))
    }
}

/** What the chat has cost, as the one large figure of the sheet, and under it where that figure is from. */
@Composable
private fun Cost(totals: SessionTotals) {
    // Null where the gateway has no price for what the chat used.
    val cost = totals.costUsd?.takeIf { totals.costStatus != "unknown" }
    val included = totals.costStatus == "included"
    val quiet = Theme[colors][textTertiary]
    val amount = when {
        included -> AnnotatedString(stringResource(Res.string.chat_usage_included))
        cost == null -> AnnotatedString(stringResource(Res.string.chat_usage_not_priced))
        else -> remember(cost, quiet) { costFigure(cost, SpanStyle(color = quiet, fontSize = 0.52.em)) }
    }
    val spoken = stringResource(Res.string.chat_usage_cost, amount.text)
    // Words in place of an amount are smaller, so that they don't read as a figure.
    val largest = when {
        included || cost == null -> 28.sp
        LocalDesktopLayout.current -> 46.sp
        else -> 58.sp
    }
    // One line, however large the text: it shrinks to fit rather than breaking inside the number.
    BasicText(
        amount,
        modifier = Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 14.dp).semantics { contentDescription = spoken },
        style = Theme[typography][display].copy(
            fontSize = largest,
            lineHeight = 1.05.em,
            color = Theme[colors][if (cost == null && !included) textSecondary else textColor],
            fontFeatureSettings = "lnum",
        ),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = largest),
    )
    SheetNote(
        stringResource(
            when {
                included -> Res.string.chat_usage_cost_included
                cost == null -> Res.string.chat_usage_cost_unpriced
                totals.costIsEstimate -> Res.string.chat_usage_cost_estimated
                else -> Res.string.chat_usage_cost_billed
            },
        ),
        Modifier.padding(top = 4.dp),
        quiet,
    )
}

/** The chat's tokens in a sentence, and in how many calls to the model it used them. */
@Composable
private fun Tokens(totals: SessionTotals) {
    val facts = tokenFacts(totals).map { (words, tokens) -> stringResource(words, compactCount(tokens)) }
    val calls = totals.apiCalls?.takeIf { it > 0 }?.let {
        pluralStringResource(Res.plurals.moon_sheets_usage_calls, it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), compactCount(it))
    }
    Text(
        (facts + listOfNotNull(calls)).joinToString(", "),
        style = Theme[typography][body],
        color = Theme[colors][textSecondary],
        modifier = Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 14.dp),
    )
}

/** Where a chat's tokens went, in the order they are said: in and out always, the rest only where the model used any. */
internal fun tokenFacts(totals: SessionTotals): List<Pair<StringResource, Long>> = buildList {
    add(Res.string.moon_sheets_usage_in to (totals.inputTokens ?: 0L))
    add(Res.string.moon_sheets_usage_out to (totals.outputTokens ?: 0L))
    totals.reasoningTokens?.takeIf { it > 0 }?.let { add(Res.string.moon_sheets_usage_reasoning to it) }
    totals.cacheReadTokens?.takeIf { it > 0 }?.let { add(Res.string.moon_sheets_usage_from_cache to it) }
    totals.cacheWriteTokens?.takeIf { it > 0 }?.let { add(Res.string.moon_sheets_usage_to_cache to it) }
}

/** How full the model's context window is, while what fills it isn't known; compression frees it up. */
@Composable
private fun LiveContext(live: SessionUsage) {
    val used = live.contextUsed ?: return
    val max = live.contextMax ?: return
    val full = (used.toFloat() / max).coerceIn(0f, 1f)
    ContextWindow(used, max, full, percent = live.contextPercent ?: (full * 100).toInt(), estimated = false)
    live.cacheHitPercent?.let { SheetNote(stringResource(Res.string.chat_usage_cache_hit, it), Modifier.padding(top = 10.dp), Theme[colors][textTertiary]) }
}

/**
 * The context window by what fills it, in the order `/context` shows it: each part with its tokens and a thin line for its
 * share of all of them. The parts are estimates where the total may be measured, so they are held against each other.
 */
@Composable
private fun ContextSplit(breakdown: ContextBreakdown) {
    val max = breakdown.max.takeIf { it > 0 } ?: breakdown.used.coerceAtLeast(1)
    val full = (breakdown.used.toFloat() / max).coerceIn(0f, 1f)
    ContextWindow(breakdown.used, max, full, percent = (full * 100).toInt(), estimated = breakdown.estimated)
    val parts = breakdown.categories.filter { it.tokens > 0 }
    val all = parts.sumOf { it.tokens }
    for (part in parts) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 12.dp)
                .semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(part.label, style = lunaRowWords, color = Theme[colors][textColor], modifier = Modifier.weight(1f).alignByBaseline())
                Text(
                    compactCount(part.tokens),
                    style = Theme[typography][bodySmall].tabular(),
                    color = Theme[colors][textTertiary],
                    modifier = Modifier.alignByBaseline(),
                )
            }
            ShareLine(part.tokens.toFloat() / all)
        }
    }
}

/** How much of the context window is taken, in words and as a line that turns when little is left. */
@Composable
private fun ContextWindow(used: Long, max: Long, full: Float, percent: Int, estimated: Boolean) {
    LunaSheetLabel(stringResource(Res.string.chat_usage_context_window), Modifier.padding(top = 10.dp))
    SheetNote(
        stringResource(
            if (estimated) Res.string.chat_usage_context_spoken_about else Res.string.chat_usage_context_spoken,
            compactCount(used),
            compactCount(max),
            percent,
        ),
    )
    ShareLine(
        full,
        Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 10.dp, bottom = 4.dp),
        Theme[colors][if (full >= CONTEXT_WARNING) warning else accent],
    )
}

/**
 * The files the agent read in, each with its tokens, or that it was skipped. A line opens to where the file is and how it
 * was read. That came with the split of the context window; the file itself is never asked for.
 */
@Composable
private fun FilesReadIn(files: List<ContextFile>) {
    LunaSheetLabel(stringResource(Res.string.chat_usage_files_read_in), Modifier.padding(top = 10.dp))
    for (file in files) {
        var open by remember(file.path) { mutableStateOf(false) }
        val opened = stringResource(if (open) Res.string.app_expanded else Res.string.app_collapsed)
        Row(
            Modifier.sheetLine { open = !open }.semantics { stateDescription = opened },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                file.label,
                style = Theme[typography][code],
                color = Theme[colors][textColor],
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (file.loaded) compactCount(file.tokens) else stringResource(Res.string.chat_usage_skipped),
                style = Theme[typography][bodySmall].tabular(),
                color = Theme[colors][textTertiary],
            )
        }
        if (open) {
            Column(Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(file.path, style = Theme[typography][code], color = Theme[colors][textSecondary])
                val facts = listOfNotNull(file.status, file.chars?.let { stringResource(Res.string.mem85_chars, it.toString()) })
                if (facts.isNotEmpty()) Text(facts.joinToString(", "), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
        }
    }
}

/** "$0.42", "$12.30", "<$0.01". */
internal fun usd(amount: Double): String {
    if (amount > 0 && amount < 0.01) return "<$0.01"
    val cents = (amount * 100).roundToLong()
    return "$${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
}

/** An [amount] of dollars with its cents set as [cents] behind the whole ones. Under a dollar the cents are what it comes to, and stay as they are. */
internal fun costFigure(amount: Double, cents: SpanStyle): AnnotatedString = buildAnnotatedString {
    val words = usd(amount)
    append(words)
    if (amount >= 1) addStyle(cents, words.indexOf('.'), words.length)
}

private const val CONTEXT_WARNING = 0.8f

/** The longest period the Magpie plugin's chats route covers, so an older chat is still found. */
private const val MAGPIE_DAYS = "30"
