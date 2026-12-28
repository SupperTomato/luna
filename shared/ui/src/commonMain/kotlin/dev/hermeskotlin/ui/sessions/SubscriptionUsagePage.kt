package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.models.ModelsApi
import dev.hermeskotlin.core.models.SubscriptionAccount
import dev.hermeskotlin.core.models.SubscriptionUsage
import dev.hermeskotlin.core.models.SubscriptionWindow
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.color
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.ChartPie
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PageFoot
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.resetTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.gateways.savedPlace
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaStack
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Profile subscription allowances, independent of any chat. The stock endpoint supplies cached windows. */
@Composable
internal fun SubscriptionUsagePage(
    gateway: SavedGateway, profile: String?, visible: Boolean, onBack: () -> Unit,
    models: ModelsApi = koinInject(), connection: GatewayConnection = koinInject(),
    clock: Clock = Clock.System,
) {
    var revision by remember { mutableIntStateOf(0) }
    var subscriptions by remember(gateway, profile, models) { mutableStateOf(Loadable<SubscriptionUsage>()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by connection.state.collectAsStateWithLifecycle()
    val connected = (state as? ConnectionState.Connected)?.takeIf { it.gateway == gateway.gatewayUrl }
    LaunchedEffect(gateway, profile, models, lifecycle, connected, revision, visible) {
        if (!visible) return@LaunchedEffect
        if (subscriptions.items == null) subscriptions = subscriptions.copy(error = null)
        pollSubscriptionUsage(lifecycle, subscriptions.items, { models.subscriptions(connected, profile) },
            onError = { subscriptions = subscriptions.copy(error = it) },
            onRefreshError = { subscriptions = subscriptions.copy(error = it) }) { subscriptions = Loadable(items = it) }
    }
    SubscriptionUsageView(subscriptions.items, gateway.savedPlace(), onBack, onRetry = {
        if (subscriptions.error != null) {
            subscriptions = subscriptions.copy(error = null)
            revision++
        }
    }, error = subscriptions.error, clock = clock, visible = visible)
}

/** Cached reads only, serialized while visible; a failed refresh keeps the last answer. */
internal suspend fun pollSubscriptionUsage(
    lifecycle: Lifecycle,
    previous: List<SubscriptionUsage>?,
    load: suspend () -> List<SubscriptionUsage>,
    onError: (String) -> Unit = {},
    onRefreshError: (String) -> Unit = {},
    onLoaded: (List<SubscriptionUsage>) -> Unit,
) {
    var latest = previous
    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        while (currentCoroutineContext().isActive) {
            val loaded = try {
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                if (latest == null) onError(e.message.orEmpty()) else onRefreshError(e.message.orEmpty())
                null
            }
            currentCoroutineContext().ensureActive()
            if (loaded != null) {
                latest = loaded
                onLoaded(loaded)
            }
            delay(120_000)
        }
    }
}

/**
 * What is left of each provider's allowance: its windows one under another, each with the part that is left as a thin line
 * and when it starts anew. The window with the least left is the page's one large figure, with the Moon waning beside it.
 */
@Composable
internal fun SubscriptionUsageView(
    subscriptions: List<SubscriptionUsage>?, place: String?, onBack: () -> Unit, onRetry: () -> Unit,
    error: String? = null, clock: Clock = Clock.System, visible: Boolean = true,
) {
    Column(Modifier.fillMaxSize()) {
        LunaPageHead(stringResource(Res.string.chat_usage_subscription_cached), onBack, subtitle = place)
        if (subscriptions != null && error != null) {
            Text(
                stringResource(Res.string.model85_stale),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                modifier = Modifier.padding(start = PageGutter, end = PageGutter, bottom = 10.dp),
            )
        }
        when {
            subscriptions == null && error != null -> EmptyState(Glyphs.CloudOff, stringResource(Res.string.sessions_couldnt_load), error, error = true) {
                Button(stringResource(Res.string.sessions_try_again), onClick = onRetry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
            }
            subscriptions == null -> ListSkeleton()
            subscriptions.isEmpty() -> EmptyState(Glyphs.ChartPie, stringResource(Res.string.sessions_subscription_empty), stringResource(Res.string.sessions_subscription_empty_detail))
            else -> {
                val now = subscriptionNow(subscriptions, clock, visible)
                val tightest = remember(subscriptions, now) { tightestWindow(subscriptions, now) }
                val scroll = rememberScrollState()
                ScrollbarBox(scroll, Modifier.fillMaxSize(), bottomInset = PageFoot) {
                    LunaStack(
                        // wrapContentWidth frees the width fillMaxSize fixed, so the cap holds.
                        Modifier.fillMaxSize().verticalScroll(scroll).wrapContentWidth(Alignment.Start).widthIn(max = 640.dp).fillMaxWidth()
                            .padding(start = PageGutter, end = PageGutter, top = 10.dp, bottom = PageFoot),
                        spacing = 38.dp,
                    ) {
                        for (usage in subscriptions) ProviderLeft(usage, now, tightest)
                    }
                }
            }
        }
    }
}

/** Whether a window still counts at [now]; past its reset, nobody has said yet what the next one holds. */
private fun SubscriptionWindow.runsAt(now: Long): Boolean = (resetsAtMillis ?: Long.MAX_VALUE) > now

/** Of all the windows shown at [now], the one with the least left: what gives out first. Null when none is running. */
internal fun tightestWindow(subscriptions: List<SubscriptionUsage>, now: Long): SubscriptionWindow? =
    subscriptions.flatMap { usage ->
        val accounts = usage.accounts
        if (accounts.isNullOrEmpty()) usage.windows else accounts.filter { !it.unavailable }.flatMap { it.windows }
    }.filter { it.runsAt(now) }.maxByOrNull { it.usedPercent }

/** A provider by its name: what it holds back for now, then its windows, an account's under that account's name. */
@Composable
private fun ProviderLeft(usage: SubscriptionUsage, now: Long, tightest: SubscriptionWindow?) {
    val limits = usage.limits.filter { (it.resetsAtMillis ?: Long.MAX_VALUE) > now }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(usage.name, style = Theme[typography][headingStyle], color = Theme[colors][textColor], modifier = Modifier.semantics { heading() })
        for (limit in limits) {
            val model = limit.model
            Held(if (model == null) stringResource(Res.string.chat_usage_subscription_limited) else stringResource(Res.string.model85_model_limited, model), limit.resetsAtMillis, now)
        }
        val accounts = usage.accounts
        if (accounts.isNullOrEmpty()) {
            // A limit already says why there is nothing else.
            if (limits.isEmpty() || usage.windows.isNotEmpty()) WindowsLeft(usage.windows, now, tightest)
        } else {
            accounts.forEachIndexed { index, account ->
                AccountLeft(account, account.label.ifBlank { stringResource(Res.string.chat_usage_subscription_account, (index + 1).toString()) }, now, tightest)
            }
        }
    }
}

@Composable
private fun AccountLeft(account: SubscriptionAccount, name: String, now: Long, tightest: SubscriptionWindow?) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, style = lunaRowWords, color = Theme[colors][textColor])
        if (account.unavailable) {
            Text(stringResource(Res.string.model85_account_unavailable), style = Theme[typography][bodySmall], color = PhaseTone.NeedsYou.color())
        } else {
            val limited = account.limited && (account.resetsAtMillis ?: Long.MAX_VALUE) > now
            if (limited) Held(stringResource(Res.string.chat_usage_subscription_limited), account.resetsAtMillis, now)
            if (!limited || account.windows.isNotEmpty()) WindowsLeft(account.windows, now, tightest)
        }
    }
}

