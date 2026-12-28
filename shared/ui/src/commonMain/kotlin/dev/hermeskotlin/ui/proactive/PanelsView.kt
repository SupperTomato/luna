package dev.hermeskotlin.ui.proactive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.proactive.ProactivePanel
import dev.hermeskotlin.core.proactive.ProactivePanelItem
import dev.hermeskotlin.core.proactive.ProactivePanelSource
import dev.hermeskotlin.core.proactive.ProactivePanelsReader
import dev.hermeskotlin.core.proactive.ProactivePanelsResult
import dev.hermeskotlin.core.proactive.ProactiveSettings
import dev.hermeskotlin.core.proactive.ProactiveStore
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.LayoutDashboard
import dev.hermeskotlin.designsystem.icons.Pin
import dev.hermeskotlin.designsystem.icons.PinOff
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Settings2
import dev.hermeskotlin.ui.bots.RadioMark
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.inbox.LunaFeedEmpty
import dev.hermeskotlin.ui.inbox.LunaFeedInset
import dev.hermeskotlin.ui.inbox.LunaFeedSkeleton
import dev.hermeskotlin.ui.inbox.lunaFeedKey
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Home panels: what agents, skills and cron jobs publish (a figure with its trend, a list, a table, text or how far
 * something is), each with when it was updated. They stand on the page itself, figures in its serif, two to a line where
 * they fit. One can be pinned to the home-screen panel widget. Where they come from is chosen behind the head's key: the
 * home-dashboard plugin, a gateway folder, or a web address.
 */
@Composable
internal fun PanelsView(gateway: GatewayUrl, onBack: () -> Unit) {
    val reader = remember { proactiveKoin<ProactivePanelsReader>() } ?: return TodayUnavailable(TodayTab.Panels, onBack)
    val store = remember { proactiveKoin<ProactiveStore>() }
    val platform = remember { proactiveKoin<ProactivePlatform>() }
    val settingsStore = rememberProactiveSettingsStore()
    val settings = settingsStore?.settings?.collectAsState()?.value?.proactive ?: ProactiveSettings()
    val scope = rememberCoroutineScope()
    var result by remember(gateway) { mutableStateOf<ProactivePanelsResult?>(null) }
    var loads by remember { mutableIntStateOf(0) }
    var setup by remember { mutableStateOf(false) }
    LaunchedEffect(gateway, loads, settings.panelSource, settings.panelFolder, settings.panelUrl) {
        result = null
        val got = reader.read(gateway, settings.panelSource, settings.panelFolder, settings.panelUrl, store?.panelToken())
        result = got
        val pinned = (got as? ProactivePanelsResult.Loaded)?.panels?.firstOrNull { it.id == settings.pinnedPanel }
        if (pinned != null && store != null) {
            store.updateWidget { it.copy(panel = pinned, panelAt = proactiveNow()) }
            platform?.refreshWidgets()
        }
    }
    val loaded = result as? ProactivePanelsResult.Loaded
    TodaySubpage(
        TodayTab.Panels,
        onBack,
        subtitle = when (loaded?.from) {
            ProactivePanelSource.Plugin -> stringResource(Res.string.proactive_panels_from_plugin)
            ProactivePanelSource.Folder -> stringResource(Res.string.proactive_panels_from_folder, settings.panelFolder)
            ProactivePanelSource.Url -> stringResource(Res.string.proactive_panels_from_url)
            else -> stringResource(Res.string.luna_today_panels_detail)
        },
        scrolls = result == null || !loaded?.panels.isNullOrEmpty(),
        actions = {
            if (settingsStore != null) IconButton(Glyphs.Settings2, contentDescription = stringResource(Res.string.proactive_panels_source), onClick = { setup = true }, tint = Theme[colors][textSecondary])
            IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.proactive_refresh), onClick = { loads++ }, tint = Theme[colors][textSecondary])
        },
    ) {
        when (val r = result) {
            null -> LunaFeedSkeleton(cards = 2, rows = 2, inset = false)
            ProactivePanelsResult.NoSource -> LunaFeedEmpty(
                stringResource(Res.string.proactive_panels_none), stringResource(Res.string.proactive_panels_none_detail), icon = Glyphs.LayoutDashboard,
                action = if (settingsStore != null) ({ Button(stringResource(Res.string.proactive_panels_setup), onClick = { setup = true }) }) else null,
            )
            is ProactivePanelsResult.Failed -> LunaFeedEmpty(stringResource(Res.string.proactive_panels_failed, r.message), null, icon = Glyphs.CloudOff, error = true) {
                Button(stringResource(Res.string.proactive_retry), onClick = { loads++ }, variant = ButtonVariant.Secondary)
            }
            is ProactivePanelsResult.Loaded -> if (r.panels.isEmpty()) {
                LunaFeedEmpty(stringResource(Res.string.proactive_panels_empty), stringResource(Res.string.proactive_panels_none_detail), icon = Glyphs.LayoutDashboard)
            } else {
                PanelGrid(r.panels, settings.pinnedPanel, now = proactiveNow(), onPin = { panel ->
                    scope.launch {
                        val pin = if (settings.pinnedPanel == panel.id) null else panel.id
                        settingsStore?.update { it.copy(proactive = it.proactive.copy(pinnedPanel = pin)) }
                        store?.updateWidget { it.copy(panel = if (pin == null) null else panel, panelAt = proactiveNow()) }
                        platform?.refreshWidgets()
                    }
                })
            }
        }
    }
    if (settingsStore != null) BottomSheet(visible = setup, onDismiss = { setup = false }) {
        PanelSourceForm(settings, onSave = { change, token ->
            scope.launch {
                settingsStore.update { it.copy(proactive = change(it.proactive)) }
                if (token != null) store?.setPanelToken(token)
                setup = false
                loads++
            }
        })
    }
}

