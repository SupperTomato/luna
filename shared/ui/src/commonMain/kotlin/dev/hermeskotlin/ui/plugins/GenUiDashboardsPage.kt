package dev.hermeskotlin.ui.plugins

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.config.ConfigApi
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.plugins.DashboardPlugin
import dev.hermeskotlin.core.plugins.GENUI_PLUGIN
import dev.hermeskotlin.core.plugins.GENUI_TODAY
import dev.hermeskotlin.core.plugins.GenUiApi
import dev.hermeskotlin.core.plugins.GenUiDashboard
import dev.hermeskotlin.core.plugins.GenUiDashboardLink
import dev.hermeskotlin.core.plugins.GenUiDashboardStatus
import dev.hermeskotlin.core.plugins.PluginTab
import dev.hermeskotlin.core.plugins.dashboardStatus
import dev.hermeskotlin.core.plugins.dashboards
import dev.hermeskotlin.core.plugins.genUiDashboardLink
import dev.hermeskotlin.core.plugins.genUiDashboardRoute
import dev.hermeskotlin.core.plugins.refreshDashboard
import dev.hermeskotlin.core.plugins.today
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.LayoutDashboard
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PageFoot
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.SystemBrowserUriHandler
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.admin.AdminPage
import dev.hermeskotlin.ui.admin.AdminPageKey
import dev.hermeskotlin.ui.admin.AdminRow
import dev.hermeskotlin.ui.admin.AdminRowsLoading
import dev.hermeskotlin.ui.admin.AdminStatement
import dev.hermeskotlin.ui.admin.AdminStatementLoading
import dev.hermeskotlin.ui.admin.LunaHermesBar
import dev.hermeskotlin.ui.admin.LunaHermesLabel
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.relativeTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.skilltools.PageParagraph
import dev.hermeskotlin.ui.workspace.WordKey
import dev.hermeskotlin.ui.workspace.rowPress
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform
import kotlin.time.Instant

/*
 * Hermes GenUI's dashboards in Plugins (upstream #698): Today and the saved dashboards of the selected profile, each
 * with its snapshot status and an explicit Refresh. Read only while a page is on screen and the app is in front;
 * nothing polls in the background.
 */

/** The app's GenUI client; null in a partial graph (previews, some tests), where GenUI opens like any plugin. */
@Composable
internal fun rememberGenUiApi(): GenUiApi? =
    remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<GenUiApi>() }.getOrNull() }

/**
 * The Plugins page with GenUI's own destination: tapping Hermes GenUI opens its dashboards here instead of a
 * dashboard page (the plugin declares none). [plugins] draws the list with the tap it's given.
 */
@Composable
internal fun GenUiPluginsHost(
    gateway: SavedGateway,
    profile: String?,
    onOpenPlugin: (DashboardPlugin) -> Unit,
    plugins: @Composable (onOpenPlugin: (DashboardPlugin) -> Unit) -> Unit,
) {
    val api = rememberGenUiApi()
    var genUiOpen by remember(gateway.gatewayUrl, profile) { mutableStateOf(false) }
    if (genUiOpen && api != null) {
        GenUiDashboardsPage(
            api, gateway.gatewayUrl, profile, onBack = { genUiOpen = false },
            // The Webapp at the gateway's own address opens in the app's plugin viewer, as a plugin's page does.
            onOpenInApp = { route, title -> onOpenPlugin(DashboardPlugin(GENUI_PLUGIN, label = title, tab = PluginTab(route))) },
        )
    } else {
        plugins { plugin -> if (plugin.name == GENUI_PLUGIN && api != null) genUiOpen = true else onOpenPlugin(plugin) }
    }
}