/** Something a provider holds back for a while: what it is, with a dark moon at the line's end, and until when. */
@Composable
private fun Held(words: String, until: Long?, now: Long) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textColor], modifier = Modifier.weight(1f))
            PhaseMark(0f, tone = PhaseTone.Quiet)
        }
        if (until != null) StartsAnew(until, now)
    }
}

@Composable
private fun WindowsLeft(windows: List<SubscriptionWindow>, now: Long, tightest: SubscriptionWindow?) {
    if (windows.isEmpty()) {
        Unavailable()
        return
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        for (window in windows) {
            // The very window, not one like it: two accounts can stand at the same number.
            if (window.runsAt(now)) WindowLeft(window, now, large = window === tightest) else WindowOver(window)
        }
    }
}

/** A window: its name and how much of it is left, the same as a thin line, and when it starts anew. [large], as the page's figure. */
@Composable
private fun WindowLeft(window: SubscriptionWindow, now: Long, large: Boolean) {
    val locale = Locale.current.toLanguageTag()
    // Rounded once, so that what is left and what is used add up.
    val used = (window.usedPercent * 10).roundToInt()
    val left = 1000 - used
    val percent = if (left % 10 == 0) "${left / 10}%" else "${quotaPercent(left, locale)}%"
    val words = stringResource(Res.string.moon_pages_left, percent)
    val spoken = stringResource(Res.string.chat_usage_subscription_percent, quotaPercent(left, locale), quotaPercent(used, locale))
    val exactly = Modifier.semantics { contentDescription = spoken }
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (large) {
            Row(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(window.label, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                    Figure(numberFigure(words, percent), exactly)
                }
                RealMoon(96.dp, phase = remember(left) { moonWithLeft(left / 1000.0) })
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(window.label, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.weight(1f))
                Text(words, style = Theme[typography][bodySmall].copy(fontFeatureSettings = "tnum"), color = Theme[colors][textColor], singleLine = true, modifier = exactly)
            }
        }
        ShareLine(left / 1000f, Modifier.fillMaxWidth())
        window.resetsAtMillis?.let { StartsAnew(it, now) }
    }
}