/** Keep each full-width panel in source order; only neighbouring numbers may share a line. */
internal fun panelRows(panels: List<ProactivePanel>, columns: Int): List<List<ProactivePanel>> = buildList {
    var start = 0
    while (start < panels.size) {
        var end = start + 1
        if (panels[start].kind == "stat") {
            while (end < panels.size && end - start < columns && panels[end].kind == "stat") end++
        }
        add(panels.subList(start, end))
        start = end
    }
}

/** The panels one under another on the page, figures beside each other as far as there is room for them. */
@Composable
internal fun PanelGrid(panels: List<ProactivePanel>, pinned: String?, now: Long, onPin: (ProactivePanel) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth / (FIGURE_COLUMN * LocalDensity.current.fontScale.coerceAtLeast(1f))).toInt().coerceIn(1, 4)
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            for (line in panelRows(panels, columns)) {
                Row(Modifier.fillMaxWidth()) {
                    for (panel in line) key(panel.id) { PanelPart(panel, pinned == panel.id, now, onPin, Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** The least width a figure has to itself beside another. */
private val FIGURE_COLUMN = 160.dp

/**
 * One panel: its name with the key that pins it, what it holds, and in quiet lines what else is known of it, that it is
 * stale among them. One with a link opens it.
 */
@Composable
private fun PanelPart(panel: ProactivePanel, pinned: Boolean, now: Long, onPin: (ProactivePanel) -> Unit, modifier: Modifier) {
    val links = LocalUriHandler.current
    val url = panel.url
    // Over a figure in the serif the name is set quieter than it.
    val figure = panel.kind == "stat" || panel.kind == "progress"
    Column((if (url != null) modifier.lunaFeedKey({ runCatching { links.openUri(url) } }, label = stringResource(Res.string.sessions_open)) else modifier).padding(bottom = 8.dp)) {
        // The key's glyph stands on the margin, its target reaches past it.
        Row(Modifier.fillMaxWidth().padding(start = LunaFeedInset), verticalAlignment = Alignment.CenterVertically) {
            if (figure) Text(panel.title, style = Theme[typography][eyebrow], color = Theme[colors][textSecondary], modifier = Modifier.weight(1f).semantics { heading() })
            else SectionLabel(panel.title, Modifier.weight(1f))
            IconButton(
                if (pinned) Glyphs.PinOff else Glyphs.Pin,
                contentDescription = stringResource(if (pinned) Res.string.proactive_panels_unpin else Res.string.proactive_panels_pin),
                onClick = { onPin(panel) },
                iconSize = 18.dp,
                tint = Theme[colors][if (pinned) accentText else textMuted],
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = LunaFeedInset), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // A word stands beside its figure; more than that goes under it.
            val unit = panel.unit?.takeIf { panel.kind == "stat" }
            val short = unit?.takeIf { it.length <= UNIT_BESIDE }
            when (panel.kind) {
                "stat" -> PanelFigure(panel.value.orEmpty(), short)
                "progress" -> {
                    val far = panel.progress ?: 0.0
                    PanelFigure(stringResource(Res.string.moon_feed_percent, (far * 100).roundToInt()), null)
                    FarLine(far.toFloat())
                }
                "list" -> PanelList(panel.items)
                "table" -> PanelTable(panel.columns, panel.rows)
                else -> Text(panel.text.orEmpty(), style = Theme[typography][body], color = Theme[colors][text])
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                val said = listOfNotNull(unit.takeIf { short == null }, panel.trend?.trim()?.takeIf { panel.kind == "stat" }, panel.subtitle)
                if (said.isNotEmpty()) Text(said.joinToString(", "), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                val known = listOfNotNull(
                    panel.updatedAt.takeIf { it > 0 }?.let { stringResource(Res.string.proactive_panels_updated, messageTime(it / 1000.0, uses24HourClock())) },
                    stringResource(Res.string.proactive_panels_stale).takeIf { panel.stale(now) },
                    panel.source,
                    panel.profile,
                )
                if (known.isNotEmpty()) Text(known.joinToString(", "), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
        }
    }
}

private const val UNIT_BESIDE = 10

/** A panel's figure in the page's serif, set smaller rather than cut where it is long, with its [unit] on the same line. */
@Composable
private fun PanelFigure(value: String, unit: String?) {
    val figure = Theme[typography][display]
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(
            value,
            style = figure.copy(color = Theme[colors][text], fontFeatureSettings = "tnum, lnum"),
            overflow = TextOverflow.Ellipsis,
            // A number stays in one piece; words may take a second line.
            maxLines = if (' ' in value.trim()) 2 else 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = figure.fontSize),
            modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
        )
        if (unit != null) Text(unit, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], singleLine = true, modifier = Modifier.alignByBaseline())
    }
}

/** How [far] something is, as a thin line that fills. */
@Composable
private fun FarLine(far: Float) {
    Box(Modifier.fillMaxWidth().height(3.dp).background(Theme[colors][surface3], CircleShape)) {
        Box(Modifier.fillMaxWidth(far).fillMaxHeight().background(Theme[colors][accent], CircleShape))
    }
}

/** A list's items, each with its value at the line's end. */
@Composable
private fun PanelList(items: List<ProactivePanelItem>) = FirstOf(items, LIST_FIRST) { item ->
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(item.label, style = Theme[typography][body], color = Theme[colors][text], modifier = Modifier.weight(1f).alignByBaseline())
        item.value?.let {
            Text(it, style = Theme[typography][body].copy(fontFeatureSettings = "tnum"), color = Theme[colors][textSecondary], textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 180.dp).alignByBaseline())
        }
    }
}

/** A table's rows under what its columns are, figures at their column's end; one too wide for the page as a line for each row, its cells named. */
@Composable
private fun PanelTable(columns: List<String>, rows: List<List<String>>) {
    val wide = maxOf(columns.size, rows.maxOfOrNull { it.size } ?: 0) > TABLE_MOST
    val figures = remember(rows) { figureColumns(rows) }
    if (!wide && columns.isNotEmpty()) TableLine(columns, figures, head = true)
    FirstOf(rows, TABLE_FIRST) { row ->
        if (!wide) TableLine(row, figures, head = false) else Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(row.firstOrNull().orEmpty(), style = Theme[typography][body], color = Theme[colors][text])
            val rest = row.drop(1).mapIndexedNotNull { i, cell -> if (cell.isBlank()) null else listOfNotNull(columns.getOrNull(i + 1)?.ifBlank { null }, cell).joinToString(" ") }
            if (rest.isNotEmpty()) Text(rest.joinToString(", "), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
    }
}

@Composable
private fun TableLine(cells: List<String>, figures: Set<Int>, head: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = if (head) 0.dp else 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        cells.forEachIndexed { i, cell ->
            Text(
                cell,
                style = if (head) Theme[typography][caption] else Theme[typography][bodySmall].copy(fontFeatureSettings = "tnum"),
                color = Theme[colors][if (head) textTertiary else if (i == 0) text else textSecondary],
                textAlign = if (i in figures) TextAlign.End else TextAlign.Start,
                modifier = Modifier.weight(1f).alignByBaseline(),
            )
        }
    }
}

/** Which columns of [rows] hold nothing but figures, such as "412 GB", "+3%" or "14:05". */
internal fun figureColumns(rows: List<List<String>>): Set<Int> = (0 until (rows.maxOfOrNull { it.size } ?: 0)).filterTo(mutableSetOf()) { column ->
    val cells = rows.mapNotNull { row -> row.getOrNull(column)?.trim()?.ifEmpty { null } }
    cells.isNotEmpty() && cells.all { Figure.matches(it) }
}

/** A sign and a currency's mark if any, digits, and a short unit after them. */
private val Figure = Regex("""[+\-−]?[^\w\s]?\d[\d.,:\s]*\S{0,4}""")

/** The [first] few of [items], and the rest once asked for. */
@Composable
private fun <T> FirstOf(items: List<T>, first: Int, line: @Composable (T) -> Unit) {
    var whole by remember(items) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        for (item in if (whole) items else items.take(first)) line(item)
        if (items.size > first) Button(
            stringResource(if (whole) Res.string.chat_show_less else Res.string.chat_show_all), onClick = { whole = !whole }, variant = ButtonVariant.Ghost, size = ButtonSize.Small,
            // Its words stand under the lines' own.
            modifier = Modifier.offset(x = -ButtonSize.Small.horizontalPadding).heightIn(min = MinTouchTarget),
        )
    }
}

private const val LIST_FIRST = 8
private const val TABLE_FIRST = 6
private const val TABLE_MOST = 4

/** Where the panels come from, in a sheet: one of four sources with what it needs, saved together. */
@Composable
private fun ColumnScope.PanelSourceForm(settings: ProactiveSettings, onSave: ((ProactiveSettings) -> ProactiveSettings, String?) -> Unit) {
    var source by remember { mutableStateOf(settings.panelSource) }
    val folder = remember { TextFieldState(settings.panelFolder) }
    val url = remember { TextFieldState(settings.panelUrl) }
    val token = remember { TextFieldState() }
    SheetHeader(stringResource(Res.string.proactive_panels_source))
    Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
        Column(Modifier.selectableGroup()) {
            SourceOption(stringResource(Res.string.proactive_panels_auto), source == ProactivePanelSource.Auto) { source = ProactivePanelSource.Auto }
            SourceOption(stringResource(Res.string.proactive_panels_plugin), source == ProactivePanelSource.Plugin) { source = ProactivePanelSource.Plugin }
            SourceOption(stringResource(Res.string.proactive_panels_folder), source == ProactivePanelSource.Folder) { source = ProactivePanelSource.Folder }
            SourceOption(stringResource(Res.string.proactive_panels_url), source == ProactivePanelSource.Url) { source = ProactivePanelSource.Url }
        }
        Column(Modifier.padding(horizontal = SheetGutter, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (source == ProactivePanelSource.Auto || source == ProactivePanelSource.Folder) {
                TextField(folder, label = stringResource(Res.string.proactive_panels_folder_label))
            }
            if (source == ProactivePanelSource.Url) {
                TextField(url, label = stringResource(Res.string.proactive_panels_url_label), placeholder = "https://")
                TextField(token, label = stringResource(Res.string.proactive_panels_token_label), password = true, supportingText = stringResource(Res.string.proactive_panels_token_detail))
            }
        }
    }
    Button(
        stringResource(Res.string.proactive_save),
        onClick = {
            val typedToken = token.text.toString().takeIf { it.isNotBlank() }
            onSave({ it.copy(panelSource = source, panelFolder = folder.text.toString().trim().ifBlank { it.panelFolder }, panelUrl = url.text.toString().trim()) }, typedToken)
        },
        modifier = Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 4.dp, bottom = 16.dp),
    )
}

/** One place the panels can come from. */
@Composable
private fun SourceOption(name: String, picked: Boolean, onPick: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = SheetGutter - LunaFeedInset)
            .clip(shape)
            .handCursor()
            .selectable(picked, interactionSource = null, indication = rememberHoverIndication(Theme[colors][text], shape), role = Role.RadioButton, onClick = onPick)
            .heightIn(min = 52.dp)
            .padding(horizontal = LunaFeedInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = lunaRowWords, color = Theme[colors][text], modifier = Modifier.weight(1f))
        RadioMark(picked)
    }
}
