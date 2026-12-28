package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.CodeSkew5
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.models.FREE_SECTION
import dev.hermeskotlin.core.models.LOCAL_SECTION
import dev.hermeskotlin.core.models.ModelCatalog
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.models.PickerModel
import dev.hermeskotlin.core.models.PickerScope
import dev.hermeskotlin.core.models.ReasoningEffort
import dev.hermeskotlin.core.models.customModelCandidate
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.core.models.displayProviderName
import dev.hermeskotlin.core.models.isFree
import dev.hermeskotlin.core.models.offersAny
import dev.hermeskotlin.core.models.pickerModels
import dev.hermeskotlin.core.models.pickerScope
import dev.hermeskotlin.core.models.pickerSections
import dev.hermeskotlin.core.models.starKey
import dev.hermeskotlin.core.models.toggleStar
import dev.hermeskotlin.core.models.withCustomModel
import dev.hermeskotlin.core.models.withCustomModels
import dev.hermeskotlin.core.models.withRecent
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.StarFilled
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eyebrow
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.SearchX
import dev.hermeskotlin.designsystem.icons.Star
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.admin.CodeSkew5Notice
import dev.hermeskotlin.ui.arrowFocus
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** What the composer shows and the sheet marks: the chat's own pick, else the profile default. */
internal data class ModelSelection(val model: String?, val provider: String?, val option: ModelOption?) {
    /** [option] is the model in use: the same id, from the same provider when that's known. */
    fun isCurrent(option: ModelOption): Boolean = option.id == model && (provider == null || option.provider == provider)

    companion object {
        fun of(state: ChatState, catalog: ModelCatalog?): ModelSelection {
            val model = state.model ?: catalog?.currentModel
            val provider = if (state.model != null) state.provider else catalog?.currentProvider
            return ModelSelection(model, provider, catalog?.find(provider, model))
        }
    }
}

/** The effort a chat runs at, for labels: its own level, else the profile's, else what the gateway defaults to. */
internal fun ChatState.effort(option: ModelOption?): ReasoningEffort? {
    if (option != null && !option.reasoning) return null
    return ReasoningEffort.fromWire(reasoningEffort)
        ?: (ReasoningEffort.fromWire(profileReasoningEffort) ?: ReasoningEffort.Default).takeIf { option != null }
}

/**
 * Whether a chat runs on the priority tier, for the Fast switch and the pill's bolt: its own setting, else the
 * profile's on a model that has fast mode (one without it runs normal whatever the profile says).
 */
internal fun ChatState.fastShown(option: ModelOption?): Boolean = fast ?: (profileFast == true && option?.fast == true)

/**
 * Model, thinking level and fast mode for the open chat. With [modelOnly] it picks just a model, e.g. a
 * bot's own, which carries no thinking level or fast mode; [note] says what a pick changes and [title] what it is for,
 * where that is more than which model.
 */