@Composable
internal fun GenUiDashboardsPage(
    api: GenUiApi,
    gateway: GatewayUrl,
    profile: String?,
    onBack: () -> Unit,
    onOpenInApp: (route: String, title: String) -> Unit,
) {
    val browser = LocalUriHandler.current
    key(gateway, profile) {
        var selected by remember { mutableStateOf<GenUiDashboard?>(null) }
        var retry by remember { mutableIntStateOf(0) }
        val index by produceState<GenUiDashboardIndexState?>(null, retry) {
            value = null
            val today = api.today(gateway, profile)
            val pages = api.dashboards(gateway, profile)
            val title = (today as? ApiResult.Success)?.value?.title?.takeIf { it.isNotBlank() }
            value = GenUiDashboardIndexState(
                listOfNotNull(title?.let { GenUiDashboard(GENUI_TODAY, it, GENUI_TODAY) }) +
                    (pages as? ApiResult.Success)?.value.orEmpty(),
                failed = today !is ApiResult.Success || pages !is ApiResult.Success,
            )
        }
        PlatformBackHandler(enabled = true) { if (selected == null) onBack() else selected = null }
        val page = selected
        if (page == null) {
            GenUiDashboardIndex(index?.entries.orEmpty(), index == null, index?.failed == true, onBack, { retry++ }) { selected = it }
        } else key(page.slug) {
            val title = page.title.ifBlank { page.slug }
            // Web Access is the gateway's, read once per dashboard opened; the link carries the chosen profile.
            val link by produceState<GenUiWebappLink?>(null) {
                val config = rememberedConfigApi()?.values(gateway, null)
                value = when (config) {
                    is ApiResult.Success -> genUiDashboardLink(gateway, config.value, profile, page.slug)
                        ?.let { GenUiWebappLink.Ready(it) } ?: GenUiWebappLink.Off
                    else -> GenUiWebappLink.Unknown
                }
            }
            fun open(found: GenUiDashboardLink) {
                when {
                    found.inApp -> onOpenInApp(genUiDashboardRoute(profile, page.slug), title)
                    browser is SystemBrowserUriHandler -> browser.openInSystemBrowser(found.url)
                    else -> runCatching { browser.openUri(found.url) }
                }
            }
            // Choosing a dashboard shows it, as the Webapp's sidebar does; its status stays here underneath.
            var opened by remember { mutableStateOf(false) }
            LaunchedEffect(link) {
                val ready = link as? GenUiWebappLink.Ready ?: return@LaunchedEffect
                if (!opened) {
                    opened = true
                    open(ready.link)
                }
            }
            GenUiDashboardStatusPage(api, gateway, profile, page, onBack = { selected = null }) {
                GenUiWebappRow(link) { (link as? GenUiWebappLink.Ready)?.let { open(it.link) } }
            }
        }
    }
}

private data class GenUiDashboardIndexState(val entries: List<GenUiDashboard>, val failed: Boolean)

/** The dashboards of a profile: today's as the page's headline, then the saved ones; why the page is short when GenUI couldn't be read. */
@Composable
internal fun GenUiDashboardIndex(
    entries: List<GenUiDashboard>,
    loading: Boolean,
    failed: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    open: (GenUiDashboard) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        LunaHermesBar(stringResource(Res.string.port4_genui4_title), onBack = onBack, subtitle = stringResource(Res.string.port4_genui4_dashboards_detail), large = false)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading -> Box(Modifier.padding(horizontal = PageCardSide, vertical = 4.dp)) { AdminRowsLoading(rows = 3) }
                entries.isEmpty() && failed -> EmptyState(Glyphs.CloudOff, stringResource(Res.string.port4_genui4_dashboards_failed), stringResource(Res.string.port4_genui4_dashboards_failed_detail), error = true) {
                    Button(stringResource(Res.string.app_try_again), onClick = onRetry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
                }
                entries.isEmpty() -> EmptyState(Glyphs.LayoutDashboard, stringResource(Res.string.port4_genui4_dashboards_empty), stringResource(Res.string.port4_genui4_dashboards_empty_detail))
                else -> GenUiDashboardList(entries, failed, onRetry, open)
            }
        }
    }
}

