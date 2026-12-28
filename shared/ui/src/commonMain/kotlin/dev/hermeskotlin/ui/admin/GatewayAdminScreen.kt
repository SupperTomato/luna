package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.DelegationPresets
import dev.hermeskotlin.core.admin.DelegationPresetsApi
import dev.hermeskotlin.core.admin.EnvKey
import dev.hermeskotlin.core.admin.GatewayHealth
import dev.hermeskotlin.core.admin.HousekeepingApi
import dev.hermeskotlin.core.admin.MaintenanceApi
import dev.hermeskotlin.core.admin.McpAdminApi
import dev.hermeskotlin.core.admin.McpServerInfo
import dev.hermeskotlin.core.admin.MemoryAdminApi
import dev.hermeskotlin.core.admin.MemoryStatus
import dev.hermeskotlin.core.admin.MessagingAdminApi
import dev.hermeskotlin.core.admin.MessagingPlatform
import dev.hermeskotlin.core.admin.OAuthProvider
import dev.hermeskotlin.core.admin.Pairing
import dev.hermeskotlin.core.admin.ProvidersApi
import dev.hermeskotlin.core.admin.SessionStats
import dev.hermeskotlin.core.admin.ShellHooks
import dev.hermeskotlin.core.admin.ShellHooksApi
import dev.hermeskotlin.core.admin.SystemStats
import dev.hermeskotlin.core.admin.UpdateCheck
import dev.hermeskotlin.core.admin.WebhookList
import dev.hermeskotlin.core.admin.WebhooksApi
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.EclipsedMoon
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.Activity
import dev.hermeskotlin.designsystem.icons.Anchor
import dev.hermeskotlin.designsystem.icons.Brain
import dev.hermeskotlin.designsystem.icons.Bug
import dev.hermeskotlin.designsystem.icons.Chrome
import dev.hermeskotlin.designsystem.icons.Cpu
import dev.hermeskotlin.designsystem.icons.FolderOpen
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Import
import dev.hermeskotlin.designsystem.icons.KeyRound
import dev.hermeskotlin.designsystem.icons.Keyboard
import dev.hermeskotlin.designsystem.icons.MessageCircle
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.Package
import dev.hermeskotlin.designsystem.icons.Plug
import dev.hermeskotlin.designsystem.icons.Puzzle
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Route
import dev.hermeskotlin.designsystem.icons.ScrollText
import dev.hermeskotlin.designsystem.icons.ServerCog
import dev.hermeskotlin.designsystem.icons.SquareKanban
import dev.hermeskotlin.designsystem.icons.SquareTerminal
import dev.hermeskotlin.designsystem.icons.Terminal
import dev.hermeskotlin.designsystem.icons.Webhook
import dev.hermeskotlin.designsystem.icons.Wrench
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.gateways.savedLabel
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.NavRow
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The parts of gateway admin, each a page of its own. */
enum class AdminSection(val title: StringResource, val detail: StringResource, val icon: ImageVector) {
    Maintenance(Res.string.gwadmin_maintenance, Res.string.gwadmin_maintenance_detail, Glyphs.Activity),
    Logs(Res.string.gwadmin_logs, Res.string.gwadmin_logs_detail, Glyphs.ScrollText),
    Console(Res.string.gwadmin_console, Res.string.gwadmin_console_detail, Glyphs.SquareTerminal),
    Cli(Res.string.gwa3_cli, Res.string.gwa3_cli_detail, Glyphs.Keyboard),
    Operations(Res.string.gwa3_ops, Res.string.gwa3_ops_detail, Glyphs.Wrench),
    Hooks(Res.string.gwa3_hooks, Res.string.gwa3_hooks_detail, Glyphs.Anchor),
    Webhooks(Res.string.gwa3_webhooks, Res.string.gwa3_webhooks_detail, Glyphs.Webhook),
    Providers(Res.string.gwadmin_providers, Res.string.gwadmin_providers_detail, Glyphs.Cpu),
    Keys(Res.string.gwadmin_keys, Res.string.gwadmin_keys_detail, Glyphs.KeyRound),
    Mcp(Res.string.gwadmin_mcp, Res.string.gwadmin_mcp_detail, Glyphs.Plug),
    Memory(Res.string.gwadmin_memory_title, Res.string.gwadmin_memory_detail, Glyphs.Brain),
    Messaging(Res.string.gwadmin_messaging, Res.string.gwadmin_messaging_detail, Glyphs.MessageCircle),
    Plugins(Res.string.gwadmin_plugins, Res.string.gwadmin_plugins_detail, Glyphs.Puzzle),
    Presets(Res.string.gwa3_presets, Res.string.gwa3_presets_detail, Glyphs.Route),
    Kanban(Res.string.gwa3_kanban, Res.string.gwa3_kanban_detail, Glyphs.SquareKanban),
    Browser(Res.string.gwa3_browser, Res.string.gwa3_browser_detail, Glyphs.Chrome),
    Sessions(Res.string.gwadmin_sessions, Res.string.gwadmin_sessions_detail, Glyphs.MessagesSquare),
    Import(Res.string.gwa3_import, Res.string.gwa3_import_detail, Glyphs.Import),
    Terminal(Res.string.port3term_title, Res.string.port3term_detail, Glyphs.Terminal),
    Files(Res.string.files3_title, Res.string.files3_detail, Glyphs.FolderOpen),

