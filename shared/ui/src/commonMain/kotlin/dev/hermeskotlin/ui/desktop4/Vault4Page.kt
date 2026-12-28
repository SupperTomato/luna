package dev.hermeskotlin.ui.desktop4

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.desktop4.Vault4Files
import dev.hermeskotlin.core.desktop4.Vault4Index
import dev.hermeskotlin.core.desktop4.Vault4Note
import dev.hermeskotlin.core.desktop4.Vault4Scan
import dev.hermeskotlin.core.desktop4.vault4Gateway
import dev.hermeskotlin.core.desktop4.vault4LinkHref
import dev.hermeskotlin.core.desktop4.vault4LinkTarget
import dev.hermeskotlin.core.desktop4.vault4OpenLink
import dev.hermeskotlin.core.desktop4.vault4PreviewMarkdown
import dev.hermeskotlin.core.files.FilesManagerApi
import dev.hermeskotlin.core.files.GatewayFolders
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.LocalFileLinks
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.Toast
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.icons.BookOpen
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.CircleCheck
import dev.hermeskotlin.designsystem.icons.FilePlus
import dev.hermeskotlin.designsystem.icons.FolderOpen
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.List as ListIcon
import dev.hermeskotlin.designsystem.icons.Maximize2
import dev.hermeskotlin.designsystem.icons.PencilLine
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.Waypoints
import dev.hermeskotlin.designsystem.icons.ZoomIn
import dev.hermeskotlin.designsystem.icons.ZoomOut
import dev.hermeskotlin.designsystem.lunaSeriesTints
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.workspace.DangerWords
import dev.hermeskotlin.ui.workspace.LineWord
import dev.hermeskotlin.ui.workspace.PartName
import dev.hermeskotlin.ui.workspace.WordKey
import dev.hermeskotlin.ui.workspace.WordLine
import dev.hermeskotlin.ui.workspace.rowPress
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The notes vault page for [gateway]: picks the folder, then shows the graph, the notes and the open note. */
@Composable
internal fun Vault4Page(gateway: String, profile: String?) {
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val store = remember(koin) { runCatching { koin?.getOrNull<SettingsStore>() }.getOrNull() }
    val files = remember(koin, gateway, profile) {
        runCatching {
            val url = GatewayUrl.parseOrNull(gateway) ?: return@runCatching null
            val folders = koin?.getOrNull<GatewayFolders>() ?: return@runCatching null
            val media = koin?.getOrNull<MediaApi>() ?: return@runCatching null
            val manager = koin?.getOrNull<FilesManagerApi>() ?: return@runCatching null
            Vault4Files(vault4Gateway(folders, media, manager, url, profile))
        }.getOrNull()
    }
    val scope = rememberCoroutineScope()
    val model = remember(files) { Vault4Model(files, scope) }
    val saved = store?.settings?.collectAsState()?.value?.desktop4?.vaultFolder.orEmpty()
    // Settings load after the page opens: the saved folder is read once it's there.
    LaunchedEffect(model, saved) { if (saved.isNotBlank() && model.scan == null && !model.loading) model.open(saved) }
    Vault4Screen(model, onOpenFolder = { folder ->
        store?.update { it.copy(desktop4 = it.desktop4.copy(vaultFolder = folder.trim())) }
        model.open(folder)
    })
}

/**
 * The page drawn from [model] (also for the snapshots, with a model filled from invented notes). On a phone an open note
 * is the page itself, its name for a title and Back to the vault; in a wide window it stands beside the list or the graph.
 */