@Composable
private fun GenUiDashboardList(entries: List<GenUiDashboard>, failed: Boolean, onRetry: () -> Unit, open: (GenUiDashboard) -> Unit) {
    val (todays, saved) = remember(entries) { entries.partition { it.slug == GENUI_TODAY } }
    val list = rememberLazyListState()
    ScrollbarBox(list, Modifier.fillMaxSize(), bottomInset = PageFoot) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = PageCardSide, end = PageCardSide, top = 4.dp, bottom = PageFoot)) {
            items(todays, key = { it.slug }) { entry -> TodaysDashboard(entry.title.ifBlank { entry.slug }, onOpen = { open(entry) }) }
            if (saved.isNotEmpty()) {
                item(key = "h-saved") {
                    LunaHermesLabel(stringResource(Res.string.port4_genui4_dashboards), Modifier.padding(top = if (todays.isNotEmpty()) 28.dp else 0.dp), count = saved.size)
                }
                items(saved, key = { "d-${it.slug}" }) { entry -> AdminRow(entry.title.ifBlank { entry.slug }, seed = entry.slug, onClick = { open(entry) }) }
            }
            if (failed) item(key = "failed") {
                Column(Modifier.padding(start = LunaRowInset, end = LunaRowInset, top = 22.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AdminOutcome(stringResource(Res.string.port4_genui4_dashboards_partial), running = false, failed = true)
                    WordKey(stringResource(Res.string.app_try_again), onClick = onRetry)
                }
            }
        }
    }
}

/** The day's dashboard, which GenUI keeps up by itself, set over the saved ones as a headline is. */
@Composable
private fun TodaysDashboard(title: String, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .handCursor()
            .clickable(interactionSource = null, indication = rowPress(shape), role = Role.Button, onClick = onOpen)
            .padding(horizontal = LunaRowInset, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(title, style = Theme[typography][headingStyle], color = Theme[colors][text])
        Text(stringResource(Res.string.port4_genui4_today_detail), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}

/** One dashboard's snapshot status and Refresh; while a refresh runs, its status is checked every 5 s, in front only. */
@Composable
private fun GenUiDashboardStatusPage(
    api: GenUiApi,
    gateway: GatewayUrl,
    profile: String?,
    page: GenUiDashboard,
    onBack: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var status by remember { mutableStateOf<GenUiDashboardStatus?>(null) }
    var readFailed by remember { mutableStateOf(false) }
    var refreshFailed by remember { mutableStateOf(false) }
    var check by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(true) }
    var requesting by remember { mutableStateOf(false) }
    LaunchedEffect(check) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                val response = api.dashboardStatus(gateway, profile, page.slug)
                ensureActive()
                if (response is ApiResult.Success) status = response.value
                readFailed = response !is ApiResult.Success
                if (!readFailed) refreshFailed = false
                checking = false
                if (readFailed || status?.refreshing != true) break
                delay(5_000)
            } while (true)
        }
    }
    GenUiDashboardStatusView(
        title = page.title.ifBlank { page.slug },
        status = status,
        checking = checking,
        readFailed = readFailed,
        refreshFailed = refreshFailed,
        requesting = requesting,
        onBack = onBack,
        onCheck = {
            checking = true
            check++
        },
        onRefresh = {
            if (!requesting && !checking && status?.refreshing != true) {
                requesting = true
                scope.launch {
                    try {
                        // One POST per tap at most: a second tap while this one is out is ignored above.
                        val reply = api.refreshDashboard(gateway, profile, page.slug)
                        ensureActive()
                        if (reply is ApiResult.Success) {
                            status = reply.value
                            if (reply.value.refreshing) check++
                        } else refreshFailed = true
                    } finally {
                        requesting = false
                    }
                }
            }
        },
        extra = extra,
    )
}

/** Whether this gateway's Hermes Webapp can show the dashboard: not read yet, unknown, off, or here. */
internal sealed interface GenUiWebappLink {
    data object Unknown : GenUiWebappLink
    data object Off : GenUiWebappLink
    data class Ready(val link: GenUiDashboardLink) : GenUiWebappLink
}

