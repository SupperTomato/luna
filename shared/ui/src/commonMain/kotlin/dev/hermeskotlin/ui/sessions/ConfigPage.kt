package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.config.ConfigCatalog
import dev.hermeskotlin.core.config.ConfigControl
import dev.hermeskotlin.core.config.ConfigEntry
import dev.hermeskotlin.core.config.ConfigSchema
import dev.hermeskotlin.core.config.ConfigSection
import dev.hermeskotlin.core.config.ConfigSummary
import dev.hermeskotlin.core.config.editText
import dev.hermeskotlin.core.config.parseConfigInput
import dev.hermeskotlin.core.config.summary
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.Box as BoxIcon
import dev.hermeskotlin.designsystem.icons.Brain
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.FileCode
import dev.hermeskotlin.designsystem.icons.FolderCode
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListTree
import dev.hermeskotlin.designsystem.icons.MessageCircle
import dev.hermeskotlin.designsystem.icons.PenLine
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.ShieldCheck
import dev.hermeskotlin.designsystem.icons.Undo2
import dev.hermeskotlin.designsystem.icons.Wrench
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PageFoot
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.admin.AdminRow
import dev.hermeskotlin.ui.admin.AdminSheet
import dev.hermeskotlin.ui.admin.AdminSheetKey
import dev.hermeskotlin.ui.admin.AdminSheetWords
import dev.hermeskotlin.ui.admin.LunaHermesBar
import dev.hermeskotlin.ui.admin.LunaHermesCard
import dev.hermeskotlin.ui.admin.LunaHermesDivider
import dev.hermeskotlin.ui.admin.LunaHermesLabel
import dev.hermeskotlin.ui.admin.tabular
import dev.hermeskotlin.ui.arrowFocus
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.looksLikeSecretName
import dev.hermeskotlin.ui.memorybots.ApplyToBotsBar
import dev.hermeskotlin.ui.rememberSensitiveCopy
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaCaption
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.groupNameStyle
import dev.hermeskotlin.ui.settings.lunaMarked
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.skilltools.PageRowLeast
import dev.hermeskotlin.ui.skilltools.PageSentence
import dev.hermeskotlin.ui.workspace.WordKey
import dev.hermeskotlin.ui.workspace.rowPress
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Config: Hermes's own settings for the profile. It starts with a search over every field the gateway knows, then the
 * parts they fall in, each a page with one setting to a row, and last the whole config.yaml for anything else. A change
 * is saved as it is made, and can be taken back while the page is open.
 */
