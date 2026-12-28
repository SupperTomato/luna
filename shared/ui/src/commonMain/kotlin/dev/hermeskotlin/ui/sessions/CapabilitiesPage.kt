package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.auth.BrowserSignIn
import dev.hermeskotlin.core.capabilities.McpServer
import dev.hermeskotlin.core.capabilities.Skill
import dev.hermeskotlin.core.capabilities.Toolset
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.skilltools.SkillContent
import dev.hermeskotlin.core.skilltools.SkillsExtrasApi
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.SegmentedControl
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.color
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.GraduationCap
import dev.hermeskotlin.designsystem.icons.Plug
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.Store
import dev.hermeskotlin.designsystem.icons.Wrench
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.PageFoot
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminAskSheet
import dev.hermeskotlin.ui.admin.AdminEntryOver
import dev.hermeskotlin.ui.admin.LunaHermesBar
import dev.hermeskotlin.ui.admin.LunaHermesLabel
import dev.hermeskotlin.ui.admin.LunaHermesLook
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaLinkRow
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.skilltools.McpReloadBanner
import dev.hermeskotlin.ui.skilltools.OpenSwitchRow
import dev.hermeskotlin.ui.skilltools.PageSentence
import dev.hermeskotlin.ui.skilltools.ServerPage
import dev.hermeskotlin.ui.skilltools.ServerSign
import dev.hermeskotlin.ui.skilltools.SkillPage
import dev.hermeskotlin.ui.skilltools.SkillToolsOverlays
import dev.hermeskotlin.ui.skilltools.SkillUpkeepStrip
import dev.hermeskotlin.ui.skilltools.mark
import dev.hermeskotlin.ui.skilltools.partName
import dev.hermeskotlin.ui.skilltools.rememberSkillToolsPages
import dev.hermeskotlin.ui.skilltools.serverLine
import dev.hermeskotlin.ui.skilltools.serverNews
import dev.hermeskotlin.ui.skilltools.serverSign
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.mp.KoinPlatform

/**
 * Skills and tools: what the agent can use in new chats, which is the profile's skills, its toolsets and its MCP servers,
 * each with a switch and a page of its own. Changes are saved to the profile's config as they are made and apply from the
 * next chat.
 */