@Composable
internal fun ModelSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    state: ChatState,
    picker: ModelPickerState,
    onRefresh: () -> Unit,
    onSelectModel: (ModelOption) -> Unit,
    onSelectEffort: (ReasoningEffort) -> Unit,
    onFast: (Boolean) -> Unit,
    modelOnly: Boolean = false,
    note: String? = null,
    /** Saves stars and recent picks; previews pass their own, since the default writes the device's settings. */
    onSettings: ((AppSettings) -> AppSettings) -> Unit = settingsUpdater(),
    /** What the search box and the scope start with, for previews. */
    initialQuery: String = "",
    initialScope: PickerScope? = null,
    quickPicker: Boolean = false,
    /** A comparison needs two routes the gateway actually advertised, not locally typed model ids. */
    listedOnly: Boolean = false,
    routing86: RouteController86? = null,
    /** On the desktop, the button it opens from, in window coordinates: it opens over it as a popover. */
    anchor: () -> Rect? = { null },
    title: String? = null,
) {
    // Taken once per opening: the pill moving under an open popover (the composer folding) doesn't drag it along.
    // Kept while it closes, so it fades out as the popover it was, not as a centred sheet over a dimmed window.
    val lastAnchor = remember { arrayOfNulls<Rect>(1) }
    val anchorRect = remember(visible) { if (visible) anchor() else lastAnchor[0] }
    lastAnchor[0] = anchorRect
    val query = rememberTextFieldState(initialQuery)
    var scope by remember { mutableStateOf(initialScope) }
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        onRefresh()
        // Each time it opens again it starts over, with no leftover search and back on your models. Done on open,
        // not on close, so the list doesn't change under the sheet while it slides away.
        if (opened) {
            query.clearText()
            scope = null
        }
        opened = true
    }
    val selection = ModelSelection.of(state, picker.catalog)
    // A pick joins Recent once the chat (or bot) runs it: not when a confirm is cancelled or the switch fails.
    var picked by remember { mutableStateOf<ModelOption?>(null) }
    LaunchedEffect(selection, picked) {
        val model = picked ?: return@LaunchedEffect
        if (selection.isCurrent(model)) {
            onSettings { it.copy(recentModels = it.recentModels.withRecent(model)) }
            picked = null
        }
    }
    val pick: (ModelOption) -> Unit = { model ->
        picked = model
        onSelectModel(model)
    }

    val desktop = LocalDesktopLayout.current
    if (quickPicker && !modelOnly) {
        // A desktop's popover is short, so there the models have a page of their own. Keep the outgoing page during the
        // close animation, and open directly to how the model runs.
        val lastPage = remember { booleanArrayOf(false) }
        var choosingModel by remember(visible) { mutableStateOf(!visible && lastPage[0]) }
        var routing by remember(visible, routing86) { mutableStateOf(false) }
        SideEffect { lastPage[0] = choosingModel }
        LunaChatSheet(
            visible = visible, onDismiss = onDismiss, anchor = anchorRect,
            onEscape = if (routing) ({ routing = false }) else if (choosingModel) ({ choosingModel = false }) else null,
            popoverWidth = if (choosingModel || routing) 390.dp else 334.dp,
            popoverPage = choosingModel to routing,
        ) {
            if (routing && routing86 != null) {
                RoutePage86(routing86, loading = picker.loading, onBack = { routing = false }, onRefresh = onRefresh)
            } else {
                val presets = rememberModelPresets(state, picker, selection, pick, onSelectEffort, onFast, onSettings)
                // What isn't a model: keeping this setup, until there are presets it can stand under, and the rules that pick by themselves.
                val foot: @Composable () -> Unit = {
                    if (presets.saved.isEmpty()) ModelPresetSave(presets)
                    if (routing86 != null) ModelListAction(stringResource(Res.string.route86_title), onClick = { routing = true })
                }
                if (desktop && !choosingModel) {
                    val provider = selection.provider?.let { slug ->
                        displayProviderName(slug, picker.catalog?.providers?.firstOrNull { it.slug == slug }?.name)
                    }
                    Column(Modifier.verticalScrollWithBar()) {
                        QuickEffortPanel(state, selection, provider, onSelectEffort, onFast, onOpenModels = { choosingModel = true })
                        ModelPresetRows(presets)
                        foot()
                    }
                } else {
                    val top: @Composable () -> Unit = {
                        Column {
                            EffortAndSpeed(state, selection, onSelectEffort, onFast)
                            ModelPresetRows(presets)
                        }
                    }
                    if (!desktop) PlatformBackHandler(enabled = visible && query.text.isNotEmpty()) { query.clearText() }
                    TallSheet(searching = query.text.isNotBlank()) {
                        QuickModelList(
                            picker, selection, query, note,
                            onBack = if (desktop) ({ choosingModel = false }) else null,
                            onRefresh = onRefresh, onPick = pick, onSettings = onSettings,
                            currentEffort = state.effort(selection.option),
                            top = if (desktop) null else top,
                            foot = if (desktop) null else foot,
                        )
                    }
                }
            }
        }
        return
    }
    LunaChatSheet(visible = visible, onDismiss = onDismiss, anchor = anchorRect) {
        val searching = query.text.isNotBlank()
        if (!desktop) PlatformBackHandler(enabled = visible && query.text.isNotEmpty()) { query.clearText() }
        TallSheet(searching) {
            // A phone's search has the sheet to itself. A note says what a pick changes (a bot's model is for all its
            // chats), so there it doesn't also say that this is for the chat.
            if (desktop || !searching) {
                val name = title ?: selection.model?.takeIf { !modelOnly }?.let(::displayModelName) ?: stringResource(Res.string.chat_model_title)
                SheetHead(name, note) {
                    if (note == null && !modelOnly) {
                        Text(stringResource(Res.string.chat_model_for_this_chat), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                    }
                }
            }
            ModelSaveLine(picker)
            val presets = if (modelOnly) null else rememberModelPresets(state, picker, selection, pick, onSelectEffort, onFast, onSettings)
            val top: @Composable () -> Unit = {
                Column {
                    if (presets != null) {
                        EffortAndSpeed(state, selection, onSelectEffort, onFast)
                        ModelPresetRows(presets)
                    }
                }
            }
            val foot: @Composable () -> Unit = { if (presets != null && presets.saved.isEmpty()) ModelPresetSave(presets) }
            val catalog = picker.catalog
            if (catalog == null) {
                top()
                ModelsPending(picker, onRefresh)
            } else {
                ModelList(
                    catalog = catalog, listedOnly = listedOnly,
                    selection = selection,
                    query = query,
                    chosen = scope,
                    onChoose = { scope = it },
                    onPick = pick,
                    onSettings = onSettings,
                    top = if (modelOnly) null else top,
                    foot = if (modelOnly) null else foot,
                )
            }
        }
    }
}