@Composable
internal fun Vault4Screen(model: Vault4Model, onOpenFolder: (String) -> Unit) {
    var picking by remember(model) { mutableStateOf(false) }
    val scan = model.scan
    val window = LocalWindowInfo.current.containerSize
    // A short window (the cover screen) gives the notes the room the folder and the counts would take.
    val compact = with(LocalDensity.current) { window.height.toDp() } < 480.dp
    val wide = with(LocalDensity.current) { window.width.toDp() } >= VAULT4_WIDE
    val alone = model.note?.takeIf { !wide && !picking }
    val askNewNote = {
        model.nameField.setTextAndPlaceCursorAtEnd("")
        model.ask = Vault4Ask.New
    }
    PlatformBackHandler(enabled = alone != null) { model.select(null) }
    Box(Modifier.fillMaxSize()) {
        Desktop4Scaffold(
            alone?.name ?: stringResource(Res.string.d4_vault_title),
            subtitle = if (alone != null) alone.folder.ifEmpty { null } else scan?.takeIf { it.root.isNotEmpty() && !picking }?.let { vault4Counts(it, model.index) },
            maxWidth = if (alone != null) VAULT4_READING else 1200.dp,
            scroll = false,
            onBack = if (alone != null) ({ model.select(null) }) else Desktop4Pages::close,
            actions = {
                if (alone != null) Vault4EditKey(model, alone)
                else if (scan != null && !picking) {
                    // On the cover screen the Graph / Notes switch is this one button, leaving the notes the room.
                    if (compact && scan.notes.isNotEmpty()) {
                        val graph = model.tab == Vault4Tab.Graph
                        IconButton(
                            if (graph) Glyphs.ListIcon else Glyphs.Waypoints,
                            stringResource(if (graph) Res.string.d4_vault_tab_notes else Res.string.d4_vault_tab_graph),
                            onClick = { model.tab = if (graph) Vault4Tab.Notes else Vault4Tab.Graph },
                        )
                    }
                    IconButton(Glyphs.FilePlus, stringResource(Res.string.d4_vault_new), onClick = askNewNote)
                    if (model.loading) Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) { Spinner(Modifier.size(18.dp)) }
                    else IconButton(Glyphs.RefreshCw, stringResource(Res.string.d4_vault_refresh), onClick = { model.open(model.folder) })
                    IconButton(Glyphs.FolderOpen, stringResource(Res.string.d4_vault_change), onClick = { picking = true })
                }
            },
        ) {
            // What fills the page has margins of its own, from the page's sides.
            val whole = Modifier.weight(1f).reach(PageCardSide, PageCardSide)
            val index = model.index
            when {
                scan == null && !model.loading || picking -> Vault4FolderPicker(model.folder) { folder ->
                    picking = false
                    onOpenFolder(folder)
                }
                scan == null || index == null -> Box(whole) { ListSkeleton() }
                scan.problem != null -> Box(whole) {
                    EmptyState(
                        Glyphs.FolderOpen,
                        stringResource(Res.string.sessions_couldnt_load),
                        stringResource(Res.string.d4_vault_problem, scan.detail ?: scan.problem?.name.orEmpty()),
                        error = true,
                    ) { Button(stringResource(Res.string.d4_vault_change), onClick = { picking = true }) }
                }
                index.notes.isEmpty() -> Box(whole) { Vault4Empty(askNewNote, onChangeFolder = { picking = true }) }
                alone != null -> Vault4NotePane(model, index, alone, titled = false, Modifier.weight(1f))
                wide -> Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) { Vault4Browse(model, index) }
                    val note = model.note
                    if (note != null) Vault4NotePane(model, index, note, titled = true, Modifier.weight(1.1f).fillMaxHeight())
                    else Box(Modifier.weight(1.1f).fillMaxHeight()) { EmptyState(Glyphs.BookOpen, stringResource(Res.string.d4_vault_pick), body = "") }
                }
                else -> Vault4Browse(model, index, tabs = !compact)
            }
        }
        Vault4Said(model, Modifier.align(Alignment.BottomCenter))
    }
    Vault4Dialogs(model)
}

/** From this window width on, the open note stands beside the others. */
private val VAULT4_WIDE = 784.dp

/** A line of a note is no longer than one reads with ease. */
private val VAULT4_READING = 640.dp

/** "9 notes, 11 links in ~/Notes", and that not all of them are here when a vault holds more than is read. */
@Composable
private fun vault4Counts(scan: Vault4Scan, index: Vault4Index?): String {
    if (index == null) return scan.root
    val counts = listOfNotNull(
        pluralStringResource(Res.plurals.moon_workspace_notes, index.notes.size, index.notes.size),
        pluralStringResource(Res.plurals.moon_workspace_links, index.linkedPairs, index.linkedPairs),
        stringResource(Res.string.d4_vault_capped, index.notes.size).takeIf { scan.capped },
    ).joinToString(", ")
    return stringResource(Res.string.moon_workspace_vault_in, counts, scan.root)
}