    /** Docker on the gateway's computer, over its SSH way in (Docker5Page.kt); listed only when one is set up. */
    Containers(Res.string.dk5_title, Res.string.dk5_detail, Glyphs.Package),
}

/** The hub's groups, in order; every part is in one. What keeps Hermes up comes first, then the ways into its computer. */
internal val AdminHubGroups: List<Pair<StringResource, List<AdminSection>>> = listOf(
    Res.string.luna_hermes_admin_running to listOf(AdminSection.Maintenance, AdminSection.Logs, AdminSection.Operations),
    Res.string.obsidian_workspace_commands to listOf(AdminSection.Console, AdminSection.Cli, AdminSection.Terminal, AdminSection.Files, AdminSection.Containers),
    Res.string.luna_hermes_admin_models to listOf(AdminSection.Providers, AdminSection.Keys, AdminSection.Presets),
    Res.string.luna_hermes_admin_connections to listOf(AdminSection.Mcp, AdminSection.Messaging, AdminSection.Webhooks, AdminSection.Hooks, AdminSection.Browser),
    Res.string.luna_hermes_admin_agent to listOf(AdminSection.Memory, AdminSection.Plugins, AdminSection.Kanban),
    Res.string.luna_hermes_admin_chats to listOf(AdminSection.Sessions, AdminSection.Import),
)

/**
 * The hub's groups with the parts [query] finds, by name or by what they do ([words]), without the ones left empty. A
 * group found by its own name ([groupWords]) keeps all of its parts. [hidden] parts are never found.
 */
internal fun adminHubMatches(
    query: String,
    hidden: Set<AdminSection>,
    groupWords: (StringResource) -> String,
    words: (AdminSection) -> List<String>,
): List<Pair<StringResource, List<AdminSection>>> = AdminHubGroups.mapNotNull { (group, all) ->
    val parts = all.filterNot { it in hidden }
    val found = if (workspaceFinds(query, groupWords(group))) parts else parts.filter { workspaceFinds(query, *words(it).toTypedArray()) }
    if (found.isEmpty()) null else group to found
}

/** Words of the app's own about the gateway, plain ([one]) or for a [count] of things ([many]), with what stands in them. */
internal data class HubWords(val one: StringResource? = null, val many: PluralStringResource? = null, val count: Int = 0, val args: List<Any> = emptyList())

private fun said(words: StringResource, vararg args: Any) = HubWords(one = words, args = args.toList())

private fun counted(words: PluralStringResource, count: Int) = HubWords(many = words, count = count, args = listOf(count))

@Composable
private fun HubWords.text(): String = when {
    many != null -> pluralStringResource(many, count, *args.toTypedArray())
    one != null -> stringResource(one, *args.toTypedArray())
    else -> ""
}