/**
 * The models to pick from. It opens on yours (starred and recent) once there are any, with a line that leads to all of
 * them; those can be narrowed to one provider's. A search looks through every model in the chosen provider, or all of them.
 */
@Composable
private fun ColumnScope.ModelList(
    catalog: ModelCatalog,
    listedOnly: Boolean,
    selection: ModelSelection,
    query: TextFieldState,
    /** The scope chosen with the chips, null for the default. */
    chosen: PickerScope?,
    onChoose: (PickerScope) -> Unit,
    onPick: (ModelOption) -> Unit,
    onSettings: ((AppSettings) -> AppSettings) -> Unit,
    /** How the model runs, before the models, and what isn't a model, after them; both fold away for a search. */
    top: (@Composable () -> Unit)?,
    foot: (@Composable () -> Unit)?,
) {
    val desktop = LocalDesktopLayout.current
    val settings = LocalAppSettings.current
    val starred = settings.starredModels
    val recent = settings.recentModels
    // Only what you can run: the providers you set up, local and custom endpoints, and free models elsewhere.
    val customModels = if (listedOnly) emptyList() else settings.modelsUsage.customModels
    val usable = remember(catalog, customModels) { catalog.usable().withCustomModels(customModels) }
    var typingId by remember { mutableStateOf(false) }
    val hasYours = remember(usable, starred, recent) { usable.offersAny(starred + recent) }
    val needle = query.text.toString().trim()
    val searching = needle.isNotEmpty()
    val scope = pickerScope(chosen, hasYours, searching = searching)
    val current = selection.option?.starKey
    val sections = remember(usable, needle, scope, starred, recent, current, selection.provider) {
        // A grouped tap is safe only when the model can stay on the provider in use (upstream #746): rows it doesn't
        // offer are split per provider and labelled, and with no provider known every copy is its own row.
        usable.pickerSections(needle, scope, starred, recent, current,
            separateProviders = selection.provider == null, activeProvider = selection.provider)
    }
    val providerNames = remember(catalog) { catalog.providers.associate { it.slug to displayProviderName(it.slug, it.name) } }
    val allCount = remember(usable) { usable.pickerModels().size }
    val chosenProviders = remember(usable) { usable.providers.filter { it.chosen } }
    val hasLocal = remember(usable) { usable.providers.any { it.keyless } }
    val hasFree = remember(usable) { usable.providers.any { p -> !p.keyless && p.models.any { it.isFree } } }
    val splitsFree = remember(usable) { usable.providers.any { !it.chosen } }
    val priced = remember(usable) { usable.providers.any { p -> p.models.any { it.price?.contains('/') == true } } }

    val searchable = usable.providers.sumOf { it.models.size } > SEARCH_THRESHOLD
    val focus = remember { FocusRequester() }
    // A model id the catalog doesn't list can be typed and used (ModelCustomRows.kt).
    val customCandidate = remember(usable, needle, scope, selection.provider) { usable.customModelCandidate(needle, scope, selection.provider) }
    val best = if (searching) sections.firstNotNullOfOrNull { it.models.firstOrNull() } else null
    val search: @Composable () -> Unit = {
        // Opened to type an id in: the field is ready for it.
        if (typingId && !searchable) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        ModelSearchField(query, allCount, focus) {
            best?.let { onPick(it.preferred(selection.provider, selection.model, starred, recent)) } != null
        }
    }
    val searchShown = searchable || typingId
    if (desktop && searchShown) search()

    val yours = stringResource(Res.string.chat_model_yours)
    val all = stringResource(Res.string.chat_model_all)
    val localChip = stringResource(Res.string.port_model_chip_local)
    val freeChip = stringResource(Res.string.port_model_chip_free)
    val scopes = buildList {
        if (hasYours) add(PickerScope.Yours to yours)
        add(PickerScope.All to all)
        if (chosenProviders.size > 1) chosenProviders.forEach { add(PickerScope.Provider(it.slug) to providerNames.getValue(it.slug)) }
        // Local and Free are categories: worth a chip once there's something else beside them.
        if (hasLocal && usable.providers.any { !it.keyless }) add(PickerScope.Local to localChip)
        if (hasFree && splitsFree) add(PickerScope.Free to freeChip)
    }

    val list = rememberLazyListState()
    // A new search or scope starts where its best matches are: at the top, past how the model runs once a scope is chosen.
    LaunchedEffect(needle, scope) { list.requestScrollToItem(if (top != null && chosen != null && !searching) 1 else 0) }
    val repeatedNames = remember(sections) { sections.flatMap { it.models }.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys }
    // A desktop's popover can have less room than the list wants: the list gives way, not what's above it. On a phone it
    // keeps its room while a search thins it out, so the field at the foot stays under the thumb.
    ScrollbarBox(list, Modifier.fillMaxWidth().weight(1f, fill = searching && !desktop)) {
        LazyColumn(Modifier.fillMaxWidth().then(if (desktop) Modifier.heightIn(max = 440.dp) else Modifier).arrowFocus(), state = list) {
            if (top != null && !searching) item(key = "top") { top() }
            if (scopes.size > 1 && scope != PickerScope.Yours) item(key = "scopes") {
                ScopeChips(scopes, scope) { option ->
                    // Your models aren't searched, so going back to them leaves the search.
                    if (option == PickerScope.Yours) query.clearText()
                    onChoose(option)
                    // The keys stay in the search: a click on a chip doesn't leave typing going nowhere.
                    if (desktop && searchable) runCatching { focus.requestFocus() }
                }
            }
            sections.forEachIndexed { index, section ->
                section.title?.let { title -> item(key = "h$index") { LunaSheetLabel(sectionTitle(title)) } }
                if (section.title == null && index > 0) item(key = "g$index") { Box(Modifier.height(12.dp)) }
                items(section.models, key = { "$index-${it.variants.first().starKey}" }) { row ->
                    val pick = row.preferred(selection.provider, selection.model, starred, recent)
                    ModelRow(
                        row = row,
                        selection = selection,
                        starred = row.isStarred(starred),
                        // Which provider a model comes from matters once there's more than one, unless its section
                        // says; a row tagged in the shared local section always names its endpoint.
                        providerNames = providerNames.takeIf {
                            row.provider != null || usable.providers.size > 1 && scope !is PickerScope.Provider && section.provider == null
                        },
                        // Two rows with the same name need their ids to tell them apart.
                        showId = listedOnly || row.name in repeatedNames,
                        onClick = { onPick(pick) },
                        onPickVariant = onPick,
                        onToggleStar = if (listedOnly) null else { ->
                            // Stay where you are: a first star shouldn't swap the list you're browsing for yours.
                            if (chosen == null) onChoose(scope)
                            onSettings { it.copy(starredModels = it.starredModels.toggleStar(row, pick)) }
                        },
                    )
                }
            }
            if (scope == PickerScope.Yours) item(key = "all") {
                ModelListAction(stringResource(Res.string.chat_model_all_models), onClick = { onChoose(PickerScope.All) }, count = allCount)
            }
            if (sections.isEmpty()) item(key = "empty") {
                LunaSheetEmpty(
                    if (searching) Glyphs.SearchX else Glyphs.Search,
                    if (searching) stringResource(Res.string.chat_model_no_match, needle) else stringResource(Res.string.chat_model_none),
                )
            }
            if (!listedOnly) modelCustomRows(customCandidate, canType = !searchShown, providerNames, onType = { typingId = true }) { pick ->
                onSettings { it.copy(modelsUsage = it.modelsUsage.copy(customModels = it.modelsUsage.customModels.withCustomModel(pick, catalog))) }
                onPick(pick)
            }
            if (priced && !searching) item(key = "prices") { ModelPricesNote() }
            if (foot != null && !searching) item(key = "foot") { foot() }
        }
    }
    if (!desktop && searchShown) search()
}