@Composable
internal fun ConfigPage(
    gateway: SavedGateway,
    profile: String?,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
    title: String = stringResource(Res.string.sessions_nav_config),
    /** A line under the title, e.g. whose settings these are. */
    note: String? = null,
    /** False while the sidebar holding it is closed, so Back is the chat's. */
    visible: Boolean = true,
    viewModel: ConfigViewModel = koinViewModel(),
) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    LaunchedEffect(gateway, profile) { viewModel.bind(gateway, profile) }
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
    // Back steps out of a part or the file before it leaves the page.
    PlatformBackHandler(enabled = visible && state.view != ConfigPlace.Overview) { viewModel.back() }
    val changes = remember(gateway.url, profile) { ConfigChanges() }
    // What Hermes itself finds wrong in the config shows on the page's front (GatewayEvents3ConfigIssues.kt).
    val gevTarget = remember(gateway.url, profile) { gevConfigTarget(gateway.url, profile) }
    CompositionLocalProvider(LocalGevConfigTarget provides gevTarget) {
        Box(Modifier.fillMaxSize()) {
            ConfigView(state, viewModel.query, viewModel.yaml, viewModel, onBack = onBack, title = title, note = note, changes = changes)
            // A bot's setting just saved, offered to its other bots (memorybots/ApplyToBots.kt).
            if (profile != null) ApplyToBotsBar(gateway.gatewayUrl, profile, state.lastSaved, viewModel::clearLastSaved, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** What the Config page can ask for; [ConfigViewModel] does it all, previews nothing. */
interface ConfigActions {
    fun refresh()
    fun open(view: ConfigPlace)
    fun back(): Boolean
    fun set(entry: ConfigEntry, value: JsonElement)
    fun confirmChange()
    fun cancelChange()
    fun saveYaml()
    fun discardYaml()
    fun keepEditing()
    fun dismissMessage()
}

/** The Config page's layout, apart from its view model, so previews can draw it from sample data. */
@Composable
internal fun ConfigView(
    state: ConfigUiState,
    query: TextFieldState,
    yaml: TextFieldState,
    actions: ConfigActions,
    onBack: () -> Unit,
    title: String = stringResource(Res.string.sessions_nav_config),
    note: String? = null,
    /** What the settings changed here were before, for as long as the page is open. */
    changes: ConfigChanges = remember { ConfigChanges() },
) {
    // The setting whose picker or editor is open, and the one whose menu is, on the desktop.
    var picking by remember { mutableStateOf<ConfigEntry?>(null) }
    var editing by remember { mutableStateOf<ConfigEntry?>(null) }
    var menu by remember { mutableStateOf<ConfigEntry?>(null) }
    // Every change goes through here, so that none is made without knowing what it can be put back to.
    val set: (ConfigEntry, JsonElement) -> Unit = { entry, value ->
        changes.note(entry)
        actions.set(entry, value)
    }
    val host = SettingHost(
        state.saving, changes, set,
        open = { entry ->
            when (entry.control) {
                ConfigControl.Toggle -> set(entry, JsonPrimitive(!entry.isOn))
                is ConfigControl.Choice -> picking = entry
                else -> editing = entry
            }
        },
        menu = { menu = it },
    )
    // The desktop's two panes keep their pick here, so a trip to config.yaml comes back to it.
    val pane = remember { PaneState((state.view as? ConfigPlace.Section)?.section, state.view == ConfigPlace.AllSettings) }
    // So do the pages of one pane with how far they were read.
    val places = rememberSaveableStateHolder()
    val entryBounds = remember { mutableMapOf<String, Rect>() }
    val schema = state.schema
    val values = state.values
    CompositionLocalProvider(LocalEntryBounds provides entryBounds) {
        if (state.view == ConfigPlace.Yaml) {
            Box(Modifier.fillMaxSize()) {
                ConfigYamlPage(state.yaml, yaml, onBack = { actions.back() }, onSave = actions::saveYaml, onRetry = { actions.open(ConfigPlace.Yaml) })
                // Over the key at the page's end, which is off once the file is saved.
                state.message?.let { MessageBanner(it.text(), onDismiss = actions::dismissMessage, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)) }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    // A desktop window wide enough lays the parts beside their settings, as desktop settings windows do,
                    // instead of opening each part as a page of its own.
                    if (isDesktop && maxWidth >= TWO_PANE_WIDTH && schema != null && values != null) {
                        TwoPanes(state.view, pane, schema, values, query, actions, host, title = title, note = note, onBack = onBack)
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            val view = state.view
                            when (view) {
                                is ConfigPlace.Section -> LunaHermesBar(sectionLabel(view.section), onBack = { actions.back() }, subtitle = sectionNote(view.section), large = false)
                                ConfigPlace.AllSettings -> LunaHermesBar(stringResource(Res.string.sessions_config_all), onBack = { actions.back() }, subtitle = stringResource(Res.string.sessions_config_all_detail), large = false)
                                else -> ConfigHead(title, note, onBack, onFile = { actions.open(ConfigPlace.Yaml) })
                            }
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                when {
                                    schema == null || values == null -> {
                                        val error = state.error
                                        if (error == null) {
                                            ListSkeleton()
                                        } else {
                                            EmptyState(Glyphs.CloudOff, stringResource(Res.string.sessions_couldnt_load), error, error = true) {
                                                Button(stringResource(Res.string.sessions_try_again), onClick = actions::refresh, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
                                            }
                                        }
                                    }
                                    view is ConfigPlace.Section -> PartSettings(view.section, schema, values, host)
                                    view == ConfigPlace.AllSettings -> places.SaveableStateProvider("all") { Contents(schema, values, host) { actions.open(ConfigPlace.Section(it)) } }
                                    else -> places.SaveableStateProvider("front") { Front(schema, values, query, host, onOpen = actions::open) }
                                }
                            }
                        }
                    }
                }
                state.message?.let { MessageBanner(it.text(), onDismiss = actions::dismissMessage, modifier = Modifier.padding(bottom = PageFoot)) }
            }
        }
        ChoiceSheet(
            picking, onDismiss = { picking = null },
            onPick = { entry, value ->
                picking = null
                set(entry, (entry.control as? ConfigControl.Choice)?.valueOf(value) ?: JsonPrimitive(value))
            },
            onOther = { entry ->
                picking = null
                editing = entry
            },
        )
    }
    EditorSheet(editing, onDismiss = { editing = null }) { entry, value ->
        editing = null
        set(entry, value)
    }
    if (isDesktop) SettingMenu(menu, host, onDismiss = { menu = null })
    ConfigQuestion(
        state.confirmDiscard, stringResource(Res.string.sessions_discard_title), stringResource(Res.string.sessions_config_discard_detail),
        yes = stringResource(Res.string.sessions_discard), no = stringResource(Res.string.sessions_keep_editing), danger = true,
        onYes = actions::discardYaml, onNo = actions::keepEditing,
    )
    ConfigQuestion(
        state.confirm != null, stringResource(Res.string.sessions_config_all_off_title), stringResource(Res.string.sessions_config_all_off_detail),
        yes = stringResource(Res.string.sessions_turn_off), no = stringResource(Res.string.common_cancel), danger = true,
        onYes = actions::confirmChange, onNo = actions::cancelChange,
    )
}

