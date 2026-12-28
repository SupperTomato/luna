package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.Catalogue
import dev.hermeskotlin.core.magpie.CatalogueCap
import dev.hermeskotlin.core.magpie.CatalogueExtraReply
import dev.hermeskotlin.core.magpie.CatalogueFilter
import dev.hermeskotlin.core.magpie.CatalogueKind
import dev.hermeskotlin.core.magpie.CatalogueKindId
import dev.hermeskotlin.core.magpie.CatalogueMetaReply
import dev.hermeskotlin.core.magpie.CatalogueModel
import dev.hermeskotlin.core.magpie.CatalogueReply
import dev.hermeskotlin.core.magpie.CatalogueSort
import dev.hermeskotlin.core.magpie.CatalogueUse
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.Binary
import dev.hermeskotlin.designsystem.icons.Film
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Image
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.LunaHermesFind
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The catalogue as the tab reads it: Hermes's own model, and every chat model Magpie offers. */
internal data class MagpieCatalogueData(val hermesModel: String, val models: List<CatalogueModel>)

/** How much a line of the catalogue says of its model: everything, or its name and price. */
internal enum class MagpieCatalogueLayout { Full, Short }

/** What the catalogue's sheet is open at: what narrows the list, or the models set beside each other. */
private enum class CatalogueLeaf { Filter, Compare }

/** How many providers the filter names at first, and how many models a kind beyond chat; the rest come with a tap. */
private const val OWNERS_FIRST = 8
private const val ROUTES_FIRST = 40

/** The width the moon at a line's end takes taps in: as much past it, over the page's margin, as before it. */
private val MoonRoom = 18.dp + HandbookInset * 2

/** The Catalogue tab: every chat model Magpie offers, to search, narrow, order and compare, and the models beyond chat. */
@Composable
internal fun MagpieCatalogueTab() {
    val catalog = rememberMagpie("catalog") { json ->
        json.decodeMagpie<CatalogueReply>().let { MagpieCatalogueData(it.hermesModel, it.models()) }
    }
    val meta = rememberMagpie("catalog-meta") { it.decodeMagpie<CatalogueMetaReply>() }
    val extra = rememberMagpie("catalog-extra") { it.decodeMagpie<CatalogueExtraReply>() }
    MagpieLoaded(catalog, skeleton = { ListSkeleton() }) { data ->
        MagpieCatalogueView(data, meta = meta.value ?: CatalogueMetaReply(), extra = extra, notes = catalog.notes, metaNotes = meta.notes)
    }
}