@Composable
private fun Vault4FolderPicker(current: String, onOpen: (String) -> Unit) {
    val field = remember { TextFieldState(current.ifBlank { "~/" }) }
    Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = PageGutter - PageCardSide, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        TextField(
            field,
            label = stringResource(Res.string.d4_vault_folder_label),
            placeholder = "~/Notes",
            supportingText = stringResource(Res.string.d4_vault_folder_hint),
            leadingIcon = Glyphs.FolderOpen,
            onKeyboardAction = { onOpen(field.text.toString()) },
        )
        Button(
            stringResource(Res.string.d4_vault_open), onClick = { onOpen(field.text.toString()) }, modifier = Modifier.fillMaxWidth(),
            size = ButtonSize.Large, enabled = field.text.isNotBlank(),
        )
    }
}

/** A folder without a note in it: that it is one, rather than an empty graph, and the two ways on from there. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Vault4Empty(onNewNote: () -> Unit, onChangeFolder: () -> Unit) {
    EmptyState(Glyphs.Waypoints, stringResource(Res.string.obsidian_desktop_vault_empty), stringResource(Res.string.obsidian_desktop_vault_empty_detail)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(stringResource(Res.string.d4_vault_new), onClick = onNewNote)
            Button(stringResource(Res.string.d4_vault_change), onClick = onChangeFolder, variant = ButtonVariant.Secondary)
        }
    }
}

/** For a moment, what the last change came to: over the page's foot, wherever in the vault it was made. */
@Composable
private fun Vault4Said(model: Vault4Model, modifier: Modifier) {
    val notice = model.notice ?: return
    LaunchedEffect(notice) {
        delay(6_000)
        if (model.notice == notice) model.notice = null
    }
    val failed = notice.kind.name.endsWith("Failed") || notice.kind == Vault4Notice.Kind.Exists ||
        notice.kind == Vault4Notice.Kind.BadName || notice.kind == Vault4Notice.Kind.TooLarge || notice.kind == Vault4Notice.Kind.RenameSkipped
    Toast(
        vault4NoticeText(notice),
        modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(PageCardSide),
        icon = if (failed) Glyphs.CircleAlert else Glyphs.CircleCheck,
    )
}

/** The vault's two faces as words, and the one picked under them in the rest of the page. */
@Composable
private fun ColumnScope.Vault4Browse(model: Vault4Model, index: Vault4Index, tabs: Boolean = true) {
    if (tabs) {
        val graph = stringResource(Res.string.d4_vault_tab_graph)
        val notes = stringResource(Res.string.d4_vault_tab_notes)
        WordLine(
            Vault4Tab.entries.map { if (it == Vault4Tab.Graph) LineWord(it.name, graph) else LineWord(it.name, notes, index.notes.size) },
            picked = model.tab.name,
            onPick = { model.tab = Vault4Tab.valueOf(it) },
            gutter = PageGutter - PageCardSide,
        )
    }
    when (model.tab) {
        Vault4Tab.Graph -> Vault4GraphCard(index, model.positions, model.selected, onSelect = model::select, modifier = Modifier.weight(1f))
        Vault4Tab.Notes -> Vault4NoteList(index, model.search, model.selected, onSelect = model::select, modifier = Modifier.weight(1f))
    }
}

/** The graph on the page's own ground, with the keys that zoom it in its corner and its folders' colours under it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Vault4GraphCard(
    index: Vault4Index,
    positions: List<Pair<Float, Float>>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by remember(index) { mutableStateOf(1f) }
    var offset by remember(index) { mutableStateOf(Offset.Zero) }
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Vault4Graph(index, positions, selected, onSelect, scale, offset, onTransform = { s, o -> scale = s; offset = o }, modifier = Modifier.fillMaxSize())
            Row(Modifier.align(Alignment.BottomEnd)) {
                IconButton(Glyphs.ZoomOut, stringResource(Res.string.d4_vault_zoom_out), onClick = { scale = (scale / 1.3f).coerceAtLeast(0.4f) })
                IconButton(Glyphs.ZoomIn, stringResource(Res.string.d4_vault_zoom_in), onClick = { scale = (scale * 1.3f).coerceAtMost(6f) })
                IconButton(Glyphs.Maximize2, stringResource(Res.string.d4_vault_fit), onClick = { scale = 1f; offset = Offset.Zero })
            }
        }
        if (index.regions.size > 1) {
            val tints = lunaSeriesTints.map { Theme[colors][it] }
            FlowRow(
                Modifier.padding(horizontal = PageGutter - PageCardSide, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                index.regions.forEachIndexed { i, region ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Box(Modifier.size(9.dp).background(tints[i % tints.size], CircleShape))
                        Text(region.ifEmpty { stringResource(Res.string.d4_vault_top) }, style = Theme[typography][caption], color = Theme[colors][textTertiary])
                    }
                }
            }
        }
    }
}

/**
 * Notes as small moons in their top folder's colour, lit from the upper left and larger the more links they have, with
 * hairlines for the links; the open note and its links in the page's light. Drag to move, pinch to zoom, tap a moon to
 * open its note. Adapted from mr-september/hermes-plexus (MIT) src/graph-view.tsx.
 */