/** What a setting's row has from the page it is on, and what it asks of it. */
private class SettingHost(
    /** Keys with a save in flight. */
    val saving: Set<String>,
    val changes: ConfigChanges,
    val set: (ConfigEntry, JsonElement) -> Unit,
    /** Turns a switch, and opens what any other setting is changed in. */
    val open: (ConfigEntry) -> Unit,
    /** Opens the desktop's right-click menu. */
    val menu: (ConfigEntry) -> Unit,
)

/** One of Hermes's own sections, with the settings this gateway has of it. */
private class Part(val section: ConfigSection, val keys: List<String>)

@Composable
private fun rememberParts(schema: ConfigSchema, values: JsonObject): List<Part> = remember(schema, values) {
    ConfigCatalog.sections.map { section -> Part(section, ConfigCatalog.entries(section, schema, values).map { it.key }) }.filter { it.keys.isNotEmpty() }
}

/** The settings [typed] finds, over every field there is, by their names in the app's language too. */
@Composable
private fun rememberFound(typed: String, schema: ConfigSchema, values: JsonObject): List<ConfigEntry> {
    val shown = shownLabels()
    return remember(typed, schema, values, shown) { ConfigCatalog.search(typed, schema, values, shown) }
}

/** The head of the page as a whole: whose settings these are, and the way to the file. */
@Composable
private fun ConfigHead(title: String, note: String?, onBack: () -> Unit, onFile: () -> Unit) =
    LunaHermesBar(title, onBack = onBack, subtitle = note ?: stringResource(Res.string.sessions_config_detail)) {
        IconButton(Glyphs.FileCode, contentDescription = stringResource(Res.string.sessions_config_edit_yaml), onClick = onFile)
    }

/** The page's front: a search over everything, then the parts, each with what one finds in it or how much of it was changed, and last the ways to the rest. */
@Composable
private fun Front(schema: ConfigSchema, values: JsonObject, query: TextFieldState, host: SettingHost, onOpen: (ConfigPlace) -> Unit) {
    val typed = query.text.toString()
    val found = rememberFound(typed, schema, values)
    val parts = rememberParts(schema, values)
    val changed = host.changes.changed(schema, values)
    val issues = rememberGevConfigIssues()
    PageList {
        item(key = "search") { SettingSearch(query, schema.fields.size, Modifier.padding(bottom = 10.dp)) }
        if (typed.isNotBlank()) {
            foundSettings(typed, found, host)
        } else {
            if (issues.isNotEmpty()) {
                item(key = "issues") { GevConfigIssuesPane(issues, onEdit = { onOpen(ConfigPlace.Yaml) }, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)) }
            }
            items(parts, key = { it.section.id }) { part ->
                val own = part.keys.count { it in changed }
                AdminRow(
                    sectionLabel(part.section),
                    if (own > 0) pluralStringResource(Res.plurals.moon_skills_config_changed, own, own) else sectionLine(part.section),
                    icon = sectionIcon(part.section.id),
                    end = if (own > 0) { { PhaseMark(1f) } } else null,
                    onClick = { onOpen(ConfigPlace.Section(part.section)) },
                )
            }
            item(key = "more") { LunaHermesLabel(stringResource(Res.string.luna_hermes_config_more), Modifier.padding(top = 26.dp)) }
            item(key = "all") {
                AdminRow(stringResource(Res.string.sessions_config_all), stringResource(Res.string.sessions_config_all_row_detail), icon = Glyphs.ListTree, onClick = { onOpen(ConfigPlace.AllSettings) })
            }
            item(key = "file") {
                AdminRow(stringResource(Res.string.sessions_config_edit_yaml), stringResource(Res.string.sessions_config_yaml_row_detail), icon = Glyphs.FileCode, onClick = { onOpen(ConfigPlace.Yaml) })
            }
        }
    }
}