/** The Catalogue drawn from decoded replies; [extra] may still be loading or have failed. */
@Composable
internal fun MagpieCatalogueView(
    data: MagpieCatalogueData,
    meta: CatalogueMetaReply = CatalogueMetaReply(),
    extra: MagpieLoad<CatalogueExtraReply> = MagpieLoad(),
    notes: List<String> = emptyList(),
    metaNotes: List<String> = emptyList(),
    initialCompare: List<String> = emptyList(),
    initialLayout: MagpieCatalogueLayout = MagpieCatalogueLayout.Full,
) {
    val models = data.models
    val search = remember { TextFieldState() }
    var picked by remember { mutableStateOf(CatalogueFilter()) }
    var sort by remember { mutableStateOf(CatalogueSort.Name) }
    var layout by remember { mutableStateOf(initialLayout) }
    var compare by remember { mutableStateOf(initialCompare) }
    // Only while models are being set beside each other do their lines carry a moon to pick them with.
    var comparing by remember { mutableStateOf(initialCompare.isNotEmpty()) }
    var detail by remember { mutableStateOf<String?>(null) }
    var kind by remember { mutableStateOf<CatalogueKindId?>(null) }
    var leaf by remember { mutableStateOf<CatalogueLeaf?>(null) }
    val filter = picked.copy(text = search.text.toString())
    var shown by remember(filter, layout) { mutableStateOf(0) }
    val list = remember(models, filter, sort, meta) { Catalogue.list(models, filter, sort, meta) }
    val owners = remember(models) { Catalogue.owners(models) }
    val compared = compare.mapNotNull { id -> models.firstOrNull { it.id == id } }
    val page = if (layout == MagpieCatalogueLayout.Short) 60 else 24
    val limit = maxOf(shown, page)
    val clear = {
        picked = CatalogueFilter()
        search.clearText()
    }
    val moon: (@Composable (CatalogueModel) -> Unit)? = if (!comparing && compared.isEmpty()) null else { m ->
        val on = m.id in compare
        CatalogueMoon(
            stringResource(Res.string.moon_magpieb_compare_pick, m.name),
            on,
            Modifier.offset(x = HandbookInset),
            enabled = on || compare.size < Catalogue.MAX_COMPARE,
        ) { compare = Catalogue.toggle(compare, m.id) }
    }

    MagpieTabScroll {
        MagpieNotes(notes)
        CatalogueLead(data, owners.size, extra.value?.distinct ?: 0)
        LunaHermesFind(search, stringResource(Res.string.magpie_catalogue_search), Modifier.padding(top = 4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val asked = listOfNotNull(picked.owner) + picked.caps.map { catalogueCan(it) } +
                listOfNotNull(if (picked.pricedOnly) stringResource(Res.string.moon_magpieb_catalogue_priced) else null)
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = HandbookInset),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(magpieChipRows),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Chip(stringResource(Res.string.sessions_folder_filter), asked.isNotEmpty(), { leaf = CatalogueLeaf.Filter }, count = asked.size.takeIf { it > 0 })
                Chip(
                    stringResource(Res.string.magpie_catalogue_compare),
                    moon != null,
                    {
                        comparing = moon == null
                        if (!comparing) compare = emptyList()
                    },
                    count = compared.size.takeIf { it > 0 },
                )
                if (asked.isNotEmpty()) MagpieLink(stringResource(Res.string.magpie_catalogue_clear_filters), clear)
            }
            if (asked.isNotEmpty()) HandbookWords(asked.joinToString(", "))
            if (compared.isNotEmpty()) {
                HandbookRow(
                    pluralStringResource(Res.plurals.moon_magpieb_catalogue_compared, compared.size, compared.size),
                    line = compared.joinToString(", ") { it.name },
                    onClick = { leaf = CatalogueLeaf.Compare },
                    mark = { HandbookMoon(1f) },
                )
            } else if (moon != null) {
                HandbookWords(stringResource(Res.string.moon_magpieb_compare_how))
            }
        }
        HandbookPart(
            stringResource(Res.string.magpie_gateway_kinds_chat),
            count = list.size,
            end = { HandbookOrder(CatalogueSort.entries, sort, { sort = it }, { catalogueSortLabel(it) }) },
        ) {
            if (list.isEmpty()) {
                HandbookWords(stringResource(Res.string.magpie_catalogue_no_match))
                MagpieLink(stringResource(Res.string.magpie_catalogue_clear_filters), clear, Modifier.padding(horizontal = HandbookInset))
            } else {
                CatalogueList(list.take(limit), data, meta, layout == MagpieCatalogueLayout.Full, sort, { sort = it }, moon) { detail = it }
                HandbookNext(minOf(limit, list.size), list.size, page) { shown = limit + page }
            }
        }
        if (metaNotes.isNotEmpty()) {
            MagpieNotice(stringResource(Res.string.magpie_catalogue_meta_notes, metaNotes.joinToString(", ")), MagpieTone.Neutral)
        }
        CatalogueBeyond(extra) { kind = it }
        Column(Modifier.padding(horizontal = HandbookInset).padding(top = 14.dp)) {
            TrafficFootnote(stringResource(Res.string.moon_magpieb_catalogue_prices))
            if (meta.models.isNotEmpty()) TrafficFootnote(stringResource(Res.string.moon_magpieb_catalogue_use))
        }
    }

    HandbookSheet(
        leaf,
        onDismiss = { leaf = null },
        foot = { at ->
            when {
                at == CatalogueLeaf.Compare -> Unit
                list.isEmpty() -> HandbookKey(stringResource(Res.string.magpie_catalogue_clear_filters), clear, ButtonVariant.Secondary)
                else -> HandbookKey(pluralStringResource(Res.plurals.moon_magpieb_catalogue_show, list.size, magpieCount(list.size)), { leaf = null })
            }
        },
    ) { at ->
        LunaSheetTitle(stringResource(if (at == CatalogueLeaf.Filter) Res.string.sessions_folder_filter else Res.string.magpie_catalogue_compare))
        HandbookLeaf {
            when (at) {
                CatalogueLeaf.Filter -> CatalogueFilters(models, picked, { picked = it }, layout) { layout = it }
                CatalogueLeaf.Compare -> CatalogueCompare(compared, meta, onRemove = { compare = compare - it }) {
                    compare = emptyList()
                    comparing = false
                    leaf = null
                }
            }
        }
    }
    HandbookSheet(
        models.firstOrNull { it.id == detail },
        onDismiss = { detail = null },
        foot = { m ->
            val on = m.id in compare
            val full = !on && compare.size >= Catalogue.MAX_COMPARE
            if (full) {
                Text(
                    stringResource(Res.string.magpie_catalogue_compare_full),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textTertiary],
                    modifier = Modifier.padding(horizontal = SheetGutter),
                )
            }
            HandbookKey(
                stringResource(if (on) Res.string.magpie_catalogue_compare_remove else Res.string.magpie_catalogue_compare),
                { compare = Catalogue.toggle(compare, m.id) },
                if (on) ButtonVariant.Secondary else ButtonVariant.Primary,
                enabled = !full,
            )
        },
    ) { m -> MagpieCataloguePage(m, meta.of(m.id), hermes = m.id == data.hermesModel) }
    HandbookSheet(kind, onDismiss = { kind = null }) { CatalogueKindPage(it, extra.value?.of(it) ?: CatalogueKind()) }
}