@Composable
internal fun Vault4Graph(
    index: Vault4Index,
    positions: List<Pair<Float, Float>>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    scale: Float,
    offset: Offset,
    onTransform: (Float, Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tints = lunaSeriesTints.map { Theme[colors][it] }
    val accentColor = Theme[colors][accent]
    val edgeColor = Theme[colors][strokeStrong]
    val labelColor = Theme[colors][textSecondary]
    val ground = Theme[colors][background]
    val shade = remember(tints, ground) { tints.map { lerp(it, ground, MOON_SHADE) } }
    val labelStyle = Theme[typography][caption]
    val measurer = rememberTextMeasurer()
    val near = remember(index, selected) { selected?.let { (index.outgoing(it) + index.backlinks(it) + it).toSet() }.orEmpty() }
    val labelled = remember(index, selected) {
        if (index.notes.size <= 40) index.notes.indices.toSet()
        else index.notes.indices.sortedByDescending { index.degree[it] }.take(24).toSet() + near
    }
    val regionOf = remember(index) { index.notes.map { index.regions.indexOf(it.region).coerceAtLeast(0) } }
    val currentScale by rememberUpdatedState(scale)
    val currentOffset by rememberUpdatedState(offset)
    Canvas(
        modifier.clipToBounds()
            .pointerInput(index) {
                detectTransformGestures { _, pan, zoom, _ ->
                    onTransform((currentScale * zoom).coerceIn(0.4f, 6f), currentOffset + pan)
                }
            }
            .pointerInput(index, positions) {
                detectTapGestures { tap ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val center = Offset(w / 2, h / 2)
                    var best: Int? = null
                    var bestDistance = 28.dp.toPx()
                    positions.forEachIndexed { i, (x, y) ->
                        val p = (Offset(x * w, y * h) - center) * currentScale + center + currentOffset
                        val d = (p - tap).getDistance()
                        if (d < bestDistance) {
                            bestDistance = d
                            best = i
                        }
                    }
                    best?.let(onSelect)
                }
            },
    ) {
        if (positions.size != index.notes.size) return@Canvas
        val center = Offset(size.width / 2, size.height / 2)
        fun at(i: Int) = (Offset(positions[i].first * size.width, positions[i].second * size.height) - center) * scale + center + offset
        fun radius(i: Int) = (3.5f + sqrt(index.degree[i].toFloat()) * 1.7f).coerceAtMost(11f).dp.toPx()
        for ((a, b) in index.edges) {
            val lit = selected != null && (a == selected || b == selected)
            drawLine(if (lit) accentColor.fade(0.8f) else if (selected == null) edgeColor else edgeColor.fade(0.6f), at(a), at(b), strokeWidth = 1.dp.toPx())
        }
        for (i in index.notes.indices) {
            val r = radius(i)
            val p = at(i)
            val away = selected != null && i !in near
            val tint = regionOf[i] % tints.size
            // The dark side first, then the lit face set toward the light over it.
            drawCircle(shade[tint], r, p)
            val face = if (i == selected) accentColor else tints[tint]
            drawCircle(if (away) face.fade(0.45f) else face, r * 0.84f, p - Offset(r * 0.13f, r * 0.13f))
            if (i == selected) drawCircle(accentColor.fade(0.4f), r + 5.dp.toPx(), p, style = Stroke(1.dp.toPx()))
        }
        val pad = 3.dp.toPx()
        for (i in labelled) {
            val name = index.notes[i].name.let { if (it.length > 28) it.take(27) + "…" else it }
            val away = selected != null && i !in near
            val layout = measurer.measure(name, labelStyle.copy(color = if (i == selected) accentColor else if (away) labelColor.fade(0.6f) else labelColor))
            val p = at(i)
            val topLeft = Offset(p.x - layout.size.width / 2f, p.y + radius(i) + pad)
            // The page's own ground under the name, so the lines crossing it don't strike it through.
            drawRoundRect(
                ground.fade(0.85f), topLeft = Offset(topLeft.x - pad, topLeft.y - pad / 2),
                size = Size(layout.size.width + pad * 2, layout.size.height + pad), cornerRadius = CornerRadius(pad * 2, pad * 2),
            )
            drawText(layout, topLeft = topLeft)
        }
    }
}

/** How far a small moon's dark side goes toward the ground behind it. */
private const val MOON_SHADE = 0.62f

/**
 * The notes as a ledger, by name: the letter each run of names starts with in the column on the left, then the name, its
 * folder and how many notes link to it. Narrowed by the search over them.
 */
@Composable
internal fun Vault4NoteList(index: Vault4Index, search: TextFieldState, selected: Int?, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val query = search.text.toString().trim().lowercase()
    val shown = remember(index, query) {
        index.notes.indices.filter { query.isEmpty() || query in index.notes[it].name.lowercase() || query in index.notes[it].folder.lowercase() }
            .sortedBy { index.notes[it].name.lowercase() }
    }
    val letters = remember(shown) { vault4IndexLetters(shown.map { index.notes[it].name }) }
    // Counted once for the whole list, not for each row that comes into view.
    val linked = remember(index) { index.edges.groupBy({ it.second }, { it.first }).mapValues { it.value.distinct().size } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextField(search, placeholder = stringResource(Res.string.d4_vault_search), leadingIcon = Glyphs.Search, clearable = true)
        if (shown.isEmpty()) {
            Text(
                stringResource(Res.string.sessions_no_matches), style = Theme[typography][body], color = Theme[colors][textSecondary],
                modifier = Modifier.padding(horizontal = PageGutter - PageCardSide, vertical = 12.dp),
            )
            return@Column
        }
        val list = rememberLazyListState()
        val shape = RoundedCornerShape(Theme[radii][radiusMedium])
        val press = rowPress(shape)
        ScrollbarBox(list, Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(shown, key = { _, i -> index.notes[i].path }) { row, i ->
                    val note = index.notes[i]
                    val links = linked[i] ?: 0
                    LedgerRow(
                        letters[row],
                        note.name,
                        Modifier
                            .clip(shape)
                            .then(if (i == selected) Modifier.background(Theme[colors][surface2]) else Modifier)
                            .handCursor()
                            .clickable(interactionSource = null, indication = press, role = Role.Button) { onSelect(i) },
                        detail = listOfNotNull(
                            note.folder.ifEmpty { null },
                            if (links > 0) pluralStringResource(Res.plurals.moon_workspace_link_here, links, links) else null,
                        ).joinToString(", ").ifEmpty { null },
                        gutter = PageGutter - PageCardSide,
                    )
                }
            }
        }
    }
}

