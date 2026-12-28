package dev.hermeskotlin.ui.memorybots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.BotDetails
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.memorybots.CatalogPersona
import dev.hermeskotlin.core.memorybots.DocKind
import dev.hermeskotlin.core.memorybots.DocRef
import dev.hermeskotlin.core.memorybots.PersonaCatalog
import dev.hermeskotlin.core.memorybots.PersonaDraft
import dev.hermeskotlin.core.memorybots.PersonaPreset
import dev.hermeskotlin.core.memorybots.PersonaStore
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.sidewaysScroll
import dev.hermeskotlin.designsystem.icons.BookOpen
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.LunaHermesFittedRow
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetLabel
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

private inline fun <reified T : Any> memoryBotsKoin(): T? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<T>() }.getOrNull()

/** The gateway the bots are on now, which a bot's SOUL versions and drafts are kept under. */
private fun botsGateway(): String? = memoryBotsKoin<BotsApi>()?.gateway?.value

internal fun soulDocRef(gateway: String, profile: String, label: String) = DocRef(gateway, profile, DocKind.Soul, "SOUL.md", label = "$label · SOUL.md")

/**
 * A bot's SOUL.md saved from its editor: first a review of the line diff; saving reads the SOUL again and, when it
 * changed meanwhile (Desktop, another device, the agent), reviews again against the new text instead of overwriting
 * it. The SOUL it replaces is kept on this device, and the bot's unsaved draft is let go.
 */
@Stable
class SoulReview internal constructor(private val profile: String?, loadSoul: suspend () -> String?) {
    private var save: (() -> Unit)? = null
    internal val flow = DocSaveFlow(
        doc = { val g = botsGateway(); if (g != null && profile != null) soulDocRef(g, profile, profile) else null },
        versions = memoryBotsVersions(),
        reread = loadSoul,
        write = { _ ->
            val g = botsGateway()
            if (g != null && profile != null) memoryBotsKoin<PersonaStore>()?.dropDraft(g, profile)
            save?.invoke()
            null
        },
    )

    /** Asks for a review of [draft] over [base], then runs [onSave]; false when there's nothing to review. */
    fun review(base: String, draft: String, onSave: () -> Unit): Boolean {
        if (flow.busy || flow.review != null || flow.historyFailed) return true
        save = onSave
        return flow.request(base, draft)
    }
}

@Composable
fun rememberSoulReview(bot: Bot?, loadDetails: suspend () -> BotDetails?): SoulReview =
    remember(bot?.name) { SoulReview(bot?.name) { loadDetails()?.soul } }

@Composable
fun SoulReviewDialog(review: SoulReview) {
    DocReviewDialog(review.flow, "SOUL.md")
}

private enum class PersonaSheet { History, Presets, Catalog }

/**
 * Under a bot's persona field: its earlier versions, the presets and the persona catalog, each changing only the field (the
 * page's Save then reviews and saves it), and its unsaved draft, kept when the page is left and offered back next time.
 * [loadedSoul] is the SOUL as read from the gateway; null until it has come. While the field is folded away nothing of it is
 * [shown], but a draft is still kept and found: [onDraft] then opens the field it is offered under.
 */