/** How the page opens: the model Hermes answers with, then what there is to choose from. */
@Composable
private fun CatalogueLead(data: MagpieCatalogueData, owners: Int, beyond: Int) {
    val chat = stringResource(Res.string.magpie_catalogue_summary, magpieCount(data.models.size), owners)
    val more = if (beyond > 0) stringResource(Res.string.magpie_catalogue_summary_more, magpieCount(beyond)) else null
    val own = data.models.firstOrNull { it.id == data.hermesModel }?.name ?: data.hermesModel
    if (own.isBlank()) HandbookLead(chat, line = more)
    else HandbookLead(stringResource(Res.string.moon_magpieb_catalogue_lead, own), line = listOfNotNull(chat, more).joinToString(", "))
}

// What is said of a model, in words and in figures.

@Composable
private fun catalogueCan(cap: CatalogueCap): String = stringResource(
    when (cap) {
        CatalogueCap.Vision -> Res.string.moon_magpieb_can_images
        CatalogueCap.Tools -> Res.string.moon_magpieb_can_tools
        CatalogueCap.Reasoning -> Res.string.moon_magpieb_can_reason
        CatalogueCap.Pdf -> Res.string.moon_magpieb_can_pdf
        CatalogueCap.Audio -> Res.string.moon_magpieb_can_audio
        CatalogueCap.Video -> Res.string.moon_magpieb_can_video
    },
)

/** What [m] can do: of its abilities those in [among], since one that every model has tells none of them apart. */
@Composable
private fun catalogueAbilities(m: CatalogueModel, among: List<CatalogueCap> = CatalogueCap.entries): List<String> =
    m.caps.filter { it in among }.map { cap ->
        if (cap == CatalogueCap.Reasoning && m.levels.size > 1) pluralStringResource(Res.plurals.moon_magpieb_can_levels, m.levels.size, m.levels.size)
        else catalogueCan(cap)
    }

@Composable
private fun catalogueSortLabel(sort: CatalogueSort): String = stringResource(
    when (sort) {
        CatalogueSort.Name -> Res.string.magpie_catalogue_sort_name
        CatalogueSort.Provider -> Res.string.magpie_catalogue_sort_provider
        CatalogueSort.Context -> Res.string.magpie_catalogue_sort_context
        CatalogueSort.Input -> Res.string.magpie_catalogue_sort_input
        CatalogueSort.Output -> Res.string.magpie_catalogue_sort_output
        CatalogueSort.Popular -> Res.string.magpie_catalogue_sort_popular
        CatalogueSort.Speed -> Res.string.magpie_catalogue_sort_speed
    },
)

/** The price of a million tokens: "—" for none, "free", "$3", "$0.15". */
@Composable
private fun cataloguePrice(v: Double?): String = when {
    v == null -> "—"
    v == 0.0 -> stringResource(Res.string.magpie_catalogue_free)
    v >= 100 -> "$" + magpieFixed(v, 0)
    v >= 1 -> "$" + magpieFixed(v, 2).trimEnd('0').trimEnd('.')
    else -> "$" + magpieFixed(v, 3).trimEnd('0').trimEnd('.')
}

/** Both prices of [m], in and out: "$3 / $15"; one word where they are the same nothing. */
@Composable
private fun cataloguePrices(m: CatalogueModel): String =
    if (m.priceIn == m.priceOut && (m.priceIn == null || m.priceIn == 0.0)) cataloguePrice(m.priceIn)
    else "${cataloguePrice(m.priceIn)} / ${cataloguePrice(m.priceOut)}"

private fun catalogueTokens(n: Long?): String = n?.let { magpieCount(it) } ?: "—"