/** Whether a part's state is only news, waits for the user, or is a failure. */
internal enum class HubMood { Quiet, Waits, Failed }

/** What state a part of the hub is in: its [parts] are read one after another. Without any, there is nothing to say and the row keeps to what the page is for. */
internal data class HubLine(val parts: List<HubWords>, val mood: HubMood = HubMood.Quiet) {
    constructor(words: HubWords, mood: HubMood = HubMood.Quiet) : this(listOf(words), mood)
}

/** How much of it is taken, 0 to 1; null when the host didn't say. */
internal val SystemStats.Usage.share: Float?
    get() = percent?.let { (it / 100).toFloat() } ?: if (total > 0) (used.toDouble() / total).toFloat() else null

/** From here on a memory or a disk is nearly full, and the page says so first. */
internal const val NEARLY_FULL = 0.9f

/** How the machine is, in one sentence: what is short first, else that all is well and for how long. */
internal fun hubSentence(health: GatewayHealth, stats: SystemStats?): HubWords {
    val memory = (stats?.memory?.share ?: 0f) > NEARLY_FULL
    val disk = (stats?.disk?.share ?: 0f) > NEARLY_FULL
    val up = stats?.uptimeSeconds?.takeIf { it >= 60 }
    return when {
        !health.ok -> said(Res.string.moon_admin_unwell)
        memory && disk -> said(Res.string.moon_admin_both_full)
        disk -> said(Res.string.moon_admin_disk_full)
        memory -> said(Res.string.moon_admin_memory_full)
        up == null -> said(Res.string.moon_admin_well)
        up >= 86_400 -> counted(Res.plurals.moon_admin_well_days, (up / 86_400).toInt())
        up >= 3_600 -> counted(Res.plurals.moon_admin_well_hours, (up / 3_600).toInt())
        else -> counted(Res.plurals.moon_admin_well_minutes, (up / 60).toInt())
    }
}

internal fun updateLine(check: UpdateCheck): HubLine = when {
    check.updateAvailable -> HubLine(said(Res.string.moon_admin_state_update_ready))
    check.behind == 0 -> HubLine(said(Res.string.moon_admin_state_up_to_date))
    // The check couldn't tell: nothing is claimed.
    else -> HubLine(emptyList())
}

internal fun providersLine(providers: List<OAuthProvider>): HubLine {
    val signedIn = providers.count { it.signedIn }
    return HubLine(if (signedIn == 0) said(Res.string.moon_admin_state_none_signed_in) else counted(Res.plurals.moon_admin_state_signed_in, signedIn))
}

/** A messaging platform's keys are counted with the platform, as they are edited there. */
internal fun keysLine(keys: List<EnvKey>): HubLine {
    val set = keys.count { it.isSet && !it.channelManaged }
    return HubLine(if (set == 0) said(Res.string.moon_admin_state_no_keys) else counted(Res.plurals.moon_admin_state_keys, set))
}

internal fun toolServersLine(servers: List<McpServerInfo>): HubLine {
    val on = servers.count { it.enabled }
    val off = servers.size - on
    return when {
        servers.isEmpty() -> HubLine(said(Res.string.moon_admin_state_none))
        off == 0 -> HubLine(counted(Res.plurals.moon_admin_state_servers, on))
        else -> HubLine(listOf(counted(Res.plurals.moon_admin_state_servers, on), counted(Res.plurals.moon_admin_state_off, off)))
    }
}

/** Someone who waits to be let in comes before a platform that can't connect, and that before how many can. */
internal fun messagingLine(platforms: List<MessagingPlatform>, pairing: Pairing?): HubLine {
    val on = platforms.filter { it.enabled }
    val waiting = pairing?.pending.orEmpty().size
    val failed = on.firstOrNull { it.failed }
    val connected = on.count { it.state == "connected" }
    return when {
        waiting > 0 -> HubLine(counted(Res.plurals.moon_admin_state_pairing, waiting), HubMood.Waits)
        failed != null -> HubLine(said(Res.string.moon_admin_state_platform_failed, failed.name), HubMood.Failed)
        connected > 0 -> HubLine(counted(Res.plurals.moon_admin_state_platforms, connected))
        on.isNotEmpty() -> HubLine(counted(Res.plurals.moon_admin_state_platforms_on, on.size))
        else -> HubLine(said(Res.string.moon_admin_state_no_platform))
    }
}