/** Narrows all of the [count] settings to those that have what is typed in them. */
@Composable
private fun SettingSearch(query: TextFieldState, count: Int, modifier: Modifier = Modifier) = TextField(
    state = query,
    modifier = modifier,
    placeholder = pluralStringResource(Res.plurals.sessions_config_search, count, count),
    leadingIcon = Glyphs.Search,
    clearable = true,
    autofocus = true,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
)

/** What a search [found] for [typed]: how many settings, then the first of them, with what was looked for marked in their names. */
private fun LazyListScope.foundSettings(typed: String, found: List<ConfigEntry>, host: SettingHost) {
    if (found.isEmpty()) {
        item(key = "none") { PageSentence(stringResource(Res.string.sessions_config_no_match, typed.trim()), Modifier.padding(top = 22.dp)) }
        return
    }
    val shown = found.take(SEARCH_LIMIT)
    item(key = "count") {
        Text(
            if (found.size > shown.size) stringResource(Res.string.sessions_config_first_of, shown.size, found.size) else pluralStringResource(Res.plurals.sessions_config_settings, found.size, found.size),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
            modifier = Modifier.padding(start = LunaRowInset, end = LunaRowInset, top = 6.dp, bottom = 12.dp),
        )
    }
    item(key = "found") { SettingsPane(shown, host, typed) }
    if (found.size > shown.size) item(key = "narrow") { ListNotice(stringResource(Res.string.sessions_config_type_more)) }
}

/** A part's settings, on one pane for each name they share. A pane is a list item of its own, as a category can hold a hundred of them. */
@Composable
private fun PartSettings(section: ConfigSection, schema: ConfigSchema, values: JsonObject, host: SettingHost, head: (@Composable () -> Unit)? = null) {
    val groups = remember(section, schema, values) { namedGroups(ConfigCatalog.entries(section, schema, values), section.category) }
    PageList {
        if (head != null) item(key = "head") { head() }
        if (groups.isEmpty()) item(key = "none") { PageSentence(stringResource(Res.string.sessions_config_none_here), Modifier.padding(top = 14.dp)) }
        groups.forEachIndexed { i, (name, entries) ->
            if (name != null) item(key = "name-$name") { LunaHermesLabel(name, Modifier.padding(top = if (i == 0) 8.dp else 28.dp)) }
            item(key = "pane-$name") { SettingsPane(entries, host) }
        }
    }
}

/** Every category the gateway sorts its fields into, as a book lists its contents: the name, and at the other margin how many it holds. */
@Composable
private fun Contents(schema: ConfigSchema, values: JsonObject, host: SettingHost, head: (@Composable () -> Unit)? = null, onOpen: (ConfigSection) -> Unit) {
    val categories = remember(schema) {
        ConfigCatalog.categories(schema).map { section -> Part(section, schema.fields.filterValues { it.category == section.category }.keys.toList()) }
    }
    val changed = host.changes.changed(schema, values)
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    PageList {
        if (head != null) item(key = "head") { head() }
        items(categories, key = { it.section.id }) { category ->
            val count = category.keys.size
            val spoken = pluralStringResource(Res.plurals.sessions_config_settings, count, count)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .handCursor()
                    .clickable(interactionSource = null, indication = rowPress(shape), role = Role.Button, onClick = { onOpen(category.section) })
                    .heightIn(min = MinTouchTarget)
                    .padding(horizontal = LunaRowInset, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(sectionLabel(category.section), style = lunaRowWords, color = Theme[colors][text], modifier = Modifier.weight(1f))
                if (category.keys.any { it in changed }) ChangedMark()
                Text("$count", style = Theme[typography][bodySmall].tabular(), color = Theme[colors][textTertiary], modifier = Modifier.clearAndSetSemantics { contentDescription = spoken })
            }
        }
    }
}

/**
 * The desktop's Config in a wide window: the search and the names of the parts down the left, and beside them the one
 * picked there, or what the search found, as a desktop settings window lays itself out. The pick is the panes' own, so
 * Escape leaves the page rather than stepping back through the parts.
 */