@Composable
private fun catalogueSpeed(tps: Double?): String = tps?.takeIf { it.isFinite() }?.let { stringResource(Res.string.magpie_catalogue_tps, magpieFixed(it, 0)) } ?: "—"

// The list.

/** The models as lines of a list; where there is room for all of their figures, as a table. */
@Composable
private fun CatalogueList(
    rows: List<CatalogueModel>,
    data: MagpieCatalogueData,
    meta: CatalogueMetaReply,
    full: Boolean,
    sort: CatalogueSort,
    onSort: (CatalogueSort) -> Unit,
    /** The moon that sets a model aside; null while none are being compared. */
    moon: (@Composable (CatalogueModel) -> Unit)?,
    onOpen: (String) -> Unit,
) {
    val useful = remember(data) { Catalogue.usefulCaps(data.models) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 720.dp) {
            CatalogueTable(rows, data, meta, if (full) useful else null, sort, onSort, moon, onOpen)
        } else {
            Column {
                HandbookWords(stringResource(Res.string.moon_magpieb_catalogue_columns), Modifier.padding(bottom = 4.dp), ink = Theme[colors][textTertiary])
                rows.forEach { m -> CatalogueRow(m, meta.of(m.id), m.id == data.hermesModel, if (full) useful else null, moon) { onOpen(m.id) } }
            }
        }
    }
}

/** One model of the list, its prices and context at the end: who makes it, and with [useful] also what it can do and how much it's used. */
@Composable
private fun CatalogueRow(
    m: CatalogueModel,
    use: CatalogueUse,
    hermes: Boolean,
    useful: List<CatalogueCap>?,
    /** The moon that sets a model aside; null while none are being compared. */
    moon: (@Composable (CatalogueModel) -> Unit)?,
    onOpen: () -> Unit,
) {
    val what = listOf(m.owner) + if (useful == null) emptyList() else listOf(m.voice).filter { it.isNotBlank() } + catalogueAbilities(m, useful)
    val used = listOfNotNull(
        if (hermes) stringResource(Res.string.moon_magpieb_hermes_own) else null,
        if (useful != null && use.calls > 0) handbookRequests(use.calls) else null,
        if (useful != null && !hermes && use.hermes > 0) stringResource(Res.string.magpie_providers_from_hermes, magpieCount(use.hermes)) else null,
        if (useful != null && use.tps != null) catalogueSpeed(use.tps) else null,
    )
    HandbookRow(
        m.name,
        line = listOf(what, used).filter { it.isNotEmpty() }.joinToString("\n") { it.joinToString(", ") },
        lines = 5,
        stamp = cataloguePrices(m),
        under = m.context?.let { magpieCount(it) },
        onClick = onOpen,
        end = moon?.let { pick -> { pick(m) } },
    )
}

/** The moon at the end of a model's line: lit while the model is set aside to compare. A tap sets it aside, or lets it go. */
@Composable
private fun CatalogueMoon(words: String, on: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onToggle: () -> Unit) {
    Box(
        modifier
            .width(MoonRoom)
            .height(MinTouchTarget)
            .clip(CircleShape)
            .handCursor(enabled)
            .toggleable(on, enabled = enabled, role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = words },
        contentAlignment = Alignment.Center,
    ) { PhaseMark(if (on) 1f else 0f, Modifier.alpha(if (enabled) 1f else 0.4f), size = 18.dp) }
}

/** A column of the table: what its head sorts by and says, and how much of the width it takes. */
private class CatalogueColumn(val sort: CatalogueSort, val head: StringResource, val width: Float = 1f)

private val CATALOGUE_COLUMNS = listOf(
    CatalogueColumn(CatalogueSort.Name, Res.string.magpie_models_col_model, 3f),
    CatalogueColumn(CatalogueSort.Provider, Res.string.magpie_catalogue_row_provider, 1.4f),
    CatalogueColumn(CatalogueSort.Context, Res.string.magpie_catalogue_row_context),
    CatalogueColumn(CatalogueSort.Input, Res.string.magpie_catalogue_in),
    CatalogueColumn(CatalogueSort.Output, Res.string.magpie_catalogue_out),
    CatalogueColumn(CatalogueSort.Popular, Res.string.magpie_models_requests),
    CatalogueColumn(CatalogueSort.Speed, Res.string.magpie_models_col_speed),
)

/** The orders that put the smallest, or the first of the alphabet, on top. */
private val CATALOGUE_UPWARDS = setOf(CatalogueSort.Name, CatalogueSort.Provider, CatalogueSort.Input, CatalogueSort.Output)