/** On, but the gateway says it couldn't start or was thrown off. */
internal val MessagingPlatform.failed: Boolean get() = enabled && (!errorMessage.isNullOrBlank() || state.endsWith("failed") || state == "error")

internal fun webhooksLine(list: WebhookList): HubLine = when {
    !list.enabled -> HubLine(said(Res.string.gwa3_off))
    list.subscriptions.isEmpty() -> HubLine(said(Res.string.gwa3_webhooks_none))
    else -> HubLine(counted(Res.plurals.moon_admin_state_subscriptions, list.subscriptions.size))
}

/** A hook that wasn't approved never runs, and only the user can approve it; one whose script is gone fails on its own. */
internal fun hooksLine(hooks: ShellHooks): HubLine {
    val unapproved = hooks.hooks.count { !it.allowed }
    val broken = hooks.hooks.count { it.allowed && !it.executable }
    return when {
        hooks.hooks.isEmpty() -> HubLine(said(Res.string.moon_admin_state_none))
        unapproved > 0 -> HubLine(counted(Res.plurals.moon_admin_state_hooks_unapproved, unapproved), HubMood.Waits)
        broken > 0 -> HubLine(counted(Res.plurals.moon_admin_state_hooks_broken, broken), HubMood.Failed)
        else -> HubLine(counted(Res.plurals.moon_admin_state_hooks, hooks.hooks.size))
    }
}

internal fun memoryLine(status: MemoryStatus): HubLine {
    val active = status.active.ifBlank { return HubLine(said(Res.string.gwadmin_memory_builtin)) }
    val ready = status.providers.firstOrNull { it.name == active }?.let { it.status == "ready" } ?: true
    return if (ready) HubLine(said(Res.string.moon_admin_state_memory, active)) else HubLine(said(Res.string.moon_admin_state_memory_unready, active), HubMood.Failed)
}

internal fun presetsLine(presets: DelegationPresets): HubLine {
    val active = presets.active
    return when {
        !active.isNullOrBlank() -> HubLine(said(Res.string.moon_admin_state_preset, active))
        presets.names.isEmpty() -> HubLine(said(Res.string.moon_admin_state_none))
        else -> HubLine(counted(Res.plurals.moon_admin_state_presets, presets.names.size))
    }
}

internal fun chatsLine(stats: SessionStats): HubLine =
    HubLine(listOfNotNull(counted(Res.plurals.moon_admin_state_chats, stats.total), stats.archived.takeIf { it > 0 }?.let { counted(Res.plurals.moon_admin_state_archived, it) }))

/** The parts whose row says a state; the rest are only places to go. */
internal val HubStated: Set<AdminSection> = setOf(
    AdminSection.Maintenance, AdminSection.Providers, AdminSection.Keys, AdminSection.Presets, AdminSection.Mcp, AdminSection.Messaging,
    AdminSection.Webhooks, AdminSection.Hooks, AdminSection.Memory, AdminSection.Sessions,
)

/** The gateway's routes the hub asks. They are the ones the pages themselves read. */
internal class HubRoutes(
    val maintenance: MaintenanceApi,
    val providers: ProvidersApi,
    val servers: McpAdminApi,
    val messaging: MessagingAdminApi,
    val webhooks: WebhooksApi,
    val hooks: ShellHooksApi,
    val memory: MemoryAdminApi,
    val chats: HousekeepingApi,
    val presets: DelegationPresetsApi,
)