/**
 * Which models to look through, as chips in a line: on a phone the line scrolls across under a finger. A desktop's wheel
 * only scrolls down, so there the chips wrap onto more lines and none is ever out of reach.
 */
@Composable
private fun ScopeChips(scopes: List<Pair<PickerScope, String>>, scope: PickerScope, onChoose: (PickerScope) -> Unit) {
    if (LocalDesktopLayout.current) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = LunaSheetCardEdge, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) { for ((option, words) in scopes) Chip(words, selected = option == scope, onClick = { onChoose(option) }) }
    } else {
        val row = rememberLazyListState()
        LazyRow(
            Modifier.fillMaxWidth().padding(top = 8.dp).fadeWhereMore(row, sideways = true),
            state = row,
            contentPadding = PaddingValues(horizontal = LunaSheetCardEdge),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) { items(scopes) { (option, words) -> Chip(words, selected = option == scope, onClick = { onChoose(option) }) } }
    }
}

/** Writes the device's settings. */
@Composable
private fun settingsUpdater(): ((AppSettings) -> AppSettings) -> Unit {
    val settings = koinInject<SettingsStore>()
    return remember(settings) { settings::update }
}

/**
 * What the parts of a sheet with much to show stand in. On a phone a strip of the chat stays in sight over it, unless there
 * is little room to begin with, and while a search thins its list out it stays as tall as it was.
 */