@Composable
private fun CatalogueSort.cell(m: CatalogueModel, use: CatalogueUse): String = when (this) {
    CatalogueSort.Name -> m.name
    CatalogueSort.Provider -> m.owner
    CatalogueSort.Context -> catalogueTokens(m.context)
    CatalogueSort.Input -> cataloguePrice(m.priceIn)
    CatalogueSort.Output -> cataloguePrice(m.priceOut)
    CatalogueSort.Popular -> if (use.calls > 0) magpieCount(use.calls) else "—"
    CatalogueSort.Speed -> catalogueSpeed(use.tps)
}

@Composable
private fun CatalogueTable(
    rows: List<CatalogueModel>,
    data: MagpieCatalogueData,
    meta: CatalogueMetaReply,
    useful: List<CatalogueCap>?,
    sort: CatalogueSort,
    onSort: (CatalogueSort) -> Unit,
    /** The moon that sets a model aside; null while none are being compared. */
    moon: (@Composable (CatalogueModel) -> Unit)?,
    onOpen: (String) -> Unit,
) {
    val gap = Arrangement.spacedBy(12.dp)
    val quiet = Theme[typography][bodySmall].magpieFigures()
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = HandbookInset), horizontalArrangement = gap) {
            CATALOGUE_COLUMNS.forEach { c ->
                MagpieHeadCell(
                    stringResource(c.head),
                    Modifier.weight(c.width),
                    end = c.width == 1f,
                    sorted = sort == c.sort,
                    ascending = c.sort in CATALOGUE_UPWARDS,
                ) { onSort(c.sort) }
            }
            if (moon != null) Spacer(Modifier.width(MoonRoom))
        }
        rows.forEach { m ->
            val use = meta.of(m.id)
            MagpieDivider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .magpieKey { onOpen(m.id) }
                    .heightIn(min = 44.dp)
                    .padding(horizontal = LunaRowInset, vertical = if (useful == null) 0.dp else 6.dp),
                horizontalArrangement = gap,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CATALOGUE_COLUMNS.forEach { c ->
                    if (c.sort == CatalogueSort.Name) {
                        val can = listOfNotNull(if (m.id == data.hermesModel) stringResource(Res.string.moon_magpieb_hermes_own) else null) +
                            if (useful == null) emptyList() else listOf(m.voice).filter { it.isNotBlank() } + catalogueAbilities(m, useful)
                        Column(Modifier.weight(c.width)) {
                            Text(m.name, style = quiet.copy(fontWeight = FontWeight.Medium), color = Theme[colors][text], maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (can.isNotEmpty()) Text(can.joinToString(", "), style = quiet, color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        Text(
                            c.sort.cell(m, use),
                            style = quiet,
                            color = Theme[colors][if (c.sort == sort) text else textSecondary],
                            textAlign = if (c.width == 1f) TextAlign.End else TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(c.width),
                        )
                    }
                }
                moon?.invoke(m)
            }
        }
    }
}

// The sheet that narrows the list and sets models beside each other.

/** What narrows the list: what a model has to be able to do, how much of it the list says, and whose it is. */
@Composable
internal fun CatalogueFilters(
    models: List<CatalogueModel>,
    filter: CatalogueFilter,
    onFilter: (CatalogueFilter) -> Unit,
    layout: MagpieCatalogueLayout,
    onLayout: (MagpieCatalogueLayout) -> Unit,
) {
    val useful = remember(models) { Catalogue.usefulCaps(models) }
    val owners = remember(models) { Catalogue.owners(models) }
    var all by remember { mutableStateOf(false) }
    HandbookPart(stringResource(Res.string.moon_magpieb_catalogue_can)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(magpieChipRows)) {
            useful.forEach { cap ->
                val on = cap in filter.caps
                Chip(catalogueCan(cap), on, { onFilter(filter.copy(caps = if (on) filter.caps - cap else filter.caps + cap)) }, count = models.count(cap.test))
            }
            Chip(
                stringResource(Res.string.moon_magpieb_catalogue_priced),
                filter.pricedOnly,
                { onFilter(filter.copy(pricedOnly = !filter.pricedOnly)) },
                count = models.count { it.price != null },
            )
        }
    }
    HandbookPart(stringResource(Res.string.moon_magpieb_catalogue_look)) {
        MagpieChoices(MagpieCatalogueLayout.entries, layout, onLayout, {
            stringResource(if (it == MagpieCatalogueLayout.Full) Res.string.moon_magpieb_catalogue_full else Res.string.moon_magpieb_catalogue_short)
        })
    }
    HandbookPart(stringResource(Res.string.magpie_catalogue_row_provider), count = owners.size) {
        Column {
            CatalogueOwner(stringResource(Res.string.magpie_catalogue_all_providers), models.size, filter.owner == null) { onFilter(filter.copy(owner = null)) }
            // The one picked stays in sight, however few models it has.
            owners.filterIndexed { i, (name, _) -> all || i < OWNERS_FIRST || name == filter.owner }.forEach { (name, n) ->
                CatalogueOwner(name, n, filter.owner == name) { onFilter(filter.copy(owner = name)) }
            }
        }
        if (owners.size > OWNERS_FIRST) HandbookMore(all, owners.size) { all = !all }
    }
}