/** Null where the app's parts aren't set up (a preview): the hub then only says what its pages are for. */
private fun hubRoutes(): HubRoutes? {
    val koin = KoinPlatform.getKoinOrNull() ?: return null
    return HubRoutes(
        maintenance = koin.getOrNull<MaintenanceApi>() ?: return null,
        providers = koin.getOrNull<ProvidersApi>() ?: return null,
        servers = koin.getOrNull<McpAdminApi>() ?: return null,
        messaging = koin.getOrNull<MessagingAdminApi>() ?: return null,
        webhooks = koin.getOrNull<WebhooksApi>() ?: return null,
        hooks = koin.getOrNull<ShellHooksApi>() ?: return null,
        memory = koin.getOrNull<MemoryAdminApi>() ?: return null,
        chats = koin.getOrNull<HousekeepingApi>() ?: return null,
        presets = koin.getOrNull<DelegationPresetsApi>() ?: return null,
    )
}

/**
 * What the hub says about one gateway and profile: how the machine is, and the state of each part that has one. Each is
 * read once and kept while one of the pages is open; only the page that was open is asked again after ([forget]), as it
 * may have changed something. Nothing is read by itself later.
 */
@Stable
internal class AdminReport(private val routes: HubRoutes) {
    var health by mutableStateOf<GatewayHealth?>(null)
        private set
    var stats by mutableStateOf<SystemStats?>(null)
        private set

    /** What came back when the gateway couldn't be read; null while it can. */
    var trouble by mutableStateOf<ApiResult<*>?>(null)
        private set

    /** A reading that is given up for the next one ends a moment after that has begun, so they are counted. */
    private var readings by mutableIntStateOf(0)
    val reading: Boolean get() = readings > 0
    private val lines = mutableStateMapOf<AdminSection, HubLine>()
    private val due = HubStated.toMutableSet()

    /** What [part] has to say, or null while it has nothing to. */
    fun line(part: AdminSection): HubLine? = lines[part]?.takeIf { it.parts.isNotEmpty() }

    /** [part] has a state that is still on its way. */
    fun awaits(part: AdminSection): Boolean = trouble == null && part in HubStated && part !in lines

    /** Asks [part] again next time, keeping what it said until then. */
    fun forget(part: AdminSection) {
        if (part in HubStated) due += part
    }

    /** Asks every part again next time. */
    fun forgetAll() {
        due += HubStated
    }

    /** Asks the parts that are due; false when the sign-in has ended. */
    suspend fun read(url: GatewayUrl, profile: String?): Boolean {
        if (due.isEmpty()) return true
        readings++
        try {
            if (AdminSection.Maintenance in due) {
                when (val answer = routes.maintenance.health(url)) {
                    is ApiResult.Success -> {
                        health = answer.value
                        trouble = null
                    }
                    ApiResult.SessionExpired -> return false
                    else -> {
                        trouble = answer
                        return true
                    }
                }
                (routes.maintenance.systemStats(url) as? ApiResult.Success)?.let { stats = it.value }
            }
            coroutineScope {
                // What the gateway has to go and ask somebody for goes beside what it only reads from the profile.
                launch { ask(AdminSection.Maintenance) { routes.maintenance.checkUpdate(url, profile, force = false).say(::updateLine) } }
                launch { ask(AdminSection.Providers) { routes.providers.oauthProviders(url, profile).say(::providersLine) } }
                launch {
                    ask(AdminSection.Messaging) {
                        val pairing = (routes.messaging.pairing(url, profile) as? ApiResult.Success)?.value
                        routes.messaging.platforms(url, profile).say { messagingLine(it, pairing) }
                    }
                }
                launch {
                    ask(AdminSection.Keys) { routes.providers.envKeys(url, profile).say(::keysLine) }
                    ask(AdminSection.Mcp) { routes.servers.servers(url, profile).say(::toolServersLine) }
                    ask(AdminSection.Webhooks) { routes.webhooks.list(url, profile).say(::webhooksLine) }
                    ask(AdminSection.Hooks) { routes.hooks.list(url, profile).say(::hooksLine) }
                    ask(AdminSection.Memory) { routes.memory.status(url, profile).say(::memoryLine) }
                    ask(AdminSection.Sessions) { routes.chats.stats(url, profile).say(::chatsLine) }
                    ask(AdminSection.Presets) { routes.presets.list(url, profile).say(::presetsLine) }
                }
            }
            return true
        } finally {
            readings--
        }
    }