/** A window past its reset. */
@Composable
private fun WindowOver(window: SubscriptionWindow) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(window.label, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.weight(1f))
        Unavailable()
    }
}

/** [words] ("36% left") as a figure: the [number] in them at its size, the rest standing back. */
@Composable
private fun numberFigure(words: String, number: String): AnnotatedString {
    val quiet = Theme[colors][textTertiary]
    return remember(words, number, quiet) {
        buildAnnotatedString {
            val small = SpanStyle(color = quiet, fontSize = 0.5.em)
            val from = words.indexOf(number).coerceAtLeast(0)
            withStyle(small) { append(words.take(from)) }
            append(words.drop(from).take(number.length))
            withStyle(small) { append(words.drop(from + number.length)) }
        }
    }
}

/** The waning Moon with [left] (0 to 1) of its face still lit. */
internal fun moonWithLeft(left: Double): MoonPhase =
    MoonPhase.ofAge(MoonPhase.SYNODIC_DAYS * (1 - acos(1 - 2 * left.coerceIn(0.0, 1.0)) / (2 * PI)))

@Composable
private fun StartsAnew(at: Long, now: Long) {
    Text(resetTime(at, uses24HourClock(), now), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
}

/** [tenths] of a percent in the digits and with the comma of [locale], always with one place after it. */
internal expect fun quotaPercent(tenths: Int, locale: String): String

@Composable
private fun Unavailable() {
    Text(stringResource(Res.string.chat_usage_subscription_unavailable), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
}

@Composable
private fun subscriptionNow(subscriptions: List<SubscriptionUsage>, clock: Clock, visible: Boolean): Long {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val resets = remember(subscriptions) {
        buildList {
            for (usage in subscriptions) {
                usage.limits.mapNotNullTo(this) { it.resetsAtMillis }
                usage.windows.mapNotNullTo(this) { it.resetsAtMillis }
                for (account in usage.accounts.orEmpty()) {
                    if (account.limited) account.resetsAtMillis?.let { add(it) }
                    account.windows.mapNotNullTo(this) { it.resetsAtMillis }
                }
            }
        }.sorted()
    }
    var now by remember(clock, resets, visible) { mutableLongStateOf(clock.now().toEpochMilliseconds()) }
    LaunchedEffect(clock, resets, lifecycle, visible) {
        if (!visible || resets.isEmpty()) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (currentCoroutineContext().isActive) {
                val sampled = clock.now().toEpochMilliseconds()
                now = sampled
                // Wakes at every minute's boundary, midnight's too, or at an earlier reset.
                val nextMinute = 60_000 - sampled.mod(60_000L)
                val nextReset = resets.firstOrNull { it > sampled && it <= sampled + nextMinute }
                delay(nextReset?.minus(sampled) ?: nextMinute)
            }
        }
    }
    return now
}