/** A provider to narrow the list to, with how many models it has; the moon of the one picked is lit. */
@Composable
private fun CatalogueOwner(name: String, models: Int, on: Boolean, onClick: () -> Unit) {
    HandbookRow(
        name,
        Modifier.semantics { selected = on },
        stamp = magpieCount(models),
        onClick = onClick,
        end = { PhaseMark(if (on) 1f else 0f, size = 18.dp) },
    )
}

/** A line of the comparison: what it is about, what each model has there, and the figures behind that where the [lowest] (or the highest) is the better. */
private class CatalogueCompareLine(val name: String, val values: List<String>, val figures: List<Double?> = emptyList(), val lowest: Boolean? = null)

/** The models set aside, beside each other, the better figure of each line in the full ink. */
@Composable
internal fun CatalogueCompare(models: List<CatalogueModel>, meta: CatalogueMetaReply, onRemove: (String) -> Unit, onClear: () -> Unit) {
    HandbookWords(stringResource(if (models.size < Catalogue.MAX_COMPARE) Res.string.moon_magpieb_compare_how else Res.string.magpie_catalogue_compare_full), Modifier.padding(top = 8.dp))
    if (models.isEmpty()) return
    val uses = models.map { meta.of(it.id) }
    val textOnly = stringResource(Res.string.magpie_catalogue_text_only)
    val yes = stringResource(Res.string.magpie_catalogue_yes)
    val no = stringResource(Res.string.magpie_catalogue_no)
    val notUsed = stringResource(Res.string.magpie_catalogue_not_used_short)
    val lines = listOf(
        CatalogueCompareLine(stringResource(Res.string.magpie_catalogue_row_provider), models.map { it.owner }),
        CatalogueCompareLine(stringResource(Res.string.magpie_catalogue_row_context), models.map { catalogueTokens(it.context) }, models.map { it.context?.toDouble() }, lowest = false),
        CatalogueCompareLine(stringResource(Res.string.moon_magpieb_longest_answer), models.map { catalogueTokens(it.maxOutput) }, models.map { it.maxOutput?.toDouble() }, lowest = false),
        CatalogueCompareLine(stringResource(Res.string.moon_magpieb_price_in), models.map { cataloguePrice(it.priceIn) }, models.map { it.priceIn }, lowest = true),
        CatalogueCompareLine(stringResource(Res.string.moon_magpieb_price_out), models.map { cataloguePrice(it.priceOut) }, models.map { it.priceOut }, lowest = true),
        CatalogueCompareLine(stringResource(Res.string.moon_magpieb_price_cache_read), models.map { cataloguePrice(it.priceCacheRead) }, models.map { it.priceCacheRead }, lowest = true),
        CatalogueCompareLine(stringResource(Res.string.magpie_catalogue_row_reasoning), models.map { if (it.reasoning) it.levels.joinToString(", ").ifBlank { yes } else no }),
        CatalogueCompareLine(stringResource(Res.string.moon_magpieb_catalogue_can), models.map { catalogueAbilities(it).joinToString(", ").ifBlank { textOnly } }),
        CatalogueCompareLine(stringResource(Res.string.magpie_catalogue_row_speed), uses.map { catalogueSpeed(it.tps) }, uses.map { it.tps }, lowest = false),
        CatalogueCompareLine(stringResource(Res.string.magpie_catalogue_row_first_token), uses.map { u -> u.ttftMs?.let { magpieDuration(it) } ?: "—" }, uses.map { it.ttftMs }, lowest = true),
        CatalogueCompareLine(stringResource(Res.string.moon_magpieb_requests_30), uses.map { if (it.calls > 0) magpieCount(it.calls) else notUsed }),
        CatalogueCompareLine(stringResource(Res.string.moon_magpieb_from_hermes), uses.map { if (it.hermes > 0) magpieCount(it.hermes) else notUsed }),
    )
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = HandbookInset)) {
        // A phone puts what a line is about over its values, so that those get the whole width.
        val stacked = maxWidth < 560.dp
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CatalogueAcross(null, stacked, models.size) { i ->
                val m = models[i]
                Column {
                    CatalogueMoon(stringResource(Res.string.magpie_catalogue_remove, m.name), on = true, Modifier.offset(x = -HandbookInset)) { onRemove(m.id) }
                    Text(m.name, style = Theme[typography][bodySmall].copy(fontWeight = FontWeight.Medium), color = Theme[colors][text], maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
            lines.forEach { line ->
                val best = line.lowest?.let { Catalogue.best(line.figures, it) }
                CatalogueAcross(line.name, stacked, models.size) { i ->
                    val better = best != null && line.figures.getOrNull(i) == best
                    Text(
                        line.values[i],
                        style = Theme[typography][bodySmall].copy(fontWeight = if (better) FontWeight.Medium else FontWeight.Normal).magpieFigures(),
                        color = Theme[colors][if (best == null || better) text else textTertiary],
                    )
                }
            }
        }
    }
    HandbookWords(stringResource(Res.string.moon_magpieb_compare_hint), Modifier.padding(top = 10.dp), ink = Theme[colors][textTertiary])
    MagpieLink(stringResource(Res.string.magpie_catalogue_clear), onClear, Modifier.padding(horizontal = HandbookInset))
}

/** One line of the comparison: a [cell] for each of [count] models, as wide as two at least, what it is about ([name]) before or over them. */
@Composable
private fun CatalogueAcross(name: String?, stacked: Boolean, count: Int, cell: @Composable (Int) -> Unit) {
    val about: @Composable (Modifier) -> Unit = { modifier ->
        Text(name.orEmpty(), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = modifier)
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (stacked && name != null) about(Modifier)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!stacked) about(Modifier.width(150.dp))
            repeat(count) { i -> Box(Modifier.weight(1f)) { cell(i) } }
            // A model alone leaves room for the next beside it.
            if (count == 1) Spacer(Modifier.weight(1f))
        }
    }
}