@OptIn(ExperimentalLayoutApi::class, FlowPreview::class)
@Composable
fun PersonaTools(bot: Bot, soul: TextFieldState, loadedSoul: String?, shown: Boolean = true, onDraft: () -> Unit = {}) {
    val store = remember { memoryBotsKoin<PersonaStore>() } ?: return
    val gateway = remember { botsGateway() } ?: return
    var sheet by remember { mutableStateOf<PersonaSheet?>(null) }
    var draft by remember { mutableStateOf<PersonaDraft?>(null) }
    val scope = rememberCoroutineScope()
    val offer by rememberUpdatedState(onDraft)
    // An unsaved draft from last time, offered once the SOUL has come and only when it differs from it.
    LaunchedEffect(bot.name, loadedSoul) {
        if (loadedSoul == null) return@LaunchedEffect
        draft = store.draft(gateway, bot.name)?.takeIf { it.text.trim() != loadedSoul.trim() }
        if (draft != null) offer()
    }
    // Keep what's typed as the bot's draft, so leaving the editor doesn't lose it.
    LaunchedEffect(bot.name, loadedSoul) {
        val base = loadedSoul ?: return@LaunchedEffect
        snapshotFlow { soul.text.toString() }.debounce(800).collect { text ->
            if (draft == null) store.keepDraft(gateway, bot.name, text.trim(), base.trim())
        }
    }
    if (shown) Column(Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, top = 2.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        draft?.let { kept ->
            LunaHermesFittedRow(Modifier.fillMaxWidth(), controls = {
                Button(stringResource(Res.string.mbots_persona_draft_discard), onClick = {
                    draft = null
                    scope.launch { store.dropDraft(gateway, bot.name) }
                }, size = ButtonSize.Small, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.mbots_persona_draft_restore), onClick = {
                    soul.setTextAndPlaceCursorAtEnd(kept.text)
                    draft = null
                }, size = ButtonSize.Small, variant = ButtonVariant.Tonal)
            }) {
                Text(stringResource(Res.string.mbots_persona_draft, versionTime(kept.savedAt)), style = Theme[typography][bodySmall], color = Theme[colors][text])
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(stringResource(Res.string.mbots_persona_history), onClick = { sheet = PersonaSheet.History }, size = ButtonSize.Small, variant = ButtonVariant.Secondary, enabled = loadedSoul != null)
            Button(stringResource(Res.string.mbots_persona_presets), onClick = { sheet = PersonaSheet.Presets }, size = ButtonSize.Small, variant = ButtonVariant.Secondary)
            Button(stringResource(Res.string.mbots_persona_catalog), onClick = { sheet = PersonaSheet.Catalog }, size = ButtonSize.Small, variant = ButtonVariant.Secondary)
        }
    }
    val use: (String) -> Unit = { text ->
        soul.setTextAndPlaceCursorAtEnd(text)
        sheet = null
    }
    DocHistorySheet(
        visible = sheet == PersonaSheet.History,
        doc = soulDocRef(gateway, bot.name, bot.label),
        current = loadedSoul ?: soul.text.toString(),
        onRestore = use,
        onDismiss = { sheet = null },
    )
    PresetsSheet(sheet == PersonaSheet.Presets, store, gateway, soul.text.toString(), onUse = use, onDismiss = { sheet = null })
    CatalogSheet(sheet == PersonaSheet.Catalog, onUse = { use(it.text) }, onDismiss = { sheet = null })
}

/** The personas kept on this device: a tap puts one in the field, and the sheet ends with a name for the one that is there now. */
@Composable
private fun PresetsSheet(visible: Boolean, store: PersonaStore, gateway: String, current: String, onUse: (String) -> Unit, onDismiss: () -> Unit) {
    var presets by remember { mutableStateOf<List<PersonaPreset>?>(null) }
    val name = rememberTextFieldState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(visible) { if (visible) presets = store.presets(gateway) }
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        LunaSheetTitle(stringResource(Res.string.mbots_persona_presets), stringResource(Res.string.mbots_persona_presets_detail))
        val kept = presets
        when {
            kept == null -> LunaSheetSkeleton(rows = 2)
            kept.isEmpty() -> Text(
                stringResource(Res.string.mbots_persona_presets_empty),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
                modifier = Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, bottom = 10.dp),
            )
            else -> FadingColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 360.dp), contentPadding = PaddingValues(horizontal = LunaSheetCardEdge)) {
                items(kept, key = { it.name }) { preset ->
                    LunaSheetRow(preset.name, subtitle = firstWords(preset.text), onClick = { onUse(preset.text) }) {
                        IconButton(Glyphs.Trash2, contentDescription = stringResource(Res.string.mbots_persona_preset_delete, preset.name), onClick = {
                            scope.launch {
                                store.deletePreset(gateway, preset.name)
                                presets = store.presets(gateway)
                            }
                        })
                    }
                }
            }
        }
        TextField(
            name,
            Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 10.dp),
            label = stringResource(Res.string.mbots_persona_preset_name),
            placeholder = stringResource(Res.string.mbots_persona_preset_name_example),
        )
        SheetKey(
            stringResource(Res.string.mbots_persona_preset_save),
            onClick = {
                val n = name.text.toString()
                scope.launch {
                    store.savePreset(gateway, n, current)
                    presets = store.presets(gateway)
                    name.clearText()
                }
            },
            // A preset without a name isn't kept.
            enabled = current.isNotBlank() && name.text.isNotBlank(),
        )
    }
}