    private suspend fun ask(part: AdminSection, answer: suspend () -> HubLine) {
        if (part !in due) return
        lines[part] = answer()
        due -= part
    }

    /** An answer in words; a route that failed, or that this Hermes doesn't have, says nothing here: its page says why. */
    private fun <T> ApiResult<T>.say(words: (T) -> HubLine): HubLine = (this as? ApiResult.Success)?.let { words(it.value) } ?: HubLine(emptyList())
}

/**
 * Settings › Gateway admin: keeping [gateway] and its Hermes running from the app, for the profile the chats use
 * ([profile], null for the launch profile). Back goes from a page to this list, then out.
 */
@Composable
fun GatewayAdminScreen(gateway: SavedGateway, profile: String?, onBack: () -> Unit, onOpenSession: ((String, String?) -> Unit)? = null) {
    var open by rememberSaveable(gateway.url) { mutableStateOf<String?>(null) }
    val section = open?.let { name -> AdminSection.entries.firstOrNull { it.name == name } }
    val back = { if (section != null) open = null else onBack() }
    PlatformBackHandler(enabled = true, onBack = back)
    val url = gateway.gatewayUrl
    // The sign-in ending closes admin: the app asks for it again on its own.
    val expired = onBack
    // The list keeps its place, and what's typed in its find field, while one of its pages is open.
    val hub = rememberSaveableStateHolder()
    // So does what it says about the gateway.
    val report = remember(gateway.url, profile) { runCatching { hubRoutes() }.getOrNull()?.let(::AdminReport) }
    when (section) {
        null -> hub.SaveableStateProvider(gateway.url) {
            var round by remember { mutableIntStateOf(0) }
            LaunchedEffect(report, round) { if (report?.read(url, profile) == false) expired() }
            AdminHubView(
                subtitle = listOfNotNull(gateway.savedLabel(), profile).joinToString(", "), onBack = onBack,
                onOpen = { part ->
                    report?.forget(part)
                    open = part.name
                },
                // The Docker panel only with an SSH way in to the gateway's computer.
                hidden = if (rememberDocker5Ready(gateway.url)) emptySet() else setOf(AdminSection.Containers),
                report = report,
                seed = gateway.url,
                onRefresh = report?.let { asked ->
                    {
                        round++
                        asked.forgetAll()
                    }
                },
            )
        }
        AdminSection.Maintenance -> MaintenancePage(url, profile, back, expired, onOpen = { open = it.name })
        AdminSection.Logs -> LogsPage(url, profile, back, expired)
        AdminSection.Console -> ConsolePage(url, profile, back)
        AdminSection.Providers -> ProvidersPage(url, profile, back, expired)
        AdminSection.Keys -> KeysPage(url, profile, back, expired)
        AdminSection.Mcp -> McpPage(url, profile, back, expired)
        AdminSection.Memory -> MemoryPage(url, profile, back, expired)
        AdminSection.Messaging -> MessagingPage(url, profile, back, expired)
        AdminSection.Plugins -> PluginMarketPage(url, profile, back, expired)
        AdminSection.Sessions -> HousekeepingPage(url, profile, back, expired, onOpenImport = { open = AdminSection.Import.name })
        AdminSection.Cli -> CliPage(url, profile, back, expired)
        AdminSection.Operations -> OperationsPage(url, profile, back, expired)
        AdminSection.Hooks -> ShellHooksPage(url, profile, back, expired)
        AdminSection.Webhooks -> WebhooksPage(url, profile, back, expired)
        AdminSection.Presets -> DelegationPresetsPage(url, profile, back, expired)
        AdminSection.Kanban -> KanbanFleetPage(url, profile, back, expired)
        AdminSection.Browser -> BrowserCdpPage(url, profile, back, expired)
        AdminSection.Import -> ForeignImportPage(url, profile, back, expired, onOpenSession?.let { open -> { id, title -> onBack(); open(id, title) } })
        AdminSection.Terminal -> dev.hermeskotlin.ui.terminal.TerminalPage(url, profile, back)
        AdminSection.Files -> dev.hermeskotlin.ui.files.FilesManagerPage(url, profile, back)
        AdminSection.Containers -> Docker5Page(gateway.url, back)
    }
}