// One model's page, and the kinds of models beyond chat.

/** A model's page: its prices and context in three figures, what it can do, its limits, and how it does at Magpie. */
@Composable
internal fun MagpieCataloguePage(m: CatalogueModel, use: CatalogueUse, hermes: Boolean) {
    val copy = stringResource(Res.string.magpie_catalogue_copy_id)
    val yes = stringResource(Res.string.magpie_catalogue_yes)
    val no = stringResource(Res.string.magpie_catalogue_no)
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(m.name, subtitle = m.id.takeIf { it != m.name }, trailing = { CopyButton(m.id, label = copy) })
        HandbookLeaf {
            HandbookFigures(
                listOf(
                    cataloguePrice(m.priceIn) to stringResource(Res.string.moon_magpieb_million_in),
                    cataloguePrice(m.priceOut) to stringResource(Res.string.moon_magpieb_million_out),
                    catalogueTokens(m.context) to stringResource(Res.string.moon_magpieb_context),
                ),
            )
            val can = catalogueAbilities(m).ifEmpty { listOf(stringResource(Res.string.magpie_catalogue_text_only)) }
            val own = if (hermes) stringResource(Res.string.moon_magpieb_hermes_own) else null
            HandbookWords((listOfNotNull(m.owner, own, m.voice.ifBlank { null }) + can).joinToString(", "), Modifier.padding(top = 12.dp))
            HandbookPart(stringResource(Res.string.magpie_routing_details)) {
                Column(Modifier.padding(horizontal = HandbookInset)) {
                    MagpieKeyValue(stringResource(Res.string.moon_magpieb_longest_answer), catalogueTokens(m.maxOutput))
                    MagpieKeyValue(stringResource(Res.string.magpie_catalogue_row_reasoning), if (m.reasoning) m.levels.joinToString(", ").ifBlank { yes } else no)
                    MagpieKeyValue(stringResource(Res.string.moon_magpieb_price_cache_read), cataloguePrice(m.priceCacheRead))
                    MagpieKeyValue(stringResource(Res.string.moon_magpieb_price_cache_write), cataloguePrice(m.price(3)))
                }
            }
            HandbookPart(stringResource(Res.string.moon_magpieb_at_magpie)) {
                if (use == CatalogueUse()) {
                    HandbookWords(stringResource(Res.string.magpie_providers_use_all_none))
                } else {
                    Column(Modifier.padding(horizontal = HandbookInset)) {
                        MagpieKeyValue(stringResource(Res.string.moon_magpieb_requests_30), magpieCount(use.calls))
                        MagpieKeyValue(stringResource(Res.string.moon_magpieb_from_hermes), magpieCount(use.hermes))
                        MagpieKeyValue(stringResource(Res.string.magpie_catalogue_row_speed), catalogueSpeed(use.tps))
                        MagpieKeyValue(stringResource(Res.string.magpie_catalogue_row_first_token), use.ttftMs?.let { magpieDuration(it) } ?: "—")
                        if (use.n > 0) MagpieKeyValue(stringResource(Res.string.magpie_catalogue_row_timed), magpieCount(use.n))
                    }
                    if (use.across) HandbookWords(stringResource(Res.string.moon_magpieb_catalogue_across), ink = Theme[colors][textTertiary])
                }
            }
        }
    }
}