@Composable
internal fun CapabilitiesPage(
    gateway: SavedGateway,
    profile: String?,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
    /** The profile's display name, e.g. a bot's label; the hub and the uninstall sheet name it instead of [profile]. */
    profileLabel: String? = null,
    title: String = stringResource(Res.string.luna_shell_dest_skills_tools),
    /** The line under the title, e.g. on when changes take effect. */
    note: String? = null,
    viewModel: CapabilitiesViewModel = koinViewModel(),
    hubViewModel: SkillsHubViewModel = koinViewModel(key = "skills-hub-${profile ?: "default"}"),
    /** Opens the Skills Hub where the page's host keeps it (Luna's Yours / Skills Hub switch); null opens it over this page. */
    onBrowseHub: (() -> Unit)? = null,
) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val hub = hubViewModel.state.collectAsStateWithLifecycle().value
    var hubOpen by remember { mutableStateOf(false) }
    var uninstalling by remember { mutableStateOf<Skill?>(null) }
    val pages = rememberSkillToolsPages()
    LaunchedEffect(gateway, profile) { viewModel.bind(gateway, profile) }
    // Consume before the callback: the route changes on it, and the view model outlives the screen,
    // so a stale flag must not bounce the next mount after a fresh sign-in.
    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) {
            viewModel.consumeSessionExpired()
            onSessionExpired()
        }
    }
    LaunchedEffect(state.message) {
        if (state.message != null) {
            delay(4_000)
            viewModel.dismissMessage()
        }
    }
    // The hub's own state is watched here too: an uninstall runs from this page, with the hub page closed.
    LaunchedEffect(hubViewModel, profile, gateway) {
        hubViewModel.onSkillsChanged = viewModel::refresh
        hubViewModel.bind(gateway, profile)
    }
    LaunchedEffect(hub.sessionExpired, hubOpen) {
        if (hub.sessionExpired && !hubOpen) {
            hubViewModel.consumeSessionExpired()
            onSessionExpired()
        }
    }
    LaunchedEffect(hub.message) {
        if (hub.message != null) {
            delay(6_000)
            hubViewModel.dismissMessage()
        }
    }
    // Previews and Koin-less tests draw this page too: signing in does nothing there, and a skill's page ends before its text.
    val browser = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<BrowserSignIn>() }.getOrNull() }
    val connection = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<GatewayConnection>() }.getOrNull() }
    val texts = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<SkillsExtrasApi>() }.getOrNull() }
    val handler = LocalUriHandler.current
    val browseHub by rememberUpdatedState(onBrowseHub)
    val actions = remember(viewModel, gateway, profile, handler, connection, browser) {
        object : CapabilitiesActions by viewModel {
            override fun signIn(server: McpServer) {
                if (browser == null || connection == null) return
                viewModel.signIn(server, connection.state) { client, owner ->
                    browser.signInMcp(client, owner, server.name, handler::openUri)
                }
            }
            override fun openHub() {
                val open = browseHub
                if (open != null) open() else hubOpen = true
            }
            override fun uninstallSkill(skill: Skill) { uninstalling = skill }
        }
    }
    CapabilitiesView(
        state,
        viewModel.skillQuery,
        actions,
        hubOpen = hubOpen,
        onBack = onBack,
        title = title,
        note = note,
        hubMessage = hub.message.takeIf { !hubOpen },
        removing = hub.running,
        onDismissHubMessage = hubViewModel::dismissMessage,
        skillsTop = { SkillUpkeepStrip(gateway, profile, pages, onSkillsChanged = viewModel::refresh) },
        mcpTop = { McpReloadBanner(gateway, profile, refreshKey = state.servers) },
        onToolsetSetup = { pages.toolset = it },
        onMoreSkills = { pages.more = true },
        readSkill = if (texts == null) null else ({ name ->
            texts.content(gateway.gatewayUrl, profile, name).also { if (it == ApiResult.SessionExpired) onSessionExpired() }
        }),
    )
    SkillToolsOverlays(pages, gateway, profile, state.toolsets.items, actions, onSkillsChanged = viewModel::refresh, onToolsetsChanged = viewModel::refresh)
    AdminAskSheet(uninstallAsk(uninstalling, profileLabel ?: profile) { hubViewModel.uninstall(it.name) }, onDismiss = { uninstalling = null }) { asked ->
        uninstalling = null
        asked.run()
    }
    // The skills search stays composed under the hub; it must not keep the keyboard and the typing.
    val focus = LocalFocusManager.current
    LaunchedEffect(hubOpen) { if (hubOpen) focus.clearFocus() }
    if (hubOpen) {
        PlatformBackHandler(enabled = true) { hubOpen = false }
        // The list beneath is hidden, not covered, so the hub sits on the same backdrop as any page.
        // This consumes taps, so one on a gap in the hub page doesn't reach that list.
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
            SkillsHubPage(gateway, profile, profileLabel, onBack = { hubOpen = false }, onSessionExpired = onSessionExpired, viewModel = hubViewModel)
        }
    }
}

/** What is asked before a skill the hub installed is removed from the profile it is in. */
@Composable
private fun uninstallAsk(skill: Skill?, profile: String?, uninstall: (Skill) -> Unit): AdminAsk? {
    if (skill == null) return null
    return AdminAsk(
        skill.name,
        if (profile != null) stringResource(Res.string.sessions_uninstall_skill_detail, skill.name, profile) else stringResource(Res.string.sessions_uninstall_skill_main_detail, skill.name),
        stringResource(Res.string.sessions_uninstall),
        destructive = true,
    ) { uninstall(skill) }
}

/** What the Capabilities page can ask for; [CapabilitiesViewModel] does it all, previews nothing. */
interface CapabilitiesActions {
    fun selectTab(tab: CapabilityTab)
    fun refresh()
    fun setSkillEnabled(skill: Skill, enabled: Boolean)

    /** Locks a skill against the agent's own edits, or unlocks it. */
    fun setSkillLocked(skill: Skill, locked: Boolean) {}
    fun setToolsetEnabled(toolset: Toolset, enabled: Boolean)
    fun setServerEnabled(server: McpServer, enabled: Boolean)
    fun signIn(server: McpServer) {}
    fun testServer(server: McpServer)
    fun dismissMessage()