/**
 * The hub: how the machine is in one sentence with what it has left under it, a field that finds a part by what it does,
 * then the parts, each with the state it is in ([report]). Without a report, and while something is looked for, a row
 * says what its page is for instead.
 */
@Composable
internal fun AdminHubView(
    subtitle: String,
    onBack: () -> Unit,
    onOpen: (AdminSection) -> Unit,
    hidden: Set<AdminSection> = emptySet(),
    report: AdminReport? = null,
    /** Whose world stands beside the sentence: the gateway's. */
    seed: String = subtitle,
    onRefresh: (() -> Unit)? = null,
) {
    val find = rememberTextFieldState()
    val query = find.text.toString()
    val groupNames = AdminHubGroups.associate { (group, _) -> group to stringResource(group) }
    val partWords = AdminSection.entries.associateWith { listOf(stringResource(it.title), stringResource(it.detail)) }
    val groups = adminHubMatches(query, hidden, groupWords = { groupNames.getValue(it) }, words = { partWords.getValue(it) })
    AdminScaffold(stringResource(Res.string.gwadmin_title), onBack, subtitle = subtitle, loading = report?.reading == true, onRefresh = onRefresh) {
        if (report != null) HubMachine(report, seed, onRefresh)
        LunaHermesFind(find, stringResource(Res.string.obsidian_workspace_find_admin))
        if (groups.isEmpty()) WorkspaceNothingFound(query)
        for ((group, parts) in groups) {
            LunaGroup(groupNames.getValue(group), flat = true) {
                for (part in parts) {
                    val (title, purpose) = partWords.getValue(part)
                    HubRow(part, title, purpose, report.takeIf { query.isBlank() }, onClick = { onOpen(part) })
                }
            }
        }
        if (query.isBlank()) AdminHint(stringResource(Res.string.gwadmin_hub_intro))
    }
}

@Composable
private fun HubRow(part: AdminSection, title: String, purpose: String, report: AdminReport?, onClick: () -> Unit) {
    val state = report?.line(part)
    val said = state?.parts?.map { it.text() }?.joinToString(", ")
    AdminRow(
        title,
        said ?: purpose,
        icon = part.icon,
        lineInk = Theme[colors][
            when (state?.mood) {
                HubMood.Waits -> eclipse
                HubMood.Failed -> danger
                HubMood.Quiet -> textSecondary
                null -> textTertiary
            },
        ],
        lineAwaited = report?.awaits(part) == true,
        onClick = onClick,
    )
}

/** How the machine is, in a sentence, and what it has left of memory, disk and processor, each a line of light. */
@Composable
private fun HubMachine(report: AdminReport, seed: String, onRetry: (() -> Unit)?) {
    val trouble = report.trouble
    val health = report.health
    val stats = report.stats
    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
        when {
            trouble != null -> {
                // Nothing answered, or something did and turned the question down.
                val words = if (trouble is ApiResult.Unavailable) Res.string.moon_admin_unreachable else Res.string.gwadmin_load_failed
                AdminStatement(stringResource(words), trouble.errorMessage, aside = { EclipsedMoon(72.dp) })
                if (onRetry != null) {
                    Button(
                        stringResource(Res.string.app_try_again), onClick = onRetry, modifier = Modifier.padding(horizontal = LunaHermesTextInset),
                        variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw,
                    )
                }
            }
            health == null -> AdminStatementLoading()
            else -> {
                val version = (health.displayVersion ?: health.version)?.let { stringResource(Res.string.moon_admin_hermes, it) }
                val short = !health.ok || listOf(stats?.memory, stats?.disk).any { (it?.share ?: 0f) > NEARLY_FULL }
                AdminStatement(
                    hubSentence(health, stats).text(),
                    listOfNotNull(version, stats?.system).joinToString(", "),
                    aside = { World(seed, size = 56.dp, mark = WorldMark(1f, if (short) PhaseTone.NeedsYou else PhaseTone.Lit)) },
                )
                if (stats != null) HubFacts(stats)
            }
        }
    }
}