/** The kinds of models Magpie routes beside chat, a line each; a tap on one opens its models. */
@Composable
private fun CatalogueBeyond(extra: MagpieLoad<CatalogueExtraReply>, onOpen: (CatalogueKindId) -> Unit) {
    val reply = extra.value
    HandbookPart(stringResource(Res.string.magpie_catalogue_beyond_title), line = stringResource(Res.string.moon_magpieb_catalogue_beyond)) {
        when {
            reply != null -> Column {
                CatalogueKindId.entries.forEach { kind ->
                    val k = reply.of(kind)
                    HandbookRow(
                        catalogueKindLabel(kind),
                        line = catalogueRoutes(k),
                        figure = if (k.count > 0) magpieCount(k.distinct) else null,
                        dim = k.count == 0,
                        onClick = if (k.count > 0) ({ onOpen(kind) }) else null,
                        mark = { HandbookMark(catalogueKindIcon(kind)) },
                    )
                }
            }
            extra.error != null -> MagpieNotice(stringResource(Res.string.magpie_catalogue_beyond_failed, extra.error), MagpieTone.Warn) {
                MagpieLink(stringResource(Res.string.magpie_retry), extra.retry)
            }
            else -> HandbookWaiting()
        }
    }
}

@Composable
private fun catalogueRoutes(k: CatalogueKind): String =
    if (k.count == 0) stringResource(Res.string.magpie_catalogue_none).replaceFirstChar { it.uppercase() }
    else listOf(
        pluralStringResource(Res.plurals.magpie_catalogue_routes_n, k.count, k.count),
        pluralStringResource(Res.plurals.magpie_catalogue_providers_n, k.providers, k.providers),
    ).joinToString(", ")

/** The models of one kind beyond chat, each with its provider and its id to copy. */
@Composable
internal fun CatalogueKindPage(kind: CatalogueKindId, k: CatalogueKind) {
    var all by remember(kind) { mutableStateOf(false) }
    val copy = stringResource(Res.string.magpie_catalogue_copy_id)
    val off = stringResource(Res.string.moon_magpieb_switched_off)
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(catalogueKindLabel(kind), subtitle = catalogueRoutes(k))
        HandbookLeaf {
            Column(Modifier.padding(horizontal = HandbookInset)) {
                (if (all) k.models else k.models.take(ROUTES_FIRST)).forEach { m ->
                    HandbookCode(listOf(m.name.ifBlank { m.id }, m.providerName, if (m.off) off else "").filter { it.isNotBlank() }.joinToString(", "), m.id, copy = copy)
                }
            }
            if (k.models.size > ROUTES_FIRST) HandbookMore(all, k.models.size) { all = !all }
        }
    }
}

@Composable
private fun catalogueKindLabel(kind: CatalogueKindId): String = stringResource(
    when (kind) {
        CatalogueKindId.Image -> Res.string.magpie_catalogue_kind_image
        CatalogueKindId.Video -> Res.string.magpie_catalogue_kind_video
        CatalogueKindId.Embedding -> Res.string.magpie_catalogue_kind_embedding
        CatalogueKindId.Speech -> Res.string.magpie_catalogue_kind_speech
        CatalogueKindId.Transcription -> Res.string.magpie_catalogue_kind_transcription
    },
)

private fun catalogueKindIcon(kind: CatalogueKindId): ImageVector = when (kind) {
    CatalogueKindId.Image -> Glyphs.Image
    CatalogueKindId.Video -> Glyphs.Film
    CatalogueKindId.Embedding -> Glyphs.Binary
    CatalogueKindId.Speech -> Glyphs.AudioLines
    CatalogueKindId.Transcription -> Glyphs.Mic
}