@Composable
private fun TwoPanes(
    view: ConfigPlace,
    pane: PaneState,
    schema: ConfigSchema,
    values: JsonObject,
    query: TextFieldState,
    actions: ConfigActions,
    host: SettingHost,
    title: String,
    note: String?,
    onBack: () -> Unit,
) {
    val parts = rememberParts(schema, values)
    // A part opened as a page before the window grew is the panes' pick now: the page steps back to its front, so its
    // Back handler doesn't take an Escape that should leave the page.
    when (view) {
        is ConfigPlace.Section -> if (view.section.category != null) {
            if (!pane.allSettings) pane.allSettings = true
            if (pane.category != view.section) pane.category = view.section
        } else if (pane.picked != view.section || pane.allSettings) {
            pane.picked = view.section
            pane.allSettings = false
        }
        ConfigPlace.AllSettings -> if (!pane.allSettings || pane.category != null) {
            pane.allSettings = true
            pane.category = null
        }
        else -> Unit
    }
    if (pane.picked == null) pane.picked = parts.firstOrNull()?.section
    LaunchedEffect(view) {
        if (view is ConfigPlace.Section || view == ConfigPlace.AllSettings) actions.back()
    }
    val typed = query.text.toString()
    val changed = host.changes.changed(schema, values)
    val issues = rememberGevConfigIssues()
    val toFile = { actions.open(ConfigPlace.Yaml) }
    val allName = stringResource(Res.string.sessions_config_all)
    Column(Modifier.fillMaxSize()) {
        ConfigHead(title, note, onBack, onFile = toFile)
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.width(PANE_LIST_WIDTH).fillMaxHeight().padding(start = PageCardSide, top = 4.dp)) {
                SettingSearch(query, schema.fields.size, Modifier.padding(bottom = 12.dp))
                Column(Modifier.weight(1f).verticalScrollWithBar().arrowFocus().padding(bottom = PageFoot), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    parts.forEach { part ->
                        PaneRow(sectionLabel(part.section), selected = typed.isBlank() && !pane.allSettings && pane.picked == part.section, changed = part.keys.any { it in changed }) {
                            query.clearText()
                            pane.allSettings = false
                            pane.picked = part.section
                        }
                    }
                    // Picked again, it goes back from one of the categories to all of them.
                    PaneRow(allName, selected = typed.isBlank() && pane.allSettings, modifier = Modifier.padding(top = 18.dp)) {
                        query.clearText()
                        pane.allSettings = true
                        pane.category = null
                    }
                    PaneRow(stringResource(Res.string.sessions_config_edit_yaml), selected = false, onClick = toFile)
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp)) {
                val head: @Composable (String, String?) -> Unit = { name, about ->
                    Column {
                        GevConfigIssuesPane(issues, onEdit = toFile, modifier = Modifier.padding(bottom = 20.dp))
                        PaneHead(name, about)
                    }
                }
                val category = pane.category
                val picked = pane.picked
                when {
                    typed.isNotBlank() -> {
                        val found = rememberFound(typed, schema, values)
                        PageList { foundSettings(typed, found, host) }
                    }
                    pane.allSettings && category != null -> key(category.id) { PartSettings(category, schema, values, host, head = { head(sectionLabel(category), sectionNote(category)) }) }
                    pane.allSettings -> Contents(schema, values, host, head = { head(allName, stringResource(Res.string.sessions_config_all_detail)) }) { pane.category = it }
                    picked != null -> key(picked.id) { PartSettings(picked, schema, values, host, head = { head(sectionLabel(picked), sectionNote(picked)) }) }
                }
            }
        }
    }
}

/** What stands over a part's settings where the page's own title is still in view: its name in the serif, and what to know before changing anything. */
@Composable
private fun PaneHead(name: String, about: String?) {
    Column(Modifier.padding(start = LunaRowInset, end = LunaRowInset, top = 6.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(name, style = Theme[typography][headingStyle], color = Theme[colors][text], modifier = Modifier.semantics { heading() })
        if (about != null) Text(about, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    }
}

/** A part in the desktop's list of them: its name alone, on a pane while it is the one shown. */
@Composable
private fun PaneRow(name: String, selected: Boolean, modifier: Modifier = Modifier, changed: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) Theme[colors][surface2] else Color.Transparent)
            .handCursor()
            .clickable(interactionSource = null, indication = rowPress(shape), role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .heightIn(min = 38.dp)
            .padding(horizontal = LunaRowInset, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = groupNameStyle, color = Theme[colors][if (selected) text else textSecondary], modifier = Modifier.weight(1f))
        if (changed) ChangedMark()
    }
}