@Composable
internal fun TallSheet(searching: Boolean = false, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val tallest = remember { IntArray(1) }
    val room = if (LocalDesktopLayout.current) Modifier else Modifier.heightAtMost(TALL_SHEET_SHARE).keepingHeight(tallest, held = searching)
    Column(modifier.fillMaxWidth().then(room), content = content)
}

/**
 * A [page] of a sheet that scrolls over its [foot], which keeps its place. In little room, on a cover screen or a phone on
 * its side, the foot scrolls along so that it leaves the page some, and where the height has no end neither scrolls.
 */
@Composable
internal fun PageOverFoot(foot: @Composable () -> Unit, page: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val ends = constraints.hasBoundedHeight
        val tight = ends && maxHeight < FIXED_FOOT_ROOM
        Column(Modifier.fillMaxWidth().then(if (tight) Modifier.verticalScrollWithBar() else Modifier)) {
            Column(
                Modifier.fillMaxWidth().then(if (ends && !tight) Modifier.weight(1f, fill = false).verticalScrollWithBar() else Modifier),
                content = page,
            )
            foot()
        }
    }
}

/** The least height in which a page's foot keeps its place. */
private val FIXED_FOOT_ROOM = 360.dp

/**
 * The keys at a sheet's foot. On a phone they go over its whole width, one under another; a desktop's stand at the end of a
 * line. Either way the last one is where the last one of the page before was, so that a second tap on a key that opens a
 * question falls on the way back, never on the answer that sends or spends.
 */
@Composable
internal fun SheetKeys(modifier: Modifier = Modifier, keys: @Composable () -> Unit) {
    val foot = modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 14.dp)
    if (LocalDesktopLayout.current) {
        FlowRow(foot, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp)) { keys() }
        return
    }
    Layout(content = keys, modifier = foot) { measurables, constraints ->
        val across = constraints.copy(minWidth = constraints.maxWidth, minHeight = 0)
        val placeables = measurables.map { it.measure(across) }
        val gap = 8.dp.roundToPx()
        layout(constraints.maxWidth, placeables.sumOf { it.height } + gap * (placeables.size - 1).coerceAtLeast(0)) {
            var y = 0
            for (key in placeables) {
                key.placeRelative(0, y)
                y += key.height + gap
            }
        }
    }
}

/** What ends something for good, as words in the danger colour rather than a key. It is asked about before it is done. */
@Composable
internal fun EndingWords(words: String, enabled: Boolean = true, onClick: () -> Unit) {
    val ink = Theme[colors][if (enabled) danger else textTertiary]
    val press = remember { MutableInteractionSource() }
    Box(
        Modifier
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .background(pressFill(press))
            .handCursor(enabled)
            .clickable(press, indication = rememberHoverIndication(ink), enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = LunaSheetRowEdge),
        contentAlignment = Alignment.Center,
    ) {
        Text(words, style = Theme[typography][eyebrow], color = ink)
    }
}

