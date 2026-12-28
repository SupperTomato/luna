package dev.hermeskotlin.ui.chat

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.models.PickerModel
import dev.hermeskotlin.core.models.PickerScope
import dev.hermeskotlin.core.models.ReasoningEffort
import dev.hermeskotlin.core.models.customModelCandidate
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.core.models.displayProviderName
import dev.hermeskotlin.core.models.pickerModels
import dev.hermeskotlin.core.models.pickerSections
import dev.hermeskotlin.core.models.starKey
import dev.hermeskotlin.core.models.toggleStar
import dev.hermeskotlin.core.models.withCustomModel
import dev.hermeskotlin.core.models.withCustomModels
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.sectionInk
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronLeft
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.SearchX
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.arrowFocus
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.groupNameStyle
import dev.hermeskotlin.ui.settings.lunaMirrored
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** The first page of a desktop's model popover: the chat's model, whose name opens the list of them, and how it runs. */
@Composable
internal fun QuickEffortPanel(
    state: ChatState, selection: ModelSelection, providerLabel: String?,
    onSelect: (ReasoningEffort) -> Unit,
    onFast: (Boolean) -> Unit, onOpenModels: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        ModelDoor(selection.model?.let(::displayModelName) ?: stringResource(Res.string.chat_quick_model_title), providerLabel, onOpenModels)
        EffortAndSpeed(state, selection, onSelect, onFast, Modifier.padding(top = 6.dp))
    }
}

/** The head of a page a desktop's popover opened from its first: the way back, the page's [name], and a [note] of what to know before one starts. */
@Composable
internal fun PopoverPageHead(name: String, note: String?, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = LunaSheetEdge, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(Glyphs.ChevronLeft, stringResource(Res.string.common_back), onClick = onBack, modifier = Modifier.lunaMirrored())
        Text(name, style = Theme[typography][headingStyle], color = Theme[colors][textColor], modifier = Modifier.semantics { heading() })
    }
    if (note != null) SheetNote(note, Modifier.padding(bottom = 10.dp))
}

/** The model's name in the serif, its provider under it: a tap opens the models to pick another from. */
@Composable
private fun ModelDoor(name: String, provider: String?, onOpen: () -> Unit) {
    Row(
        Modifier.sheetLine(onClick = onOpen),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = Theme[typography][headingStyle], color = Theme[colors][textColor], maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (provider != null) {
                Text(provider, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(15.dp))
    }
}

/** How a chat's model runs: how hard it thinks and, where the model has a faster lane, whether it takes it. */
@Composable
internal fun EffortAndSpeed(
    state: ChatState, selection: ModelSelection,
    onSelect: (ReasoningEffort) -> Unit, onFast: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val option = selection.option
    val efforts = remember(option) { ReasoningEffort.choicesFor(option) }
    Column(modifier.fillMaxWidth()) {
        if (efforts.size > 1) {
            Text(
                stringResource(Res.string.moon_sheets_effort),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                modifier = Modifier.padding(horizontal = LunaSheetEdge).semantics { heading() },
            )
            // The outer moons stand a little past the words, as a moon's own edge is inside its share of the width.
            key(selection.provider, selection.model) {
                EffortMoons(efforts, state.effort(option), onSelect, Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp))
            }
        } else if (option != null) {
            Text(
                stringResource(Res.string.chat_quick_model_unsupported),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                modifier = Modifier.padding(horizontal = LunaSheetEdge),
            )
        }
        if (option?.fast == true) {
            SheetSwitchRow(
                stringResource(Res.string.chat_model_fast),
                stringResource(Res.string.moon_sheets_fast_detail),
                state.fastShown(option),
                onFast,
                Modifier.padding(top = 20.dp),
            )
        }
    }
}

/**
 * How hard the model thinks, as one row of moons from a crescent to full, the chat's own the largest with its word under it
 * and the two ends named; where there is the room each has its word. A tap picks one, a finger drawn across picks the one it lifts from, the arrow
 * keys step. They show what the chat has, so a change the gateway turns down is back where it was by itself. To a screen
 * reader they are one slider.
 */