/** What the desktop's two panes show: a part, or All settings and the category opened from it. */
@Stable
private class PaneState(section: ConfigSection?, all: Boolean) {
    var picked by mutableStateOf(section)
    var allSettings by mutableStateOf(all)
    var category by mutableStateOf<ConfigSection?>(null)
}

/** How wide a Config page must be to lay its parts beside their settings. */
private val TWO_PANE_WIDTH = 640.dp

/** The desktop's list of parts, beside the settings. */
private val PANE_LIST_WIDTH = 220.dp

/** Results shown at once; a word like "model" matches a few hundred. */
private const val SEARCH_LIMIT = 60

private fun sectionIcon(id: String): ImageVector = when (id) {
    "model" -> Glyphs.BoxIcon
    "chat" -> Glyphs.MessageCircle
    "workspace" -> Glyphs.FolderCode
    "safety" -> Glyphs.ShieldCheck
    "browser" -> Glyphs.Globe
    "memory" -> Glyphs.Brain
    "voice" -> Glyphs.AudioLines
    else -> Glyphs.Wrench
}

/** The scrolling list every one of these pages is. */
@Composable
private fun PageList(content: LazyListScope.() -> Unit) {
    val list = rememberLazyListState()
    ScrollbarBox(list, Modifier.fillMaxSize().imePadding(), bottomInset = PageFoot) {
        // 4dp on top leaves room for a focused search field's ring, which the list would clip.
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = PageCardSide, end = PageCardSide, top = 4.dp, bottom = PageFoot), content = content)
    }
}

/** Settings on one pane, a hairline between each and the next. [found] is what was searched for, where they are a search's. */
@Composable
private fun SettingsPane(entries: List<ConfigEntry>, host: SettingHost, found: String = "") {
    LunaHermesCard {
        entries.forEachIndexed { i, entry ->
            key(entry.key) {
                if (i > 0) LunaHermesDivider()
                SettingRow(entry, host, found)
            }
        }
    }
}

/**
 * One setting: its name, its value at the other margin, and under them its key as the file has it. A switch says what it
 * does right here; any other setting says it in the sheet it opens, and here too where a search [found] it, as the words
 * looked for may be in it. While it is changed it wears a small moon, and a line of its own says what it was and takes
 * the change back.
 */
@Composable
private fun SettingRow(entry: ConfigEntry, host: SettingHost, found: String) {
    // On the desktop, where the row is, for its picker to open by it; and a right-click menu for its key and value.
    val bounds = LocalEntryBounds.current
    val place = if (isDesktop) {
        Modifier.onGloballyPositioned { bounds?.set(entry.key, it.boundsInWindow()) }.onSecondaryPress { host.menu(entry) }
    } else {
        Modifier
    }
    if (entry.control == ConfigControl.Toggle) {
        Row(
            place
                .fillMaxWidth()
                .handCursor()
                .toggleable(value = entry.isOn, role = Role.Switch, onValueChange = { host.open(entry) })
                .heightIn(min = PageRowLeast)
                .padding(horizontal = LunaRowInset, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingName(entry, host, found)
                entry.description?.let { LunaCaption(it) }
                SettingKey(entry.key, found)
            }
            Switch(entry.isOn)
        }
        return
    }
    Column(
        place
            .fillMaxWidth()
            .handCursor()
            .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.common_change), onClick = { host.open(entry) })
            .heightIn(min = PageRowLeast)
            .padding(horizontal = LunaRowInset, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        val summary = entry.summary()
        Beside(
            start = { SettingName(entry, host, found) },
            end = {
                Text(
                    summaryText(summary),
                    style = Theme[typography][body].tabular(),
                    color = Theme[colors][if (summary == ConfigSummary.NotSet) textTertiary else textSecondary],
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            modifier = Modifier.fillMaxWidth(),
            gap = 18.dp,
        )
        SettingKey(entry.key, found)
        if (found.isNotEmpty()) entry.description?.let { LunaCaption(it) }
    }
    host.changes.was(entry)?.let { was -> WasLine(entry, was, host) }
}

/** A setting's name, with a small moon after it: half lit while a change is being saved, full once it reads otherwise than when the page was opened. */
@Composable
private fun SettingName(entry: ConfigEntry, host: SettingHost, found: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(lunaMarked(entryLabel(entry), found), style = lunaRowWords, color = Theme[colors][text], modifier = Modifier.weight(1f, fill = false))
        if (entry.key in host.saving) {
            PhaseMark(0.5f, size = 10.dp, tone = PhaseTone.Working, contentDescription = stringResource(Res.string.chat_model_saving))
        } else if (host.changes.was(entry) != null) {
            ChangedMark()
        }
    }
}