/** No taller than [share] of the room there is, and all of it where there is little. */
internal fun Modifier.heightAtMost(share: Float): Modifier = layout { measurable, constraints ->
    val most = if (constraints.hasBoundedHeight) {
        maxOf((constraints.maxHeight * share).roundToInt(), minOf(constraints.maxHeight, LITTLE_ROOM.roundToPx()))
    } else {
        constraints.maxHeight
    }
    val placeable = measurable.measure(constraints.copy(minHeight = minOf(constraints.minHeight, most), maxHeight = most))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** Notes in [tallest] the most room this has taken, and while [held] takes exactly that, or what the keyboard leaves of it. */
private fun Modifier.keepingHeight(tallest: IntArray, held: Boolean): Modifier = layout { measurable, constraints ->
    val kept = tallest[0].coerceIn(constraints.minHeight, constraints.maxHeight)
    val placeable = measurable.measure(if (held && kept > 0) constraints.copy(minHeight = kept, maxHeight = kept) else constraints)
    if (!held) tallest[0] = maxOf(tallest[0], placeable.height)
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** How much of a phone's screen a tall sheet covers at most, and what counts as little room. */
private const val TALL_SHEET_SHARE = 0.88f
private val LITTLE_ROOM = 480.dp

/**
 * The head of a sheet: what it is about in the serif, with a word [aside] at the far end of its line, and under it a [note]
 * of what to know before one starts, however long that is.
 */
@Composable
internal fun SheetHead(name: String, note: String? = null, aside: @Composable () -> Unit = {}) {
    val desktop = LocalDesktopLayout.current
    Beside(
        start = {
            Text(
                name,
                style = Theme[typography][if (desktop) headingStyle else titleStyle],
                color = Theme[colors][textColor],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
        },
        end = aside,
        modifier = Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, bottom = 2.dp),
    )
    if (note != null) SheetNote(note, Modifier.padding(bottom = 10.dp))
}

/** A quiet line on a sheet's text line: what to know before its rows, or what they leave out. */
@Composable
internal fun SheetNote(words: String, modifier: Modifier = Modifier, color: Color = Theme[colors][textSecondary]) {
    Text(words, style = Theme[typography][bodySmall], color = color, modifier = modifier.fillMaxWidth().padding(horizontal = LunaSheetEdge))
}

/** A share of a whole: a thin line across its place, drawn in [color] as far as [share] goes. */
@Composable
internal fun ShareLine(share: Float, modifier: Modifier = Modifier, color: Color = Theme[colors][accent]) {
    val rest = Theme[colors][surface3]
    Spacer(
        modifier.fillMaxWidth().height(2.dp).drawBehind {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(rest, cornerRadius = round)
            val drawn = size.width * share.coerceIn(0f, 1f)
            if (drawn > 0f) {
                val from = if (layoutDirection == LayoutDirection.Rtl) size.width - drawn else 0f
                drawRoundRect(color, Offset(from, 0f), Size(drawn, size.height), round)
            }
        },
    )
}

/** A pick on its way to the gateway where that takes a while (a bot's own model), or why the last one didn't get there. */
@Composable
internal fun ModelSaveLine(picker: ModelPickerState) {
    val words = (if (picker.saving) stringResource(Res.string.chat_model_saving) else picker.saveError) ?: return
    SheetNote(words, Modifier.padding(bottom = 10.dp), Theme[colors][if (picker.saving) textSecondary else danger])
}

/** What stands in for the models while the gateway hasn't listed them: they are on their way, or it says why they aren't. */
@Composable
internal fun ModelsPending(picker: ModelPickerState, onRefresh: () -> Unit) {
    when {
        // Updated but not restarted: said in words, checked again every 20 s (admin/CodeSkew5Notice.kt).
        CodeSkew5.isRpc(picker.errorCode) -> CodeSkew5Notice(onRecheck = onRefresh)
        picker.loading -> LunaSheetSkeleton(rows = 4, modifier = Modifier.padding(top = 8.dp))
        else -> LunaSheetEmpty(
            Glyphs.CloudOff,
            picker.error?.ifEmpty { null } ?: stringResource(Res.string.chat_model_load_failed),
            error = true,
            action = { Button(stringResource(Res.string.chat_try_again), onClick = onRefresh, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw) },
        )
    }
}

/**
 * The search through [count] models: at the foot of a phone's sheet, over the list on a desktop, where it is ready to be
 * typed in. The arrow keys step from it into the list; Enter takes the best match ([onEnter], false when there is none).
 */
@Composable
internal fun ModelSearchField(query: TextFieldState, count: Int, focus: FocusRequester, onEnter: () -> Boolean) {
    val desktop = LocalDesktopLayout.current
    val focusManager = LocalFocusManager.current
    if (desktop) LaunchedEffect(Unit) { focus.requestFocus() }
    val side = if (desktop) LunaSheetCardEdge else LunaSheetEdge
    TextField(
        state = query,
        placeholder = pluralStringResource(Res.plurals.moon_sheets_model_search, count, count),
        leadingIcon = Glyphs.Search,
        clearable = true,
        focusRequester = focus,
        modifier = Modifier
            .padding(start = side, end = side, top = if (desktop) 4.dp else 12.dp, bottom = if (desktop) 6.dp else 0.dp)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> desktop && focusManager.moveFocus(FocusDirection.Down)
                    Key.DirectionUp -> !desktop && focusManager.moveFocus(FocusDirection.Up)
                    Key.Enter, Key.NumPadEnter -> onEnter()
                    else -> false
                }
            },
    )
}