    /** Opens the skills hub page. */
    fun openHub() {}

    /** Asks to remove a skill the hub installed. */
    fun uninstallSkill(skill: Skill) {}
}

/** The page's layout, apart from its view model, so previews can draw it from sample data. A skill's and a server's own pages open in the list's place. */
@Composable
internal fun CapabilitiesView(
    state: CapabilitiesUiState,
    skillQuery: TextFieldState,
    actions: CapabilitiesActions,
    onBack: () -> Unit,
    title: String = stringResource(Res.string.luna_shell_dest_skills_tools),
    note: String? = null,
    /** A message from the hub, e.g. after an uninstall, shown with the page's own. */
    hubMessage: Said? = null,
    onDismissHubMessage: () -> Unit = {},
    /** Names of hub skills being removed; their pages show progress and can't be asked again. */
    removing: Set<String> = emptySet(),
    /** The hub page is drawn over this one: hide the list (kept, so it keeps its scroll) and keep screen readers off it. */
    hubOpen: Boolean = false,
    /** Drawn over the skills while none is searched for (the curator). */
    skillsTop: (@Composable () -> Unit)? = null,
    /** Drawn over the MCP servers (the reload banner). */
    mcpTop: (@Composable () -> Unit)? = null,
    /** Opens a toolset's page; null leaves the toolsets with their switches alone. */
    onToolsetSetup: ((Toolset) -> Unit)? = null,
    /** Opens the ways to more skills; null goes to the hub, the first of them. */
    onMoreSkills: (() -> Unit)? = null,
    /** Reads a skill's own text for its page; null leaves it out. */
    readSkill: (suspend (String) -> ApiResult<SkillContent>)? = null,
) {
    // Whose page is open, by its name: how the thing stands is the list's to say, also after a switch is turned on its page.
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val skill = if (state.tab == CapabilityTab.Skills) state.skills.items?.firstOrNull { it.name == open } else null
    val server = if (state.tab == CapabilityTab.Mcp) state.servers.items?.firstOrNull { it.name == open } else null
    // It was uninstalled, or the list is another profile's.
    val gone = open != null && skill == null && server == null
    LaunchedEffect(gone) { if (gone) open = null }
    val close = { open = null }
    // The shared rows (a switch, the reload banner) take their Luna look here.
    LunaHermesLook {
        Column(Modifier.fillMaxSize().then(if (hubOpen) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AdminEntryOver(skill, close, entry = { SkillPage(it, actions, close, removing = it.name in removing, read = readSkill) }) {
                    AdminEntryOver(server, close, entry = { ServerPage(it, state.tests, state.signingIn, actions, close) }) {
                        Column(Modifier.fillMaxSize()) {
                            LunaHermesBar(title, onBack = onBack, subtitle = headLine(state, note)) {
                                if (state.tab == CapabilityTab.Skills) {
                                    IconButton(Glyphs.Plus, contentDescription = stringResource(Res.string.moon_skills_add), onClick = onMoreSkills ?: actions::openHub)
                                }
                            }
                            val tabNames = CapabilityTab.entries.associateWith { stringResource(it.label) }
                            SegmentedControl(
                                options = CapabilityTab.entries,
                                selected = state.tab,
                                onSelect = actions::selectTab,
                                optionLabel = { tabNames.getValue(it) },
                                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                            )
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                // A list for each tab, so that each keeps its own place.
                                key(state.tab) {
                                    when (state.tab) {
                                        CapabilityTab.Skills -> SkillsTab(state, skillQuery, actions, skillsTop, onOpen = { open = it.name })
                                        CapabilityTab.Tools -> ToolsTab(state, actions, onToolsetSetup)
                                        CapabilityTab.Mcp -> ServersTab(state, actions, mcpTop, onOpen = { open = it.name })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            state.message?.let { MessageBanner(it.text(), onDismiss = actions::dismissMessage, modifier = Modifier.padding(bottom = PageFoot)) }
            hubMessage?.let { MessageBanner(it.text(), onDismiss = onDismissHubMessage, modifier = Modifier.padding(bottom = PageFoot)) }
        }
    }
}

/** How many of the open tab's are on, once they're loaded, then what the page is about or when a change takes hold. */
@Composable
private fun headLine(state: CapabilitiesUiState, note: String?): String {
    val count = when (state.tab) {
        CapabilityTab.Skills -> state.skills.items?.takeIf { it.isNotEmpty() }?.let { all -> pluralStringResource(Res.plurals.moon_skills_on_of, all.size, all.count { it.enabled }, all.size) }
        CapabilityTab.Tools -> state.toolsets.items?.takeIf { it.isNotEmpty() }?.let { all -> pluralStringResource(Res.plurals.moon_skills_toolsets_on_of, all.size, all.count { it.enabled }, all.size) }
        CapabilityTab.Mcp -> state.servers.items?.takeIf { it.isNotEmpty() }?.let { all -> pluralStringResource(Res.plurals.moon_skills_servers_on_of, all.size, all.count { it.enabled }, all.size) }
    }
    val about = note ?: stringResource(if (count == null) Res.string.sessions_capabilities_detail else Res.string.sessions_changes_next_chat)
    return listOfNotNull(count, about).joinToString("\n")
}

/** The skills in their named parts, with a field that narrows them, and last the way to the hub. */
@Composable
private fun SkillsTab(state: CapabilitiesUiState, skillQuery: TextFieldState, actions: CapabilitiesActions, top: (@Composable () -> Unit)?, onOpen: (Skill) -> Unit) {
    val query = skillQuery.text.toString().trim()
    val all = state.skills.items
    val groups = remember(all, query) { skillGroups(all.orEmpty(), query) }
    TabList(
        state.skills,
        empty = {
            EmptyState(Glyphs.GraduationCap, stringResource(Res.string.moon_skills_none), stringResource(Res.string.moon_skills_none_line)) {
                Button(stringResource(Res.string.sessions_hub_title), onClick = actions::openHub, leadingIcon = Glyphs.Store)
            }
        },
        onRetry = actions::refresh,
    ) { skills ->
        item(key = "search") {
            TextField(
                state = skillQuery,
                placeholder = pluralStringResource(Res.plurals.sessions_search_skills, skills.size, skills.size),
                leadingIcon = Glyphs.Search,
                clearable = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
        if (query.isEmpty() && top != null) item(key = "top") { top() }
        if (groups.isEmpty()) item(key = "none") { PageSentence(stringResource(Res.string.sessions_no_skills_match, query), Modifier.padding(top = 26.dp)) }
        groups.forEach { (key, inGroup) ->
            item(key = "c-$key") {
                // Uncategorised skills group under "other", which is said in the user's language; a category is the skill's own.
                val name = partName(if (key == OTHER_CATEGORY) stringResource(Res.string.sessions_skills_other) else key)
                LunaHermesLabel(name, Modifier.padding(top = 26.dp), count = inGroup.size)
            }
            itemsIndexed(inGroup, key = { i, skill -> "s-$key-$i-${skill.name}" }) { _, skill ->
                OpenSwitchRow(
                    skill.name, skill.description.trim(), skill.enabled, onCheckedChange = { actions.setSkillEnabled(skill, it) }, onOpen = { onOpen(skill) },
                    // What was searched for may be in the words that one line would cut.
                    lines = if (query.isNotEmpty()) 3 else if (isDesktop) 1 else 2, found = query,
                )
            }
        }
        item(key = "hub") {
            LunaLinkRow(stringResource(Res.string.sessions_hub_title), stringResource(Res.string.moon_skills_hub_line), Glyphs.Store, onClick = actions::openHub, modifier = Modifier.padding(top = 26.dp))
        }
    }
}

/** The toolsets, those that wait for their setup before those that are ready. */
@Composable
private fun ToolsTab(state: CapabilitiesUiState, actions: CapabilitiesActions, onOpen: ((Toolset) -> Unit)?) {
    TabList(
        state.toolsets,
        empty = { EmptyState(Glyphs.Wrench, stringResource(Res.string.sessions_no_toolsets), "") },
        onRetry = actions::refresh,
    ) { toolsets ->
        val (ready, waiting) = toolsets.partition { it.configured }
        for (part in listOf(waiting, ready)) {
            if (part.isEmpty()) continue
            val waits = part === waiting
            val id = if (waits) "waiting" else "ready"
            // With nothing to set up the list is one, and needs no name.
            if (waiting.isNotEmpty()) item(key = id) {
                LunaHermesLabel(stringResource(if (waits) Res.string.moon_skills_waiting else Res.string.moon_skills_ready), Modifier.padding(top = if (waits) 14.dp else 26.dp), count = part.size)
            }
            itemsIndexed(part, key = { i, toolset -> "$id-$i-${toolset.name}" }) { _, toolset ->
                val line = toolset.description.trim()
                if (onOpen != null) {
                    OpenSwitchRow(toolset.label, line, toolset.enabled, onCheckedChange = { actions.setToolsetEnabled(toolset, it) }, onOpen = { onOpen(toolset) })
                } else {
                    SwitchRow(toolset.label, line.ifEmpty { null }, toolset.enabled, { actions.setToolsetEnabled(toolset, it) })
                }
            }
        }
    }
}

/** The MCP servers, each with its world and how it stands in words. */
@Composable
private fun ServersTab(state: CapabilitiesUiState, actions: CapabilitiesActions, top: (@Composable () -> Unit)?, onOpen: (McpServer) -> Unit) {
    TabList(
        state.servers,
        empty = { EmptyState(Glyphs.Plug, stringResource(Res.string.moon_skills_no_servers), stringResource(Res.string.moon_skills_no_servers_line)) },
        onRetry = actions::refresh,
    ) { servers ->
        if (top != null) item(key = "top") { top() }
        itemsIndexed(servers, key = { i, server -> "m-$i-${server.name}" }) { _, server ->
            val sign = serverSign(server, state.tests, state.signingIn)
            OpenSwitchRow(
                server.name, serverLine(server, serverNews(sign, state.tests[server.name])), server.enabled,
                // A plugin's server is the plugin's to switch.
                onCheckedChange = { on: Boolean -> actions.setServerEnabled(server, on) }.takeIf { server.plugin == null },
                onOpen = { onOpen(server) }, seed = server.name, state = sign.mark(), lines = 2,
                lineInk = when (sign) {
                    ServerSign.Failed -> Theme[colors][danger]
                    ServerSign.SigningIn -> PhaseTone.NeedsYou.color()
                    ServerSign.Connecting, ServerSign.On, ServerSign.Off -> Theme[colors][textTertiary]
                },
                lockedNote = server.plugin?.let { stringResource(Res.string.sessions_mcp_set_by_plugin, it) }.orEmpty(),
            )
        }
    }
}

/**
 * Skills matching [query] (over name, description and category), grouped by category with
 * uncategorised ones last as "other". Categories are compared ignoring case, so "Research" and
 * "research" are one group.
 */
internal fun skillGroups(skills: List<Skill>, query: String): Map<String, List<Skill>> =
    skills
        .filter { query.isEmpty() || listOfNotNull(it.name, it.description, it.category).any { f -> f.contains(query, ignoreCase = true) } }
        .groupBy { it.category?.trim()?.lowercase()?.takeIf(String::isNotEmpty) ?: OTHER_CATEGORY }
        .toSortedMap(compareBy<String> { it == OTHER_CATEGORY }.thenBy { it })

/** The group uncategorised skills go in, last. */
internal const val OTHER_CATEGORY = "other"

/** A tab's loading, error and [empty] states around its list. */
@Composable
private fun <T> TabList(loadable: Loadable<T>, empty: @Composable () -> Unit, onRetry: () -> Unit, content: LazyListScope.(List<T>) -> Unit) {
    val items = loadable.items
    when {
        items == null && loadable.error != null -> EmptyState(Glyphs.CloudOff, stringResource(Res.string.sessions_couldnt_load), loadable.error, error = true) {
            Button(stringResource(Res.string.sessions_try_again), onClick = onRetry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
        }
        items == null -> ListSkeleton()
        items.isEmpty() -> empty()
        // 4dp on top leaves room for a focused search field's ring, which the list would clip.
        else -> {
            val list = rememberLazyListState()
            ScrollbarBox(list, Modifier.fillMaxSize(), bottomInset = PageFoot) {
                LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = PageFoot)) {
                    content(items)
                }
            }
        }
    }
}