/** The letter each of [names], sorted, comes under: said once, by the first of them. Digits and signs share one mark. */
internal fun vault4IndexLetters(names: List<String>): List<String> {
    var last = ""
    return names.map { name ->
        // A capital can be two letters long (ß): the column has room for one.
        val first = name.trimStart().take(1).uppercase().take(1)
        val letter = if (first.isNotEmpty() && first.first().isLetter()) first else "#"
        if (letter == last) "" else letter.also { last = it }
    }
}

/** Edit, or back to reading: one key that says which. Off for a note the gateway sent only the start of. */
@Composable
private fun Vault4EditKey(model: Vault4Model, note: Vault4Note) {
    if (model.editing) IconButton(Glyphs.BookOpen, stringResource(Res.string.d4_vault_read), onClick = model::stopEditing)
    else IconButton(Glyphs.PencilLine, stringResource(Res.string.d4_vault_edit), onClick = model::startEditing, enabled = !note.truncated)
}

/**
 * The open note as a page of a book: its title in the serif where the page over it doesn't have it ([titled]), its text at
 * reading width, then the notes it links to and those that link to it, and last what can be done with the file. Edited,
 * it is one field, with the notes a `[[` may name over it and Save at the foot.
 */
@Composable
internal fun Vault4NotePane(model: Vault4Model, index: Vault4Index, note: Vault4Note, titled: Boolean, modifier: Modifier = Modifier) {
    val i = model.selected ?: return
    val side = Modifier.fillMaxWidth().padding(horizontal = PageGutter - PageCardSide)
    Column(modifier.widthIn(max = VAULT4_READING)) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScrollWithBar().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            if (titled) {
                Row(side, verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(note.name, style = Theme[typography][title], color = Theme[colors][textColor], modifier = Modifier.semantics { heading() })
                        if (note.folder.isNotEmpty()) Text(note.folder, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                    }
                    Vault4EditKey(model, note)
                }
            }
            if (note.truncated) Text(stringResource(Res.string.d4_vault_read_only), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = side)
            if (model.editing) {
                Vault4Completion(model, index, side)
                TextField(model.draft, singleLine = false, maxLines = 40, modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp))
            } else {
                // The note's own text as Markdown, its title line left out when it repeats the name above, and its
                // [[links]] as links that open the note they name here (or say nothing for one not in the vault).
                val preview = remember(note.text, note.name) {
                    runCatching { vault4PreviewMarkdown(vault4WithoutTitle(note.text, note.name).take(200_000), ::vault4LinkHref) }.getOrDefault(note.text)
                }
                CompositionLocalProvider(
                    LocalFileLinks provides { uri -> vault4LinkTarget(uri)?.let { index.resolve(it, from = i) }?.let(model::follow) },
                ) {
                    Box(side) { MarkdownText(preview) }
                }
                Vault4Links(stringResource(Res.string.d4_vault_links), index.outgoing(i), index, model::follow, side, missing = index.unresolved[i].orEmpty())
                Vault4Links(stringResource(Res.string.d4_vault_backlinks), index.backlinks(i), index, model::follow, side)
            }
            Vault4FileWords(model, note, side)
        }
        if (model.editing) {
            Button(
                stringResource(Res.string.d4_vault_save), onClick = { model.save() }, modifier = side.padding(top = 8.dp),
                size = ButtonSize.Large, enabled = model.dirty, loading = model.saving,
            )
        }
    }
}