/** A sheet's one switch, set off by a hairline over and under it: its [name], a [detail] of what it brings, and the switch. The whole row turns it. */
@Composable
internal fun SheetSwitchRow(name: String, detail: String?, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val line = Theme[colors][stroke]
    Row(
        modifier
            .fillMaxWidth()
            .handCursor()
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = LunaSheetEdge)
            .drawBehind {
                val hair = 1.dp.toPx()
                for (y in listOf(hair / 2, size.height - hair / 2)) drawLine(line, Offset(0f, y), Offset(size.width, y), hair)
            }
            .padding(vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = lunaRowWords, color = Theme[colors][textColor])
            if (detail != null) Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        Switch(on)
    }
}

/**
 * One model: its name, who has it under that, its price quiet at the end and a small moon that is full for the one in use.
 * A tap picks it from [PickerModel.preferred]'s provider; when several providers offer it, each has a line with its price
 * under the name, which picks that one. The star before the name, or a long press, stars it: there the stars stand in one
 * column, clear of a tap in the middle of the row.
 */
@Composable
internal fun ModelRow(
    row: PickerModel,
    selection: ModelSelection,
    starred: Boolean,
    providerNames: Map<String, String>?,
    showId: Boolean,
    onClick: () -> Unit,
    onPickVariant: (ModelOption) -> Unit,
    onToggleStar: (() -> Unit)?,
) {
    val haptics = LocalHapticFeedback.current
    val single = row.variants.singleOrNull()
    // A row tagged in a shared section names its provider even when the section doesn't.
    val provider = (row.provider ?: single?.provider)?.let { providerNames?.get(it) }
    val id = row.variants.first().id.takeIf { showId && displayModelName(it) != it }
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaSheetCardEdge)) {
        PickLine(
            selected = row.variants.any(selection::isCurrent),
            onClick = onClick,
            onHold = onToggleStar?.let { toggle ->
                {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    toggle()
                }
            },
            holdLabel = stringResource(if (starred) Res.string.chat_model_unstar else Res.string.chat_model_star),
            moon = single != null,
        ) {
            if (onToggleStar != null) ModelStar(starred, row.name, onToggleStar)
            // Never only what the price leaves over: on a small phone that could be nothing, so there the price goes under.
            Beside(
                start = {
                    Column {
                        Text(row.name, style = lunaRowWords, color = Theme[colors][textColor])
                        if (provider != null) Text(provider, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                        if (id != null) Text(id, style = Theme[typography][code], color = Theme[colors][textTertiary])
                    }
                },
                end = { single?.price?.let { ModelPrice(it) } },
                modifier = Modifier.weight(1f),
                gap = 12.dp,
                onBaseline = false,
            )
        }
        if (single == null) for (variant in row.variants) {
            PickLine(selected = selection.isCurrent(variant), onClick = { onPickVariant(variant) }) {
                // Under the model's name, whose star stands before it.
                Spacer(Modifier.width(STAR))
                Beside(
                    start = {
                        Text(
                            providerNames?.get(variant.provider) ?: displayProviderName(variant.provider),
                            style = Theme[typography][bodySmall],
                            color = Theme[colors][textSecondary],
                        )
                    },
                    end = { variant.price?.let { ModelPrice(it) } },
                    modifier = Modifier.weight(1f),
                    gap = 12.dp,
                )
            }
        }
    }
}

/**
 * A line of a list one picks from, with a small [moon] at its end that is full where it is the pick. [onHold] is a long
 * press, named by [holdLabel].
 */
@Composable
internal fun PickLine(
    selected: Boolean,
    onClick: () -> Unit,
    onHold: (() -> Unit)? = null,
    holdLabel: String? = null,
    moon: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .background(pressFill(press))
            .handCursor()
            .combinedClickable(
                interactionSource = press,
                indication = rememberHoverIndication(Theme[colors][textColor]),
                role = Role.RadioButton,
                onLongClickLabel = holdLabel,
                onLongClick = onHold,
                onClick = onClick,
            )
            .semantics { this.selected = selected }
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = LunaSheetRowEdge, vertical = if (LocalDesktopLayout.current) 6.dp else 11.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
        // The line says that it's the pick; the moon only shows it.
        if (moon) PhaseMark(if (selected) 1f else 0f, size = 18.dp)
    }
}

/** A model's price per million tokens, in figures of one width so that they read down the list. */
@Composable
internal fun ModelPrice(price: String) {
    Text(price, style = Theme[typography][bodySmall].copy(fontFeatureSettings = "tnum, lnum"), color = Theme[colors][textTertiary])
}

/** A model's star, as large as its name's letters, at the head of its row; a finger has the usual room round it. */
@Composable
private fun ModelStar(starred: Boolean, name: String, onToggle: () -> Unit) {
    IconButton(
        icon = if (starred) StarFilled else Glyphs.Star,
        contentDescription = stringResource(if (starred) Res.string.chat_model_unstar_named else Res.string.chat_model_star_named, name),
        onClick = onToggle,
        modifier = Modifier.overhanging(STAR),
        tint = Theme[colors][if (starred) accentText else textMuted],
        iconSize = STAR,
    )
}