@Composable
private fun ChangedMark() = PhaseMark(1f, size = 10.dp, contentDescription = stringResource(Res.string.composer3_watcher_changed))

/** The name config.yaml has for a setting. */
@Composable
private fun SettingKey(key: String, found: String) =
    Text(lunaMarked(key, found), style = Theme[typography][code], color = Theme[colors][textTertiary])

/**
 * Under a changed setting, what it [was] and the word that puts it back. A setting that wasn't in the config at all has
 * no such word: the gateway can't take a key out of the file again.
 */
@Composable
private fun WasLine(entry: ConfigEntry, was: ConfigEntry, host: SettingHost) {
    val undo = stringResource(Res.string.sessions_undo)
    val spoken = stringResource(Res.string.sessions_with_detail, undo, entryLabel(entry))
    Row(
        Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, bottom = if (was.value == null) 12.dp else 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.moon_skills_config_before, summaryText(was.summary())),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        was.value?.let { before -> WordKey(undo, onClick = { host.set(entry, before) }, modifier = Modifier.semantics { contentDescription = spoken }) }
    }
}

/** A setting's right-click menu on the desktop: what a click on its row does, taking back its change, and its key and value to copy. */
@Composable
private fun SettingMenu(entry: ConfigEntry?, host: SettingHost, onDismiss: () -> Unit) {
    // Kept while the menu fades out.
    var shown by remember { mutableStateOf(entry) }
    if (entry != null) shown = entry
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val secret = rememberSensitiveCopy()
    val setting = shown ?: return
    val change = stringResource(
        when {
            setting.control != ConfigControl.Toggle -> Res.string.sessions_change_ellipsis
            setting.isOn -> Res.string.sessions_turn_off
            else -> Res.string.common_turn_on
        },
    )
    val undo = stringResource(Res.string.sessions_undo)
    val copyKey = stringResource(Res.string.sessions_copy_key)
    val copyValue = stringResource(Res.string.sessions_copy_value)
    val copy = { words: String -> scope.launch { clipboard.setClipEntry(plainTextClipEntry(words)) } }
    RowContextMenu(entry != null, onDismiss) {
        val value = setting.value?.takeUnless { it is JsonNull }?.let { (it as? JsonPrimitive)?.contentOrNull ?: it.toString() }
        listOfNotNull(
            RowMenuItem(change, Glyphs.PenLine) { host.open(setting) },
            host.changes.was(setting)?.value?.let { before -> RowMenuItem(undo, Glyphs.Undo2) { host.set(setting, before) } },
            RowMenuItem(copyKey, Glyphs.Copy) { copy(setting.key) },
            value?.let { words ->
                // A secret's value is copied after a warning, marked sensitive (SensitiveCopy.kt).
                RowMenuItem(copyValue, Glyphs.Copy) { if (looksLikeSecretName(setting.key)) secret.copy(words) else copy(words) }
            },
        )
    }
}

/** Where each setting's row sits in the window, by key, so a desktop's picker opens by the row it's for. */
internal val LocalEntryBounds = staticCompositionLocalOf<MutableMap<String, Rect>?> { null }

/**
 * A choice's options in a sheet, a small moon by the one that is picked; a long list has a search, and one that takes
 * other names too ends with "Other…". On the desktop it opens as a popover by the setting's row.
 */