/** Rename and Delete at the end of a note, as quiet words. Each only opens its question. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Vault4FileWords(model: Vault4Model, note: Vault4Note, modifier: Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(28.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        WordKey(stringResource(Res.string.d4_vault_rename), onClick = {
            model.nameField.setTextAndPlaceCursorAtEnd(note.name)
            model.ask = Vault4Ask.Rename
        })
        DangerWords(stringResource(Res.string.d4_vault_delete), onClick = { model.ask = Vault4Ask.Delete })
    }
}

/** While a `[[` is open before the cursor, the notes it may name, to finish the link with one tap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Vault4Completion(model: Vault4Model, index: Vault4Index, modifier: Modifier) {
    val text = model.draft.text.toString()
    val cursor = model.draft.selection.start.coerceIn(0, text.length)
    val typed = remember(text, cursor) { vault4OpenLink(text.substring(0, cursor)) } ?: return
    val options = remember(index, typed) { index.complete(typed) }
    if (options.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(Res.string.d4_vault_complete), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                Chip(option.name, selected = false, onClick = {
                    model.draft.edit { replace(cursor - typed.length, cursor, option.name + "]]") }
                })
            }
        }
    }
}

/** The notes on one side of a link, as links in a row of words, and the names no note answers to ([missing]). Nothing when there are none. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Vault4Links(name: String, notes: List<Int>, index: Vault4Index, onFollow: (Int) -> Unit, modifier: Modifier, missing: List<String> = emptyList()) {
    if (notes.isEmpty() && missing.isEmpty()) return
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val press = rowPress(shape)
    Column(modifier) {
        PartName(name, count = notes.size.takeIf { it > 0 })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            notes.forEach { n ->
                Box(
                    Modifier.heightIn(min = MinTouchTarget).clip(shape).handCursor().clickable(interactionSource = null, indication = press, role = Role.Button) { onFollow(n) },
                    contentAlignment = Alignment.Center,
                ) { Text(index.notes[n].name, style = Theme[typography][body].copy(fontWeight = FontWeight.Medium), color = Theme[colors][accentText]) }
            }
        }
        if (missing.isNotEmpty()) {
            Text(
                stringResource(Res.string.d4_vault_missing, missing.take(12).joinToString(", ")), style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary], modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** The page's questions: reload or overwrite, delete, rename, a new note, dropping edits. */