private val STAR = 15.dp

/** As large as it likes, but only [room] of it counts in the line it is in; the rest lies over what is beside it. */
private fun Modifier.overhanging(room: Dp): Modifier = layout { measurable, _ ->
    val placeable = measurable.measure(Constraints())
    val side = room.roundToPx()
    layout(side, side) { placeable.place((side - placeable.width) / 2, (side - placeable.height) / 2) }
}

/** What the two figures of a price are, once under the models. */
@Composable
internal fun ModelPricesNote() =
    SheetNote(stringResource(Res.string.moon_sheets_model_prices), Modifier.padding(top = 10.dp, bottom = 6.dp), Theme[colors][textTertiary])

/**
 * A line of a sheet that can be tapped: it lights up under a finger or a mouse, and its words stand on the sheet's text line.
 * [clickLabel] says what a tap does where the words don't.
 */
@Composable
internal fun Modifier.sheetLine(clickLabel: String? = null, onClick: () -> Unit): Modifier =
    sheetLight(clickLabel, onClick).padding(horizontal = LunaSheetRowEdge, vertical = if (LocalDesktopLayout.current) 6.dp else 11.dp)

/** What a [sheetLine] is without the place of its words, for a row that sets its own: the light it has from [LunaSheetCardEdge], and the tap. */
@Composable
internal fun Modifier.sheetLight(clickLabel: String? = null, onClick: () -> Unit): Modifier {
    val press = remember { MutableInteractionSource() }
    return this
        .fillMaxWidth()
        .padding(horizontal = LunaSheetCardEdge)
        .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
        .background(pressFill(press))
        .handCursor()
        .clickable(press, indication = rememberHoverIndication(Theme[colors][textColor]), onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
        .heightIn(min = MinTouchTarget)
}

/** A line of a model list that isn't a model: it opens something or adds to the list. A [note] is quiet under its words, a [count] after them. */
@Composable
internal fun ModelListAction(words: String, onClick: () -> Unit, note: String? = null, count: Int? = null) {
    Column(Modifier.sheetLine(onClick = onClick), verticalArrangement = Arrangement.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(words, style = lunaRowWords, color = Theme[colors][textColor], modifier = Modifier.weight(1f, fill = false).alignByBaseline())
            if (count != null) Text("$count", style = Theme[typography][caption], color = Theme[colors][textMuted], modifier = Modifier.alignByBaseline())
        }
        if (note != null) Text(note, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}

/** The gateway asks before switching to an expensive model. */
@Composable
internal fun ModelConfirmDialog(pending: PendingSwitch?, onConfirm: (ModelOption) -> Unit, onDismiss: () -> Unit) {
    Dialog(
        visible = pending != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.chat_model_switch_title, pending?.model?.id?.let(::displayModelName).orEmpty()),
        message = pending?.message,
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.chat_model_switch), onClick = { pending?.let { onConfirm(it.model) } })
        },
    )
}

/** A thinking level's name, as its moon and the composer's model pill show it. */
@Composable
internal fun effortLabel(effort: ReasoningEffort): String = stringResource(
    when (effort) {
        ReasoningEffort.Off -> Res.string.chat_effort_off
        ReasoningEffort.Minimal -> Res.string.chat_effort_minimal
        ReasoningEffort.Low -> Res.string.chat_effort_low
        ReasoningEffort.Medium -> Res.string.chat_effort_medium
        ReasoningEffort.High -> Res.string.chat_effort_high
        ReasoningEffort.XHigh -> Res.string.chat_effort_xhigh
        ReasoningEffort.Max -> Res.string.chat_effort_max
        ReasoningEffort.Ultra -> Res.string.chat_effort_ultra
    },
)

/** A heading core's model picker names in English ("Starred", "From OpenAI"), in the app's language. */
@Composable
private fun sectionTitle(title: String): String = when {
    title == "Starred" -> stringResource(Res.string.chat_model_starred)
    title == "Recent" -> stringResource(Res.string.chat_model_recent)
    title == "Models" -> stringResource(Res.string.chat_model_models)
    title.startsWith("From ") -> stringResource(Res.string.chat_model_from, title.removePrefix("From "))
    title == FREE_SECTION -> stringResource(Res.string.port_model_section_free)
    title == LOCAL_SECTION -> stringResource(Res.string.port_model_section_local)
    else -> title
}

private const val SEARCH_THRESHOLD = 12