@Composable
internal fun EffortMoons(
    choices: List<ReasoningEffort>, selected: ReasoningEffort?, onSelect: (ReasoningEffort) -> Unit,
    modifier: Modifier = Modifier,
) {
    val own = effortIndex(choices, selected)
    // The level under a finger drawn across, until it lifts.
    var held by remember { mutableStateOf<Int?>(null) }
    val shown = (held ?: own).coerceIn(choices.indices)
    val pick by rememberUpdatedState({ at: Int ->
        held = null
        if (choices[at] != selected) onSelect(choices[at])
    })
    val words = choices.map { effortLabel(it) }
    // The widest word in the weight a pick gives it, whichever is picked: a pick must not move the others.
    val strong = Theme[typography][bodySmall].copy(fontWeight = FontWeight.SemiBold)
    val measurer = rememberTextMeasurer()
    val widest = remember(words, strong, measurer) {
        words.flatMap { it.split(' ') }.maxOf { measurer.measure(it, style = strong).size.width }
    }
    // Where a word by itself stands, gliding on from under the last moon. Read only while placing it.
    val under = animateFloatAsState(shown.toFloat(), if (lunaMotionAllowed()) tween(EFFORT_GROW_MS) else snap(), label = "effort word")
    val moon = if (LocalDesktopLayout.current) 38.dp else 46.dp
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val keyed = focused && LocalDesktopLayout.current && LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val label = stringResource(Res.string.chat_quick_model_effort)
    Layout(
        content = {
            choices.forEachIndexed { at, effort -> EffortMoon(effortLight(choices, effort), picked = at == shown, ringed = keyed && at == shown) }
            words.forEachIndexed { at, word ->
                Text(
                    word,
                    style = if (at == shown) strong else Theme[typography][bodySmall],
                    color = Theme[colors][if (at == shown) textColor else textTertiary],
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .handCursor()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val to = when (event.key) {
                    Key.DirectionRight -> shown + if (rtl) -1 else 1
                    Key.DirectionLeft -> shown + if (rtl) 1 else -1
                    Key.MoveHome -> 0
                    Key.MoveEnd -> choices.lastIndex
                    else -> return@onKeyEvent false
                }
                if (to in choices.indices) pick(to)
                true
            }
            .focusable(interactionSource = interactions)
            .clearAndSetSemantics {
                contentDescription = label
                stateDescription = words[shown]
                progressBarRangeInfo = ProgressBarRangeInfo(shown.toFloat(), 0f..choices.lastIndex.toFloat(), steps = (choices.size - 2).coerceAtLeast(0))
                setProgress { target ->
                    pick(target.roundToInt().coerceIn(choices.indices))
                    true
                }
            }
            .pointerInput(choices, rtl) {
                detectTapGestures(onTap = { at -> effortAt(at.x, size.width, choices.size, rtl)?.let { pick(it) } })
            }
            .pointerInput(choices, rtl) {
                detectHorizontalDragGestures(
                    onDragEnd = { held?.let { pick(it) } },
                    onDragCancel = { held = null },
                ) { change, _ ->
                    change.consume()
                    effortAt(change.position.x, size.width, choices.size, rtl)?.let { held = it }
                }
            },
    ) { measurables, constraints ->
        val cell = constraints.maxWidth / choices.size
        val side = minOf(moon.roundToPx(), cell)
        val moons = measurables.take(choices.size).map { it.measure(Constraints.fixed(side, side)) }
        val each = widest + EFFORT_AIR.roundToPx() <= cell
        val names = measurables.drop(choices.size).map { it.measure(Constraints(maxWidth = if (each) cell else constraints.maxWidth)) }
        val top = side + EFFORT_WORD_GAP.roundToPx()
        val air = EFFORT_AIR.roundToPx() * 2
        fun start(at: Float, word: Placeable) = (cell * (at + 0.5f) - word.width / 2f).roundToInt().coerceIn(0, constraints.maxWidth - word.width)
        layout(constraints.maxWidth, top + names.maxOf { it.height }) {
            moons.forEachIndexed { at, it -> it.placeRelative(cell * at + (cell - side) / 2, 0) }
            if (each) {
                names.forEachIndexed { at, name -> name.placeRelative(start(at.toFloat(), name), top) }
                return@layout
            }
            val chosen = names[shown]
            val from = start(under.value, chosen)
            chosen.placeRelative(from, top)
            // The two ends say which way it goes, where the chosen word leaves them the room.
            if (shown != 0 && names.first().width + air <= from) names.first().placeRelative(start(0f, names.first()), top)
            val last = names.last()
            if (shown != names.lastIndex && start(names.lastIndex.toFloat(), last) >= from + chosen.width + air) last.placeRelative(start(names.lastIndex.toFloat(), last), top)
        }
    }
}

/** One level's moon, grown where it is the chat's. [ringed] while the keyboard is on it. */
@Composable
private fun EffortMoon(lit: Float, picked: Boolean, ringed: Boolean) {
    // Read only while drawing.
    val grown = animateFloatAsState(if (picked) 1f else EFFORT_REST, if (lunaMotionAllowed()) tween(EFFORT_GROW_MS) else snap(), label = "effort")
    Box(Modifier.border(2.dp, if (ringed) Theme[colors][accent] else Color.Transparent, CircleShape).padding(3.dp)) {
        PhaseMark(
            lit,
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = grown.value
                scaleY = grown.value
            },
        )
    }
}

/**
 * Which of [choices] stands for the chat's [selected] level: that one, else the gateway's own default, else the first that
 * thinks at all, since Off must only show where it was picked.
 */
internal fun effortIndex(choices: List<ReasoningEffort>, selected: ReasoningEffort?): Int =
    choices.indexOf(selected).takeIf { it >= 0 }
        ?: choices.indexOf(ReasoningEffort.Default).takeIf { it >= 0 }
        ?: choices.indexOfFirst { it != ReasoningEffort.Off }.coerceAtLeast(0)

/**
 * How much of [effort]'s moon is lit: none for Off, else by its place among the [choices] that think, from a crescent for
 * the least to a full moon for the most. A level that isn't among them has its place among all there are.
 */
internal fun effortLight(choices: List<ReasoningEffort>, effort: ReasoningEffort): Float {
    if (effort == ReasoningEffort.Off) return 0f
    val levels = (choices - ReasoningEffort.Off).takeIf { effort in it } ?: (ReasoningEffort.entries - ReasoningEffort.Off)
    if (levels.size == 1) return 1f
    return EFFORT_CRESCENT + (1f - EFFORT_CRESCENT) * levels.indexOf(effort) / (levels.size - 1)
}

/** Which of [count] levels in a row is at [x] of a field as wide as [width]. Drawn past an end, a finger stays on the last one there. */
internal fun effortAt(x: Float, width: Int, count: Int, rtl: Boolean): Int? {
    if (width <= 0) return null
    return ((if (rtl) width - x else x) / width * count).toInt().coerceIn(0, count - 1)
}

/** How much of the least level's moon is lit, and how large a moon is drawn that isn't the chat's. */
private const val EFFORT_CRESCENT = 0.12f
private const val EFFORT_REST = 0.75f
private const val EFFORT_GROW_MS = 180

/** Between two words side by side, and between a moon and its word. */
private val EFFORT_AIR = 6.dp
private val EFFORT_WORD_GAP = 6.dp

/**
 * The models a chat can run: starred ones, those the user typed in, the gateway's recommendation, then each provider's
 * under its name, folded but for the one in use. A search looks through all of them and folds away the rest. On a phone it
 * is the whole sheet: how the model runs ([top]) goes before the models and scrolls away with them, and what isn't a model
 * ([foot]) comes after. A desktop's popover has it as a page of its own, with a way [onBack].
 */
@Composable
internal fun ColumnScope.QuickModelList(
    picker: ModelPickerState, selection: ModelSelection, query: TextFieldState, note: String?,
    onBack: (() -> Unit)?, onRefresh: () -> Unit, onPick: (ModelOption) -> Unit,
    onSettings: ((AppSettings) -> AppSettings) -> Unit,
    currentEffort: ReasoningEffort?,
    top: (@Composable () -> Unit)? = null,
    foot: (@Composable () -> Unit)? = null,
) {
    val desktop = LocalDesktopLayout.current
    val settings = LocalAppSettings.current
    val stars = settings.starredModels
    val typed = settings.modelsUsage.customModels
    // Only what you can run: the providers you set up, local and custom endpoints, and free models elsewhere.
    val catalog = remember(picker.catalog, typed) { picker.catalog?.usable()?.withCustomModels(typed) }
    val needle = query.text.toString().trim()
    val searching = needle.isNotEmpty()
    val names = remember(catalog) { catalog?.providers.orEmpty().associate { it.slug to displayProviderName(it.slug, it.name) } }
    val allRows = remember(catalog) { catalog?.let { all -> all.providers.associate { it.slug to all.pickerModels(it.slug) } }.orEmpty() }
    val byKey = remember(allRows) { allRows.values.flatten().associateBy { it.variants.single().starKey } }
    val repeatedNames = remember(allRows) {
        allRows.mapValues { (_, rows) -> rows.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys }
    }
    val matches = remember(needle, catalog) {
        if (needle.isEmpty() || catalog == null) emptyList()
        else catalog.pickerSections(needle, PickerScope.All, separateProviders = true).flatMap { it.models }
    }
    val favorites = remember(byKey, stars, needle, matches) {
        if (needle.isNotEmpty()) matches.filter { it.variants.single().starKey in stars } else stars.distinct().mapNotNull(byKey::get)
    }
    val typedRows = remember(byKey, typed, stars) { (typed - stars.toSet()).mapNotNull(byKey::get) }
    val providerRows = remember(allRows, needle, matches) {
        if (needle.isEmpty()) allRows else matches.groupBy { it.variants.single().provider }
    }
    val best = if (searching) (favorites.firstOrNull() ?: matches.firstOrNull())?.variants?.single() else null
    val spansProviders = searching && providerRows.size > 1
    // The gateway's pick on the provider in use, for an empty chat (RecommendedModel.kt); a tap keeps the provider.
    val recommended = catalog?.let { rememberRecommendedRow(it, selection) }?.takeIf { !searching }
    // An id the catalog doesn't list can be typed and used (ModelCustomRows.kt).
    val candidate = remember(catalog, needle, selection.provider) { catalog?.customModelCandidate(needle, PickerScope.All, selection.provider) }
    val priced = remember(allRows) { allRows.values.any { rows -> rows.any { row -> row.variants.any { it.price?.contains('/') == true } } } }
    var expanded by remember(names.keys) { mutableStateOf(setOfNotNull(selection.provider ?: names.keys.firstOrNull())) }
    val list = rememberLazyListState()
    // Asked for, not done here: measuring the new rows from inside the effect can wait for ever on a word not loaded yet.
    LaunchedEffect(needle) { list.requestScrollToItem(0) }

    if (onBack != null) {
        PopoverPageHead(stringResource(Res.string.chat_quick_model_title), note, onBack)
    } else if (!searching) {
        // Scrolled past the moons, the head says what they are set to.
        val past by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 } }
        SheetHead(selection.model?.let(::displayModelName) ?: stringResource(Res.string.chat_model_title), note) {
            if (past && currentEffort != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PhaseMark(effortLight(ReasoningEffort.choicesFor(selection.option), currentEffort), size = 14.dp)
                    Text(effortLabel(currentEffort), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                }
            } else if (note == null) {
                Text(stringResource(Res.string.chat_model_for_this_chat), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
        }
    }
    ModelSaveLine(picker)

    val focus = remember { FocusRequester() }
    val search: @Composable () -> Unit = {
        ModelSearchField(query, count = byKey.size, focus = focus, onEnter = { best?.let(onPick) != null })
    }
    if (desktop && catalog != null) search()
    val row: @Composable (PickerModel, Boolean) -> Unit = { model, named ->
        val option = model.variants.single()
        ModelRow(
            model, selection, starred = option.starKey in stars, providerNames = names.takeIf { named },
            // Two of a provider's models with one name need their ids to tell them apart.
            showId = model.name in repeatedNames[option.provider].orEmpty(),
            onClick = { onPick(option) }, onPickVariant = onPick,
            onToggleStar = { onSettings { it.copy(starredModels = it.starredModels.toggleStar(model, option)) } },
        )
    }
    // While a search thins the list out it keeps its room, so the field at a phone's foot stays under the thumb.
    ScrollbarBox(list, Modifier.fillMaxWidth().weight(1f, fill = searching && !desktop)) {
        LazyColumn(Modifier.fillMaxWidth().then(if (desktop) Modifier.heightIn(max = 410.dp) else Modifier).arrowFocus(), state = list) {
            if (top != null && !searching) item("top") { top() }
            if (catalog == null) {
                item("pending") { ModelsPending(picker, onRefresh) }
            } else {
                if (favorites.isNotEmpty()) {
                    item("favorites") { LunaSheetLabel(stringResource(Res.string.chat_quick_model_favorites)) }
                    items(favorites, key = { "favorite-${it.variants.single().starKey}" }) { row(it, true) }
                }
                if (typedRows.isNotEmpty() && !searching) {
                    item("typed") { LunaSheetLabel(stringResource(Res.string.moon_sheets_models_own)) }
                    items(typedRows, key = { "typed-${it.variants.single().starKey}" }) { row(it, true) }
                }
                if (recommended != null) {
                    item("recommended") { LunaSheetLabel(stringResource(Res.string.port5_upstream5_model_recommended)) }
                    // Named with its provider: the one the chat already uses.
                    item("recommended-${recommended.variants.single().starKey}") { row(recommended, true) }
                }
                for ((provider, models) in providerRows) {
                    if (models.isEmpty()) continue
                    val open = searching || provider in expanded
                    item("provider-$provider") {
                        if (searching) {
                            LunaSheetLabel(names.getValue(provider))
                        } else {
                            ProviderHead(names.getValue(provider), models.size, open) {
                                expanded = if (provider in expanded) expanded - provider else expanded + provider
                            }
                        }
                    }
                    // The heading names the provider, unless a search has brought several together.
                    if (open) items(models, key = { "model-${it.variants.single().starKey}" }) { row(it, spansProviders) }
                }
                if (if (searching) matches.isEmpty() else byKey.isEmpty()) {
                    item("empty") {
                        LunaSheetEmpty(
                            if (searching) Glyphs.SearchX else Glyphs.Search,
                            if (searching) stringResource(Res.string.chat_model_no_match, needle) else stringResource(Res.string.chat_model_none),
                        )
                    }
                }
                modelCustomRows(candidate, canType = false, names, onType = {}) { pick ->
                    onSettings { it.copy(modelsUsage = it.modelsUsage.copy(customModels = it.modelsUsage.customModels.withCustomModel(pick, picker.catalog))) }
                    onPick(pick)
                }
                if (priced && !searching) item("prices") { ModelPricesNote() }
            }
            if (foot != null && !searching) item("foot") { foot() }
        }
    }
    if (!desktop && catalog != null) search()
}

/** A provider's name over its models, which stay folded until it is tapped; how many it has stands after it. */
@Composable
private fun ProviderHead(name: String, count: Int, open: Boolean, onToggle: () -> Unit) {
    val state = stringResource(if (open) Res.string.app_expanded else Res.string.app_collapsed)
    Row(
        Modifier.semantics { stateDescription = state }.sheetLine(onClick = onToggle),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            style = groupNameStyle,
            color = sectionInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Text("$count", style = Theme[typography][caption], color = Theme[colors][textMuted], maxLines = 1)
        UnstyledIcon(
            if (open) Glyphs.ChevronUp else Glyphs.ChevronDown,
            contentDescription = null, tint = Theme[colors][textMuted], modifier = Modifier.size(13.dp),
        )
    }
}