/** The way to the dashboard itself: the page's lit key, or in words what's missing for it when Web Access is off. */
@Composable
internal fun GenUiWebappRow(link: GenUiWebappLink?, onOpen: () -> Unit) {
    when (link) {
        is GenUiWebappLink.Ready -> AdminPageKey(
            stringResource(if (link.link.inApp) Res.string.port4_genui4_open_dashboard else Res.string.port4_genui4_open_in_browser),
            onClick = onOpen,
            icon = if (link.link.inApp) Glyphs.LayoutDashboard else Glyphs.ExternalLink,
        )
        GenUiWebappLink.Off -> PageParagraph(stringResource(Res.string.port4_genui4_webapp_off))
        GenUiWebappLink.Unknown -> PageParagraph(stringResource(Res.string.port4_genui4_webapp_unknown))
        null -> Unit
    }
}

/** The app's config client (Web Access lives in the gateway's config); null in a partial graph. */
private fun rememberedConfigApi(): ConfigApi? =
    runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ConfigApi>() }.getOrNull()

/**
 * The status page as drawn, from plain values, so a preview or snapshot can show each state: how old the snapshot is, what
 * went wrong with it, the way to the dashboard itself ([extra]) and, quieter, a new snapshot.
 */
@Composable
internal fun GenUiDashboardStatusView(
    title: String,
    status: GenUiDashboardStatus?,
    checking: Boolean,
    readFailed: Boolean,
    refreshFailed: Boolean,
    requesting: Boolean,
    onBack: () -> Unit,
    onCheck: () -> Unit,
    onRefresh: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    AdminPage(title, onBack, subtitle = stringResource(Res.string.port4_genui4_dashboard_subtitle)) {
        val unsure = readFailed || refreshFailed
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when {
                status != null -> GenUiSnapshot(status.at, refreshing = status.refreshing && !readFailed)
                checking -> AdminStatementLoading()
                // Read, and there is none: Today has no snapshot until GenUI keeps one.
                !unsure -> GenUiSnapshot(at = null, refreshing = false)
            }
            val side = Modifier.padding(horizontal = LunaRowInset)
            status?.error?.takeIf { it.isNotBlank() }?.let { AdminOutcome(it, running = false, failed = true, modifier = side) }
            if (unsure) {
                AdminOutcome(
                    stringResource(if (refreshFailed) Res.string.port4_genui4_refresh_unconfirmed else Res.string.port4_genui4_status_failed),
                    running = false, failed = true, modifier = side,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            extra()
            when {
                // Before anything else is asked of GenUI, whether it still answers.
                unsure -> AdminPageKey(stringResource(Res.string.port4_genui4_check_status), onClick = onCheck, enabled = !checking, icon = Glyphs.RefreshCw, variant = ButtonVariant.Secondary)
                status != null -> AdminPageKey(
                    stringResource(Res.string.port4_genui4_refresh),
                    onClick = onRefresh,
                    enabled = !checking && !status.refreshing,
                    // The key itself turns while GenUI takes the snapshot, not only while the tap is sent.
                    loading = requesting || status.refreshing,
                    icon = Glyphs.RefreshCw,
                    variant = ButtonVariant.Secondary,
                )
            }
        }
    }
}

/** How old the dashboard's snapshot is, or that a new one is on its way, with the age of the one it replaces under it. */
@Composable
private fun GenUiSnapshot(at: String?, refreshing: Boolean) {
    val age = genUiSnapshotWords(at)
    if (refreshing) {
        AdminStatement(stringResource(Res.string.port4_genui4_refreshing), age) { PhaseMark(0.5f, size = 14.dp, tone = PhaseTone.Working) }
    } else {
        AdminStatement(age)
    }
}

/** "Last snapshot: 5m ago", from GenUI's ISO time; the time as written when it isn't one; "none yet" without one. */
@Composable
private fun genUiSnapshotWords(at: String?): String {
    if (at.isNullOrBlank()) return stringResource(Res.string.port4_genui4_snapshot_none)
    val seconds = remember(at) { runCatching { Instant.parse(at).toEpochMilliseconds() / 1000.0 }.getOrNull() }
        ?: return stringResource(Res.string.port4_genui4_snapshot_at, at)
    return when (val age = relativeTime(seconds)) {
        "now", "" -> stringResource(Res.string.port4_genui4_snapshot_now)
        else -> stringResource(Res.string.port4_genui4_snapshot_ago, age)
    }
}