@Composable
internal fun ChoiceSheet(entry: ConfigEntry?, onDismiss: () -> Unit, onPick: (ConfigEntry, String) -> Unit, onOther: (ConfigEntry) -> Unit) {
    // Kept while the sheet slides away, so it doesn't empty mid-animation.
    var shown by remember { mutableStateOf(entry) }
    if (entry != null) shown = entry
    val e = shown
    val control = e?.control as? ConfigControl.Choice
    val search = rememberTextFieldState()
    LaunchedEffect(entry) { if (entry != null) search.clearText() }
    val bounds = LocalEntryBounds.current
    // Taken as it opens, and kept while it closes, so it fades out where it was.
    val anchor = remember(entry != null, e?.key) { e?.key?.let { bounds?.get(it) } }
    LunaChatSheet(visible = entry != null, onDismiss = onDismiss, anchor = anchor) {
        if (e == null || control == null) return@LunaChatSheet
        // Null is "not set", like "".
        val current = (e.value as? JsonPrimitive)?.contentOrNull.orEmpty()
        LunaSheetTitle(entryLabel(e))
        e.description?.let { LunaCaption(it, Theme[colors][textSecondary], Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, bottom = 14.dp)) }
        if (control.searchable) {
            TextField(
                state = search,
                placeholder = stringResource(Res.string.sessions_config_search_options, control.options.size),
                leadingIcon = Glyphs.Search,
                clearable = true,
                autofocus = true,
                modifier = Modifier.padding(start = LunaSheetCardEdge, end = LunaSheetCardEdge, bottom = 8.dp),
            )
        }
        val typed = search.text.toString().trim()
        val options = remember(control, typed) { control.options.filter { typed.isEmpty() || it.contains(typed, ignoreCase = true) } }
        // It opens at what is picked, which in a list of thirty voices may stand far down.
        val list = remember(e) { LazyListState(control.options.indexOf(current).coerceAtLeast(0)) }
        // What is typed is found from the top.
        LaunchedEffect(list, typed) { if (typed.isNotEmpty()) list.scrollToItem(0) }
        ScrollbarBox(list) {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp), state = list, contentPadding = PaddingValues(horizontal = LunaSheetCardEdge)) {
                items(options, key = { "o-$it" }) { option ->
                    OptionRow(option.ifEmpty { stringResource(Res.string.config_not_set) }, selected = option == current) { onPick(e, option) }
                }
                if (control.other) item(key = "other") { OptionRow(stringResource(Res.string.sessions_config_other), selected = false) { onOther(e) } }
            }
        }
    }
}

@Composable
private fun OptionRow(option: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = LunaSheetRowEdge, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(option, style = if (selected) lunaRowWords else Theme[typography][body], color = Theme[colors][text], modifier = Modifier.weight(1f))
        if (selected) PhaseMark(1f, size = 18.dp)
    }
}

/** Where a setting is typed in, with what it does over the field: one line for words and numbers, several for lists and JSON. */
@Composable
private fun EditorSheet(entry: ConfigEntry?, onDismiss: () -> Unit, onSave: (ConfigEntry, JsonElement) -> Unit) {
    val input = rememberTextFieldState()
    var error by remember { mutableStateOf<String?>(null) }
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(entry) {
        if (entry != null) {
            // On the desktop the value comes up selected, so typing replaces it, as a rename box's name does.
            input.resetTo(entry.editText(), inputMode)
            error = null
        }
    }
    val submit: (ConfigEntry) -> Unit = { setting ->
        parseConfigInput(setting, input.text.toString()).fold(
            onSuccess = { onSave(setting, it) },
            onFailure = { error = it.message },
        )
    }
    AdminSheet(entry, onDismiss, keys = { setting -> AdminSheetKey(stringResource(Res.string.sessions_save), onClick = { submit(setting) }) }) { setting ->
        val control = setting.control
        val several = control == ConfigControl.Lines || control == ConfigControl.Fallbacks || control == ConfigControl.Json ||
            (control == ConfigControl.Text && setting.editText().length > 60)
        LunaSheetTitle(entryLabel(setting))
        val about = listOfNotNull(setting.description, if (control == ConfigControl.Lines) stringResource(Res.string.sessions_config_one_per_line) else null)
        if (about.isNotEmpty()) AdminSheetWords(about.joinToString(" "))
        TextField(
            state = input,
            modifier = Modifier.padding(start = LunaSheetCardEdge, end = LunaSheetCardEdge, top = 14.dp),
            placeholder = stringResource(Res.string.config_not_set),
            singleLine = !several,
            maxLines = 10,
            error = error,
            autofocus = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (control == ConfigControl.Number) KeyboardType.Decimal else KeyboardType.Text,
                imeAction = if (several) ImeAction.Default else ImeAction.Done,
                autoCorrectEnabled = false,
            ),
            onKeyboardAction = if (several) null else KeyboardActionHandler { submit(setting) },
        )
    }
}

/**
 * What is asked before a change that takes something away: [words] say what comes of it, [yes] does it and [no] leaves
 * things as they are, each in its own words, over the whole width at the sheet's foot.
 */
@Composable
internal fun ConfigQuestion(asked: Boolean, title: String, words: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit, danger: Boolean = false) = AdminSheet(
    Unit.takeIf { asked }, onDismiss = onNo,
    keys = {
        AdminSheetKey(yes, onClick = onYes, variant = if (danger) ButtonVariant.Danger else ButtonVariant.Primary)
        AdminSheetKey(no, onClick = onNo, variant = ButtonVariant.Ghost)
    },
) {
    LunaSheetTitle(title)
    AdminSheetWords(words)
}