@Composable
private fun Vault4Dialogs(model: Vault4Model) {
    val ask = model.ask
    val cancel = stringResource(Res.string.d4_vault_cancel)
    Dialog(
        visible = ask == Vault4Ask.Conflict,
        onDismissRequest = { model.ask = null },
        title = stringResource(Res.string.d4_vault_conflict_title),
        message = stringResource(Res.string.d4_vault_conflict_body),
        actions = {
            Button(cancel, onClick = { model.ask = null }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.d4_vault_reload), onClick = model::reload, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
            Button(stringResource(Res.string.d4_vault_overwrite), onClick = { model.save(force = true) }, variant = ButtonVariant.Danger, size = ButtonSize.Small)
        },
    )
    Dialog(
        visible = ask == Vault4Ask.Delete,
        onDismissRequest = { model.ask = null },
        title = stringResource(Res.string.d4_vault_delete_title),
        message = stringResource(Res.string.d4_vault_delete_body, model.note?.name.orEmpty()),
        actions = {
            Button(cancel, onClick = { model.ask = null }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.d4_vault_delete), onClick = model::delete, variant = ButtonVariant.Danger, size = ButtonSize.Small)
        },
    )
    Dialog(
        visible = ask == Vault4Ask.Rename || ask == Vault4Ask.New,
        onDismissRequest = { model.ask = null },
        title = stringResource(if (ask == Vault4Ask.New) Res.string.d4_vault_new_title else Res.string.d4_vault_rename_title),
        message = if (ask == Vault4Ask.Rename) stringResource(Res.string.d4_vault_rename_body) else null,
        actions = {
            Button(cancel, onClick = { model.ask = null }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(
                stringResource(if (ask == Vault4Ask.New) Res.string.d4_vault_create else Res.string.d4_vault_rename),
                onClick = { if (ask == Vault4Ask.New) model.create() else model.rename() },
                enabled = model.nameField.text.isNotBlank(),
                size = ButtonSize.Small,
            )
        },
    ) {
        TextField(model.nameField, label = stringResource(Res.string.d4_vault_name), autofocus = true)
    }
    val discard = ask as? Vault4Ask.Discard
    Dialog(
        visible = discard != null,
        onDismissRequest = { model.ask = null },
        title = stringResource(Res.string.d4_vault_discard_title),
        message = stringResource(Res.string.d4_vault_discard_body),
        actions = {
            Button(stringResource(Res.string.d4_vault_keep), onClick = { model.ask = null }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.d4_vault_discard), onClick = { model.discardThen(discard?.then) }, variant = ButtonVariant.Danger, size = ButtonSize.Small)
        },
    )
}

@Composable
private fun vault4NoticeText(notice: Vault4Notice): String = when (notice.kind) {
    Vault4Notice.Kind.Saved -> stringResource(Res.string.d4_vault_n_saved)
    Vault4Notice.Kind.SaveFailed -> stringResource(Res.string.d4_vault_n_save_failed, notice.detail)
    Vault4Notice.Kind.TooLarge -> stringResource(Res.string.d4_vault_n_too_large)
    Vault4Notice.Kind.Deleted -> stringResource(Res.string.d4_vault_n_deleted)
    Vault4Notice.Kind.DeleteFailed -> stringResource(Res.string.d4_vault_n_delete_failed, notice.detail)
    Vault4Notice.Kind.Renamed -> stringResource(Res.string.d4_vault_n_renamed, notice.count)
    Vault4Notice.Kind.RenameSkipped -> stringResource(Res.string.d4_vault_n_rename_skipped, notice.detail)
    Vault4Notice.Kind.RenameFailed -> stringResource(Res.string.d4_vault_n_rename_failed, notice.detail)
    Vault4Notice.Kind.Made -> stringResource(Res.string.d4_vault_n_made)
    Vault4Notice.Kind.Exists -> stringResource(Res.string.d4_vault_n_exists)
    Vault4Notice.Kind.BadName -> stringResource(Res.string.d4_vault_n_bad_name)
    Vault4Notice.Kind.MakeFailed -> stringResource(Res.string.d4_vault_n_make_failed, notice.detail)
}

/** [text] without a first line `# <name>`, which would repeat the note's name shown above it. */
internal fun vault4WithoutTitle(text: String, name: String): String {
    val first = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return text
    if (first.trim().removePrefix("#").trim() != name.trim() || !first.trimStart().startsWith("# ")) return text
    return text.substringAfter(first).trimStart('\n', '\r')
}