/** At most three facts about the machine; one the host doesn't tell isn't there. */
@Composable
private fun HubFacts(stats: SystemStats) {
    Column(Modifier.padding(horizontal = LunaHermesTextInset), verticalArrangement = Arrangement.spacedBy(15.dp)) {
        stats.memory?.let { UsageMeter(stringResource(Res.string.gwadmin_memory), it) }
        stats.disk?.let { UsageMeter(stringResource(Res.string.gwadmin_disk), it) }
        LoadMeter(stats)
    }
}

/** [used][SystemStats.Usage.used] of [total][SystemStats.Usage.total] as an [AdminMeter]. */
@Composable
internal fun UsageMeter(name: String, usage: SystemStats.Usage) {
    val share = usage.share
    AdminMeter(name, stringResource(Res.string.moon_admin_of, bytesText(usage.used), bytesText(usage.total)), share, strained = (share ?: 0f) > NEARLY_FULL)
}

/** The load of the last minute over the processor's cores, or how busy it is where a host has no load to tell. */
@Composable
internal fun LoadMeter(stats: SystemStats) {
    val load = stats.loadAvg.firstOrNull()
    val cores = stats.cpuCount?.takeIf { it > 0 }
    val percent = stats.cpuPercent
    when {
        load != null && cores != null -> AdminMeter(
            stringResource(Res.string.moon_admin_load),
            pluralStringResource(Res.plurals.moon_admin_load_of, cores, oneDecimal(load), cores),
            (load / cores).toFloat(),
        )
        percent != null -> AdminMeter(stringResource(Res.string.gwadmin_cpu), "${percent.roundToInt()}%", (percent / 100).toFloat())
    }
}

/** 0.42 as "0.4". */
internal fun oneDecimal(value: Double): String = ((value * 10).roundToInt() / 10.0).toString()

/** Which of this area's pages is open over Settings; held here so Settings needs only a few lines for them. */
class GatewayAdminPages {
    var admin by mutableStateOf(false)
    var diagnostics by mutableStateOf(false)
    val open: Boolean get() = admin || diagnostics
}

/** Saved across rotation: only which page is open, never what was typed in it. */
@Composable
fun rememberGatewayAdminPages(): GatewayAdminPages = rememberSaveable(
    saver = androidx.compose.runtime.saveable.listSaver(
        save = { listOf(it.admin, it.diagnostics) },
        restore = { saved -> GatewayAdminPages().apply { admin = saved[0]; diagnostics = saved[1] } },
    ),
) { GatewayAdminPages() }

/** The rows Settings shows for this area: Gateway admin, and the diagnostics log. */
@Composable
fun GatewayAdminSettingsRows(pages: GatewayAdminPages) {
    NavRow(stringResource(Res.string.gwadmin_title), stringResource(Res.string.gwadmin_settings_detail), Glyphs.ServerCog, onClick = { pages.admin = true })
    Divider()
    NavRow(stringResource(Res.string.gwadmin_diagnostics), stringResource(Res.string.gwadmin_diagnostics_detail), Glyphs.Bug, onClick = { pages.diagnostics = true })
}

/** The pages themselves, drawn over Settings when open. */
@Composable
fun GatewayAdminOverlays(pages: GatewayAdminPages, gateway: SavedGateway, profile: String?, onOpenSession: ((String, String?) -> Unit)? = null) {
    if (pages.admin) GatewayAdminScreen(gateway, profile, onBack = { pages.admin = false }, onOpenSession = onOpenSession)
    if (pages.diagnostics) DiagnosticsPage(onBack = { pages.diagnostics = false })
}