/** The first line of a document that says anything, for the row that opens it. */
internal fun firstWords(text: String): String = text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim().take(120)

/** A field of the catalog as a heading: the catalog has them all in lower case. */
private fun fieldName(field: String): String = field.replaceFirstChar { it.uppercase() }

/** The bundled catalog, read once from the app's files; it names its own source and licence. */
@OptIn(ExperimentalResourceApi::class)
private suspend fun loadCatalog(): PersonaCatalog =
    runCatching { PersonaCatalog.parse(Res.readBytes("files/memorybots_personas.json").decodeToString()) }.getOrElse { PersonaCatalog() }

/** The ready-made personas under the names of their fields; one is read in full, in the list's place, before it is used. */
@Composable
internal fun CatalogSheet(visible: Boolean, onUse: (CatalogPersona) -> Unit, onDismiss: () -> Unit) {
    var catalog by remember { mutableStateOf<PersonaCatalog?>(null) }
    var category by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<CatalogPersona?>(null) }
    val query = rememberTextFieldState()
    LaunchedEffect(visible) { if (visible && catalog == null) catalog = loadCatalog() }
    BottomSheet(visible = visible, onDismiss = onDismiss, onEscape = if (preview != null) ({ preview = null }) else null) {
        val shown = preview
        val all = catalog
        if (shown != null) {
            SheetItemTitle(shown.name, shown.description, onBack = { preview = null })
            SheetReading { SelectionContainer { MarkdownText(shown.text) } }
            SheetKey(stringResource(Res.string.mbots_persona_use), onClick = { onUse(shown); preview = null })
            return@BottomSheet
        }
        LunaSheetTitle(stringResource(Res.string.mbots_persona_catalog), stringResource(Res.string.mbots_persona_catalog_detail))
        if (all == null) {
            LunaSheetSkeleton()
            return@BottomSheet
        }
        if (all.personas.isEmpty()) {
            LunaSheetEmpty(Glyphs.BookOpen, stringResource(Res.string.tasks85_no_templates), error = true)
            return@BottomSheet
        }
        TextField(
            query,
            Modifier.fillMaxWidth().padding(horizontal = LunaSheetEdge),
            placeholder = stringResource(Res.string.mbots_persona_search),
            leadingIcon = Glyphs.Search,
            clearable = true,
        )
        Row(Modifier.sidewaysScroll().padding(horizontal = LunaSheetEdge, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(Res.string.mbots_persona_all), selected = category == null, onClick = { category = null })
            all.categories.forEach { c -> Chip(fieldName(c), selected = category == c, onClick = { category = c }) }
        }
        val typed by remember { derivedStateOf { query.text.toString() } }
        val matches = remember(all, typed, category) { all.search(typed, category) }
        // One field's personas need no name over them: the chip that picked it says which it is.
        val fields = remember(matches, category) { if (category != null) mapOf("" to matches) else matches.groupBy { it.category } }
        if (matches.isEmpty()) {
            Text(
                stringResource(Res.string.sessions_no_matches),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
                modifier = Modifier.padding(horizontal = LunaSheetEdge, vertical = 12.dp),
            )
        }
        ScrollbarBox(Modifier.weight(1f, fill = false)) { list ->
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp), state = list, contentPadding = PaddingValues(horizontal = LunaSheetCardEdge)) {
                fields.forEach { (field, personas) ->
                    if (field.isNotBlank()) item(key = "field $field") { LunaSheetLabel(fieldName(field), count = personas.size, start = LunaSheetRowEdge) }
                    items(personas, key = { it.id }) { persona ->
                        LunaSheetRow(persona.name, subtitle = persona.description, subtitleMaxLines = 2, onClick = { preview = persona })
                    }
                }
            }
        }
        Text(
            stringResource(Res.string.mbots_persona_catalog_credit, all.source, all.license),
            style = Theme[typography][caption],
            color = Theme[colors][textMuted],
            modifier = Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 12.dp),
        )
    }
}
