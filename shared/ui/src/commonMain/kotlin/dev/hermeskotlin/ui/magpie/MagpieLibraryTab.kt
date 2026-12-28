package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.LibraryAgentFile
import dev.hermeskotlin.core.magpie.LibraryBreakdown
import dev.hermeskotlin.core.magpie.LibraryEntry
import dev.hermeskotlin.core.magpie.LibraryItemReply
import dev.hermeskotlin.core.magpie.LibraryKind
import dev.hermeskotlin.core.magpie.LibraryReply
import dev.hermeskotlin.core.magpie.LibrarySection
import dev.hermeskotlin.core.magpie.activeMemories
import dev.hermeskotlin.core.magpie.breakdown
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.entries
import dev.hermeskotlin.core.magpie.libraryBreakdown
import dev.hermeskotlin.core.magpie.librarySplitFrontMatter
import dev.hermeskotlin.core.magpie.libraryTop
import dev.hermeskotlin.core.magpie.list
import dev.hermeskotlin.core.magpie.magpieErrors
import dev.hermeskotlin.core.magpie.memoryKinds
import dev.hermeskotlin.core.magpie.pluginOrigins
import dev.hermeskotlin.core.magpie.search
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.sidewaysScroll
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.admin.LunaHermesFind
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.groupNameStyle
import kotlin.time.Duration.Companion.minutes
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The Library tab: what Magpie's Library gives the agents beyond MCP servers, read-only, as a book's contents whose
// chapters open in place. An item's text is read only when it's opened, with e-mail addresses and keys hidden by the
// plugin.

/** How many items a chapter opens with, and how many more a tap brings. */
private const val ITEMS_FIRST = 20
private const val ITEMS_NEXT = 40

/** How many of the agents' own instruction files are listed; the rest come with a tap. */
private const val FILES_FIRST = 4

/** How many agents an item's line names before it counts the others. */
private const val AGENTS_NAMED = 3

/** How many lines a chapter's division has, and how many items its most used ones. */
private const val SPLIT_FIRST = 8
private const val TOP_ITEMS = 5

/** Up to how long a text is set as something said, in the serif; a longer one is there to be read. */
private const val SAID_LENGTH = 400

/** The Library tab: the library, read again every five minutes as the desktop page does. */
@Composable
internal fun MagpieLibraryTab() {
    val load = rememberMagpie("library", every = 5.minutes) { it.decodeMagpie<LibraryReply>() }
    MagpieLoaded(load, skeleton = { ListSkeleton() }) { reply -> MagpieLibraryView(reply, load.fetchedAt, notes = load.notes) }
}

/** An item's text as read for its page: being read, or read (with what went wrong, if anything). */
internal data class MagpieLibraryRead(
    val loading: Boolean = false,
    val reply: LibraryItemReply? = null,
    val errors: List<String> = emptyList(),
)

/**
 * The library drawn from its reply: what it comes to, a search over all of it, its chapters, and the picked item's page
 * (beside the contents on a wide window, in a sheet on a phone). [openKind], [openItem] and [read] start it on a chapter,
 * an item and its text, for previews.
 */
@Composable
internal fun MagpieLibraryView(
    reply: LibraryReply,
    fetchedAt: String? = null,
    openKind: LibraryKind = LibraryKind.Memory,
    openItem: String? = null,
    read: MagpieLibraryRead? = null,
    notes: List<String> = emptyList(),
) {
    if (reply.sections == null) {
        HandbookNothing(MagpieTab.Library, stringResource(Res.string.magpie_library_unreadable), over = { MagpieNotes(notes) }, broken = true)
        return
    }
    var open by rememberSaveable { mutableStateOf(listOf(openKind.id)) }
    var picked by rememberSaveable { mutableStateOf(openItem) }
    var memKind by rememberSaveable { mutableStateOf("") }
    val find = rememberTextFieldState()
    val needle = find.text.toString().trim()
    val entry = picked?.let { reply.entryOf(it) }
    val onPick: (LibraryEntry) -> Unit = { picked = if (it.key == picked) null else it.key }
    val (full, none) = remember(reply) { LibraryKind.entries.partition { reply.count(it) > 0 || reply.section(it).agentFiles.isNotEmpty() } }

    val contents: @Composable ColumnScope.(Boolean) -> Unit = { wide ->
        MagpieNotes(notes)
        LibraryLead(reply)
        LunaHermesFind(find, stringResource(Res.string.magpie_library_search), Modifier.padding(top = 4.dp))
        if (needle.isNotEmpty()) {
            LibraryMatches(reply, needle, entry?.key, onPick)
        } else {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                full.forEach { kind ->
                    // Any number of chapters stand open, so that nothing over the one just tapped moves.
                    key(kind) {
                        LibraryChapter(kind, reply.count(kind), kind.id in open, { open = if (kind.id in open) open - kind.id else open + kind.id }) {
                            LibraryPages(reply, kind, memKind, { memKind = it }, entry?.key, onPick, atAGlance = !wide)
                        }
                    }
                }
            }
            if (none.isNotEmpty()) {
                HandbookPart(stringResource(Res.string.magpie_library_empty_section)) {
                    none.forEach { HandbookRow(libraryLabel(it), line = libraryWhat(it) + " " + libraryNone(it, reply.section(it)), lines = 8, dim = true) }
                }
            }
        }
        LibraryFoot(reply.dashboardUrl, fetchedAt, hint = !wide)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 860.dp) {
            // Each side scrolls by itself: the contents keep their place while an item is read beside them.
            Row(Modifier.fillMaxHeight().widthIn(max = 1280.dp).fillMaxWidth()) {
                MagpieTabScroll(Modifier.weight(1.1f)) { contents(true) }
                MagpieTabScroll(Modifier.weight(1f), key(entry?.key) { rememberScrollState() }) {
                    if (entry != null) {
                        // It brings the margin of the sheet it is on a phone.
                        Column(Modifier.magpieReach(MagpieGutter).padding(top = 22.dp, bottom = 16.dp)) {
                            LibraryItemPage(entry, reply.dashboardUrl, read, onClose = { picked = null })
                        }
                    } else {
                        LibraryBeside(reply, open.lastOrNull()?.let { LibraryKind.of(it) }, onPick)
                    }
                }
            }
        } else {
            MagpieTabScroll { contents(false) }
            HandbookSheet(entry, onDismiss = { picked = null }) { LibraryItemPage(it, reply.dashboardUrl, read, onClose = null) }
        }
    }
}

/** The item whose [LibraryEntry.key] is [key], or null once it's gone from the library. */
private fun LibraryReply.entryOf(key: String): LibraryEntry? {
    val kind = LibraryKind.of(key.substringBefore('|')) ?: return null
    val id = key.substringAfter('|')
    return entries(kind).firstOrNull { it.item.id == id }
}

/** How the page opens: how much is in the library, then who reads from it and what they're given. */
@Composable
private fun LibraryLead(reply: LibraryReply) {
    val given = LibraryKind.given.filter { reply.count(it) > 0 }.map { libraryCountOf(it, reply.count(it)) }
    HandbookLead(
        if (reply.total > 0) pluralStringResource(Res.plurals.moon_magpieb_library_lead, reply.total, reply.total) else stringResource(Res.string.moon_magpieb_library_empty),
        line = listOfNotNull(
            if (reply.agents > 0) pluralStringResource(Res.plurals.moon_magpieb_library_connected, reply.agents, reply.agents) else null,
            if (given.isEmpty()) stringResource(Res.string.moon_magpieb_library_none_given) else stringResource(Res.string.moon_magpieb_library_given, given.joinToString(", ")),
        ).joinToString(" "),
    )
}

/** What the search found, under the names of the sections it's in. */
@Composable
private fun LibraryMatches(reply: LibraryReply, needle: String, picked: String?, onPick: (LibraryEntry) -> Unit) {
    val found = remember(reply, needle) { reply.search(needle).groupBy { it.kind } }
    if (found.isEmpty()) HandbookWords(stringResource(Res.string.magpie_library_no_match, needle), Modifier.padding(top = 8.dp))
    found.forEach { (kind, items) ->
        key(kind) { HandbookPart(libraryLabel(kind), count = items.size) { LibraryItems(items, picked, onPick) } }
    }
}

// The chapters.

/** A chapter as a book's contents give it: its name, how much it holds at the line's end, what it is under them. A tap opens it in place, and another closes it. */
@Composable
private fun LibraryChapter(kind: LibraryKind, count: Int, open: Boolean, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val state = stringResource(if (open) Res.string.app_expanded else Res.string.app_collapsed)
    Column(
        Modifier
            .fillMaxWidth()
            .magpieKey(onClick = onClick)
            .semantics {
                heading()
                stateDescription = state
            }
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(libraryLabel(kind), style = groupNameStyle, color = Theme[colors][text], modifier = Modifier.weight(1f, fill = false))
                UnstyledIcon(
                    Glyphs.ChevronDown,
                    contentDescription = null,
                    tint = Theme[colors][textTertiary],
                    modifier = Modifier.size(14.dp).rotate(if (open) 180f else 0f),
                )
            }
            Text(magpieCount(count), style = Theme[typography][body].magpieFigures(), color = Theme[colors][textSecondary], maxLines = 1)
        }
        Text(libraryWhat(kind), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
    if (open) Column(Modifier.fillMaxWidth().padding(bottom = 18.dp), content = content)
}

/** What an open chapter holds: what there is to know of its section, its items, then, where nothing beside it says so, how they divide [atAGlance]. */
@Composable
private fun LibraryPages(
    reply: LibraryReply,
    kind: LibraryKind,
    memKind: String,
    onMemKind: (String) -> Unit,
    picked: String?,
    onPick: (LibraryEntry) -> Unit,
    atAGlance: Boolean,
) {
    val section = reply.section(kind)
    val only = memKind.takeIf { id -> section.memoryKinds().any { it.first == id } }.orEmpty()
    val items = remember(reply, kind, only) { reply.list(kind, only) }
    if (kind == LibraryKind.Memory) LibraryMemory(reply, only, onMemKind)
    if (kind == LibraryKind.Plugins && items.isNotEmpty()) {
        val (native, fromLibrary) = reply.pluginOrigins()
        HandbookWords(stringResource(Res.string.moon_magpieb_library_origins, native, fromLibrary))
    }
    if (items.isEmpty()) HandbookWords(libraryNone(kind, section)) else LibraryItems(items, picked, onPick)
    if (section.agentFiles.isNotEmpty()) LibraryAgentFiles(section.agentFiles)
    if (atAGlance) LibraryGlance(kind, remember(reply, kind) { reply.digest(kind) }, onPick)
    if (kind == LibraryKind.Memory) HandbookWords(stringResource(Res.string.magpie_library_memory_about), Modifier.padding(top = 8.dp), ink = Theme[colors][textTertiary])
}

/** What a section without items could hold, or where to add the first. */
@Composable
private fun libraryNone(kind: LibraryKind, section: LibrarySection): String = listOfNotNull(
    when {
        kind == LibraryKind.Skills && section.found > 0 -> pluralStringResource(Res.plurals.magpie_library_found_skills, section.found, section.found)
        section.agentsCan > 0 -> pluralStringResource(Res.plurals.magpie_library_agents_can, section.agentsCan, section.agentsCan)
        else -> null
    },
    libraryNext(kind),
).joinToString(" ")

/** What to know of Magpie's memory before its items: how many are in use, how they're searched and tidied, what waits to be looked at, and a choice of one kind. */
@Composable
private fun LibraryMemory(reply: LibraryReply, only: String, onMemKind: (String) -> Unit) {
    val mem = reply.section(LibraryKind.Memory)
    val active = reply.activeMemories()
    val meaning = mem.semantic
    val tidy = mem.distill
    val kinds = mem.memoryKinds()
    val facts = listOfNotNull(
        pluralStringResource(Res.plurals.moon_magpieb_library_memory, active, active),
        if (meaning == null) {
            null
        } else {
            val megabytes = meaning.sizeMb
            listOfNotNull(
                when {
                    !meaning.on -> stringResource(Res.string.magpie_library_sem_words_only)
                    !meaning.installed -> stringResource(Res.string.magpie_library_sem_meaning_missing)
                    megabytes != null -> stringResource(Res.string.magpie_library_sem_meaning_size, megabytes)
                    else -> stringResource(Res.string.magpie_library_sem_meaning_on)
                },
                if (meaning.on && meaning.installed && meaning.read < meaning.of) stringResource(Res.string.moon_magpieb_library_indexed, meaning.read, meaning.of) else null,
            ).joinToString(", ")
        },
        when {
            tidy == null -> null
            !tidy.on -> stringResource(Res.string.magpie_library_distill_off)
            else -> listOfNotNull(
                stringResource(Res.string.magpie_library_distill_on),
                tidy.last?.let { stringResource(Res.string.magpie_library_tidied, magpieAgo(it)) },
                tidy.model.ifBlank { null }?.let { stringResource(Res.string.magpie_library_with, it) },
            ).joinToString(", ")
        },
    )
    val waiting = listOfNotNull(
        mem.suggestions.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.magpie_library_suggestions, it, it) },
        mem.claudemem?.new?.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.magpie_library_claudemem, it, it) },
    )
    HandbookWords(facts.joinToString("\n"))
    if (waiting.isNotEmpty()) HandbookWords(waiting.joinToString("\n"), ink = Theme[colors][eclipse])
    if (kinds.size > 1) {
        val every = stringResource(Res.string.magpie_library_all)
        MagpieChoices(
            listOf("") + kinds.map { it.first },
            only,
            { onMemKind(if (it == only) "" else it) },
            { id -> if (id.isEmpty()) "$every ${mem.total}" else "${libraryMemoryKind(id)} ${kinds.first { it.first == id }.second}" },
            Modifier.padding(vertical = 6.dp),
        )
    }
}

/** A section's items: the first of them, and a tap for more. */
@Composable
private fun LibraryItems(items: List<LibraryEntry>, picked: String?, onPick: (LibraryEntry) -> Unit) {
    var shown by rememberSaveable { mutableStateOf(ITEMS_FIRST) }
    items.take(shown).forEach { LibraryLine(it, it.key == picked) { onPick(it) } }
    HandbookNext(minOf(shown, items.size), items.size, ITEMS_NEXT) { shown += ITEMS_NEXT }
}

/** One item's line: what was remembered or made, in a ledger by when; anything else by its name. The [picked] one stands on a pane while its page is beside the list. */
@Composable
private fun LibraryLine(entry: LibraryEntry, picked: Boolean, onClick: () -> Unit) {
    val x = entry.item
    val look = libraryLook(entry)
    val pane = if (picked) {
        Modifier.background(Theme[colors][surface2], RoundedCornerShape(Theme[radii][radiusMedium])).semantics { selected = true }
    } else {
        Modifier
    }
    when (entry.kind) {
        LibraryKind.Memory, LibraryKind.Artifacts -> HandbookLedger(x.time.orEmpty(), look.name, pane, line = look.words, lines = 4, onClick = onClick)
        else -> HandbookRow(
            look.name,
            pane,
            line = look.words,
            lines = 4,
            stamp = x.time?.let { handbookStamp(it) },
            trouble = look.trouble,
            waits = true,
            dim = x.empty,
            onClick = onClick,
        )
    }
}

/** How an item reads: its [name], what it says it is [about], its [facts] in a few words, and what is [trouble] with it. */
private class LibraryLook(val name: String, val about: String?, facts: List<String?>, val trouble: String? = null) {
    /** The facts as one line; each begins with the page's own words, so the first can take a capital. */
    val facts: String? = facts.filterNotNull().distinctBy { it.lowercase() }.joinToString(", ").ifEmpty { null }?.replaceFirstChar { it.uppercase() }

    val words: String? get() = listOfNotNull(about, facts).joinToString("\n").ifEmpty { null }
}

/** [entry] in words: in a list the first few of its agents, on its own page [every] one. */
@Composable
private fun libraryLook(entry: LibraryEntry, every: Boolean = false): LibraryLook {
    val x = entry.item
    val name = x.name.ifBlank { x.id }
    val off = stringResource(Res.string.magpie_library_off)
    val given = if (x.agents.isEmpty()) null else stringResource(Res.string.moon_magpieb_library_for, handbookNames(x.agents, if (every) x.agents.size else AGENTS_NAMED))
    // Where the plugin wrote several facts in one line of its own, they are facts here too.
    val said = x.description.split(" · ").filter { it.isNotBlank() }
    val about = said.singleOrNull()
    val told = if (about == null) said else emptyList()
    val problems = if (x.problems > 0) pluralStringResource(Res.plurals.magpie_library_problems, x.problems, x.problems) else null
    return when (entry.kind) {
        LibraryKind.Memory -> LibraryLook(
            if (x.tags.isNotEmpty()) x.tags.joinToString(", ") else stringResource(Res.string.magpie_library_mem_untagged, libraryMemoryKind(x.kind)),
            null,
            listOf(
                if (x.tags.isNotEmpty()) libraryMemoryKind(x.kind) else null,
                if (x.pinned) stringResource(Res.string.magpie_library_pinned) else null,
                x.status.takeIf { it.isNotBlank() && it != "active" },
                if (x.uses > 0) pluralStringResource(Res.plurals.magpie_library_used_times, x.uses, x.uses) else stringResource(Res.string.magpie_library_not_used),
                when (x.scope) {
                    "agent" -> stringResource(Res.string.magpie_library_only, x.scopeAgent.ifBlank { stringResource(Res.string.magpie_library_one_agent) })
                    "project" -> stringResource(Res.string.magpie_library_one_project)
                    else -> null
                },
                x.from.ifBlank { null }?.let { stringResource(Res.string.magpie_library_saved_by, it) },
            ),
        )
        LibraryKind.Plugins -> LibraryLook(
            name,
            about,
            told + given + (if (x.native) null else stringResource(Res.string.moon_magpieb_library_from)) +
                x.parts.map { (part, n) -> libraryPartCount(part, n) } +
                x.version.ifBlank { null }?.let { stringResource(Res.string.moon_magpieb_version, it) } +
                (if (x.enabled) null else off),
            trouble = if (x.update) stringResource(Res.string.moon_magpieb_update_out) else null,
        )
        LibraryKind.Rules -> LibraryLook(
            name,
            about,
            told + (
                when {
                    !x.instructions -> stringResource(Res.string.magpie_library_chip_rule)
                    said.isEmpty() -> stringResource(Res.string.magpie_library_chip_instructions)
                    else -> null
                }
                ) + given + (if (x.on) null else off),
        )
        LibraryKind.Projects -> LibraryLook(
            name,
            about,
            told + listOf("skills" to x.skills, "servers" to x.servers, "subagents" to x.subagents, "hooks" to x.hooks, "plugins" to x.plugins)
                .filter { it.second > 0 }
                .map { (part, n) -> libraryPartCount(part, n) }
                .let { parts -> if (x.hasInstructions) parts + stringResource(Res.string.magpie_library_own_instructions) else parts }
                .ifEmpty { listOf(stringResource(Res.string.magpie_library_global_set)) } + given,
            trouble = listOfNotNull(if (x.missing) stringResource(Res.string.magpie_library_folder_missing) else null, problems)
                .joinToString(", ").ifEmpty { null }?.replaceFirstChar { it.uppercase() },
        )
        LibraryKind.Skills -> LibraryLook(
            name,
            about,
            told + given + when (x.sourceKind) {
                "" -> null
                "github" -> stringResource(Res.string.gwadmin_mcp_from_plugin, "GitHub")
                "folder" -> stringResource(Res.string.magpie_library_linked)
                else -> stringResource(Res.string.gwadmin_mcp_from_plugin, x.sourceKind)
            },
        )
        LibraryKind.Subagents -> LibraryLook(
            name,
            about,
            told + given + x.model.substringAfterLast('/').ifBlank { null }?.let { stringResource(Res.string.moon_magpieb_uses, it) },
        )
        LibraryKind.Hooks -> LibraryLook(
            name,
            about,
            told + given + x.event.ifBlank { null }?.let { stringResource(Res.string.moon_magpieb_library_event, it) },
            trouble = problems,
        )
        LibraryKind.Artifacts -> {
            val versions = x.versions ?: 0
            LibraryLook(
                name,
                about,
                told + given + (if (x.shared) stringResource(Res.string.magpie_library_shared_chip) else null) +
                    (if (versions > 1) pluralStringResource(Res.plurals.magpie_library_versions, versions, versions) else null),
            )
        }
        LibraryKind.Shared -> LibraryLook(
            name,
            about,
            told + stringResource(if (x.direction == "imported") Res.string.magpie_library_imported else Res.string.magpie_library_shared_chip) + given,
        )
        LibraryKind.Commands -> LibraryLook(name, about, told + given)
    }
}

/** Each agent's own instruction file, and whether it takes the shared instructions. */
@Composable
private fun LibraryAgentFiles(files: List<LibraryAgentFile>) {
    var all by rememberSaveable { mutableStateOf(false) }
    LibrarySub(stringResource(Res.string.magpie_library_agent_files), stringResource(Res.string.magpie_library_agent_files_on, files.count { it.on }, files.size))
    (if (all) files else files.take(FILES_FIRST)).forEach { f ->
        HandbookRow(f.agent, code = f.file, stamp = stringResource(if (f.on) Res.string.magpie_library_shared_on else Res.string.magpie_library_own_only))
    }
    if (files.size > FILES_FIRST) HandbookMore(all, files.size) { all = !all }
}

/** What stands under a name of its own inside a chapter, a step quieter than the chapter's, with a [line] of what it comes to. */
@Composable
private fun LibrarySub(name: String, line: String? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = HandbookInset).padding(top = 16.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(name, style = Theme[typography][label], color = Theme[colors][textSecondary], modifier = Modifier.semantics { heading() })
        if (line != null) Text(line, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}

// What a chapter comes to.

/** How a section's [of] items divide ([split], most first) and its [top] ones, by use or by when they changed. */
private class LibraryDigest(val by: LibraryBreakdown, val of: Int, val split: List<Pair<String, Int>>, val top: List<LibraryEntry>) {
    val empty: Boolean get() = split.isEmpty() && top.isEmpty()
}

/** [kind]'s digest, without what a look at its list says as well. */
private fun LibraryReply.digest(kind: LibraryKind): LibraryDigest {
    val section = section(kind)
    val by = kind.breakdown()
    // Memory's kinds stand over its list already, each with its count.
    val split = if (by == LibraryBreakdown.ByKind && section.memoryKinds().size > 1) emptyList() else libraryBreakdown(section.items, by)
    val top = if (section.items.size <= TOP_ITEMS) emptyList() else libraryTop(entries(kind), TOP_ITEMS).filter { it.item.uses > 0 || it.item.time != null }
    return LibraryDigest(by, section.items.size, if (split.size > 1) split.take(SPLIT_FIRST) else emptyList(), top)
}

/** A section's [digest]: how much of it goes where, then its most used or latest items, which open as they do in the list. */
@Composable
private fun LibraryGlance(kind: LibraryKind, digest: LibraryDigest, onPick: (LibraryEntry) -> Unit) {
    if (digest.split.isNotEmpty()) {
        LibrarySub(libraryBreakdownTitle(digest.by))
        Column(Modifier.padding(horizontal = HandbookInset)) {
            digest.split.forEach { (part, n) -> HandbookUsed(libraryBreakdownLabel(digest.by, part), magpieCount(n), n.toDouble() / digest.of) }
        }
    }
    if (digest.top.isNotEmpty()) {
        LibrarySub(stringResource(if (kind == LibraryKind.Memory) Res.string.magpie_library_most_used else Res.string.magpie_library_latest))
        digest.top.forEach { entry ->
            val x = entry.item
            HandbookRow(
                libraryLook(entry).name,
                stamp = if (x.uses > 0) pluralStringResource(Res.plurals.magpie_library_uses, x.uses, x.uses) else x.time?.let { magpieAgo(it) },
                onClick = { onPick(entry) },
            )
        }
    }
}

/** What stands beside the contents while no item is picked: the chapter opened last at a glance, and what a tap on an item does. */
@Composable
private fun LibraryBeside(reply: LibraryReply, kind: LibraryKind?, onPick: (LibraryEntry) -> Unit) {
    val digest = remember(reply, kind) { kind?.let { reply.digest(it) } }
    if (kind != null && digest != null && !digest.empty) {
        HandbookPart(libraryLabel(kind), count = reply.count(kind)) { LibraryGlance(kind, digest, onPick) }
    }
    HandbookWords(stringResource(Res.string.magpie_library_pick_hint), Modifier.padding(top = 18.dp), ink = Theme[colors][textTertiary])
}

/** What the page is, where MCP servers are, and where what it shows is changed. */
@Composable
private fun LibraryFoot(dashboardUrl: String, fetchedAt: String?, hint: Boolean) {
    val magpie = LocalMagpie.current
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        if (hint) HandbookWords(stringResource(Res.string.magpie_library_pick_hint), ink = Theme[colors][textTertiary])
        HandbookWords(stringResource(Res.string.magpie_library_foot), ink = Theme[colors][textTertiary])
        MagpieLink(stringResource(Res.string.magpie_library_open_tools), { magpie?.select(MagpieTab.Tools) }, Modifier.padding(horizontal = HandbookInset))
        HandbookOut(dashboardUrl, "library")
        MagpieUpdated(fetchedAt, Modifier.padding(horizontal = HandbookInset, vertical = 6.dp))
    }
}

// One item's page.

/** Reads [entry]'s text (a skill's other file when it's picked) and shows it. [given] stands in for the read, in previews. */
@Composable
private fun LibraryItemPage(entry: LibraryEntry, dashboardUrl: String, given: MagpieLibraryRead?, onClose: (() -> Unit)?) {
    val magpie = LocalMagpie.current
    var file by remember(entry.key) { mutableStateOf("") }
    var read by remember(entry.key) { mutableStateOf(given ?: MagpieLibraryRead(loading = true)) }
    val failed = stringResource(Res.string.magpie_load_failed)
    LaunchedEffect(entry.key, file) {
        if (given != null && file.isEmpty()) return@LaunchedEffect
        if (magpie == null) {
            read = MagpieLibraryRead(errors = listOf(failed))
            return@LaunchedEffect
        }
        read = read.copy(loading = true)
        val query = buildMap {
            put("kind", entry.kind.id)
            put("id", entry.item.id)
            if (file.isNotEmpty()) put("file", file)
        }
        read = when (val result = magpie.read("library/item", query)) {
            is ApiResult.Success -> MagpieLibraryRead(
                reply = runCatching { result.value.decodeMagpie<LibraryItemReply>() }.getOrNull(),
                errors = result.value.magpieErrors,
            )
            else -> MagpieLibraryRead(errors = listOf(result.errorMessage ?: failed))
        }
    }
    MagpieLibraryItemView(entry, read, dashboardUrl, file, onFile = { file = it }, onClose = onClose)
}

/** One item as a page to read: what it is and who it's for, a skill's files to turn to, and its text as [read]. */
@Composable
internal fun MagpieLibraryItemView(
    entry: LibraryEntry,
    read: MagpieLibraryRead,
    dashboardUrl: String,
    file: String = "",
    onFile: (String) -> Unit = {},
    onClose: (() -> Unit)? = null,
) {
    val look = libraryLook(entry, every = true)
    val reply = read.reply
    val words = reply?.text?.ifBlank { null }
    val files = reply?.files.orEmpty()
    val tags = reply?.tags.orEmpty()
    val size = reply?.size?.takeIf { it > 0 } ?: entry.item.size ?: 0L
    val copy = stringResource(Res.string.magpie_library_copy)
    val close = stringResource(Res.string.magpie_library_close)
    val name = if (entry.kind == LibraryKind.Memory) look.name else reply?.title?.ifBlank { null } ?: look.name
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(
            name,
            subtitle = listOfNotNull(
                libraryLabel(entry.kind),
                if (size > 0) pluralStringResource(Res.plurals.moon_magpieb_characters, handbookMany(size), magpieCount(size)) else null,
                reply?.version?.ifBlank { null }?.let { stringResource(Res.string.moon_magpieb_version, it) },
                entry.item.time?.let { magpieAgo(it) },
            ).joinToString(", "),
            trailing = {
                if (words != null) CopyButton(words, label = copy)
                if (onClose != null) IconButton(Glyphs.X, contentDescription = close, onClick = onClose)
            },
        )
        HandbookLeaf {
            if (look.about != null) HandbookSays(look.about)
            if (look.facts != null) HandbookWords(look.facts)
            if (look.trouble != null) MagpieNotice(look.trouble, MagpieTone.Warn, Modifier.padding(vertical = 6.dp))
            if (files.size > 1) {
                val current = file.ifEmpty { reply?.file.orEmpty().ifEmpty { files.first() } }
                Box(Modifier.padding(horizontal = HandbookInset)) {
                    HandbookPick(
                        files, current, { onFile(if (it == files.first()) "" else it) }, { it },
                        spoken = current,
                        icon = Glyphs.FileText,
                        end = Glyphs.ChevronDown,
                        atStart = true,
                    )
                }
            }
            when {
                read.loading -> HandbookWaiting(4)
                words != null -> LibraryText(words, reply?.format.orEmpty(), said = listOfNotNull(name, look.about))
                read.errors.isNotEmpty() -> MagpieNotice(read.errors.joinToString(", "), MagpieTone.Warn, Modifier.padding(vertical = 6.dp))
                else -> HandbookWords(stringResource(Res.string.magpie_library_no_text))
            }
            if (tags.isNotEmpty()) HandbookWords(tags.joinToString(", ") { "#$it" }, Modifier.padding(top = 10.dp))
            if (reply?.truncated == true) HandbookWords(stringResource(Res.string.magpie_library_truncated, magpieCount(size)), Modifier.padding(top = 10.dp), ink = Theme[colors][textTertiary])
            HandbookOut(dashboardUrl, if (entry.kind == LibraryKind.Artifacts) "artifacts" else "library", Modifier.padding(top = 6.dp))
        }
    }
}

/** An item's text: markdown as a page, after what its front matter adds to what was [said] over it; code in a well; a few plain words in the serif. */
@Composable
private fun LibraryText(words: String, format: String, said: List<String>) {
    val edge = Modifier.padding(horizontal = HandbookInset)
    when (format) {
        "markdown" -> {
            val page = remember(words) { librarySplitFrontMatter(words) }
            val front = page.front.filter { it.second.isNotBlank() && it.second !in said }
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (front.isNotEmpty()) Column(edge) { front.forEach { (name, value) -> MagpieKeyValue(name, value) } }
                if (page.body.isNotBlank()) MarkdownText(page.body, edge)
            }
        }
        "code" -> Box(
            Modifier
                .padding(vertical = 8.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .background(Theme[colors][well])
                .sidewaysScroll()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) { Text(words, style = Theme[typography][code], color = Theme[colors][text]) }
        else -> Box(edge.padding(top = 8.dp)) {
            if (words.length <= SAID_LENGTH) HandbookAsked(words) else Text(words, style = Theme[typography][body], color = Theme[colors][text])
        }
    }
}

// Names of the sections and of what is in them.

@Composable
private fun libraryMemoryKind(kind: String): String = when (kind) {
    "preference" -> stringResource(Res.string.magpie_library_mem_preference)
    "fact" -> stringResource(Res.string.magpie_library_mem_fact)
    "project" -> stringResource(Res.string.magpie_library_mem_project)
    "person" -> stringResource(Res.string.magpie_library_mem_person)
    "event" -> stringResource(Res.string.magpie_library_mem_event)
    "note", "" -> stringResource(Res.string.magpie_library_mem_note)
    "procedure" -> stringResource(Res.string.magpie_library_mem_procedure)
    "decision" -> stringResource(Res.string.magpie_library_mem_decision)
    else -> kind.replaceFirstChar { it.uppercase() }
}

private class LibraryNames(val label: StringResource, val what: StringResource, val next: StringResource, val count: PluralStringResource)

private fun libraryNames(kind: LibraryKind): LibraryNames = when (kind) {
    LibraryKind.Skills -> LibraryNames(Res.string.magpie_library_skills, Res.string.magpie_library_skills_what, Res.string.magpie_library_skills_next, Res.plurals.magpie_library_n_skills)
    LibraryKind.Subagents -> LibraryNames(Res.string.magpie_library_subagents, Res.string.magpie_library_subagents_what, Res.string.magpie_library_subagents_next, Res.plurals.magpie_library_n_subagents)
    LibraryKind.Commands -> LibraryNames(Res.string.magpie_library_commands, Res.string.magpie_library_commands_what, Res.string.magpie_library_commands_next, Res.plurals.magpie_library_n_commands)
    LibraryKind.Rules -> LibraryNames(Res.string.magpie_library_rules, Res.string.magpie_library_rules_what, Res.string.magpie_library_rules_next, Res.plurals.magpie_library_n_rules)
    LibraryKind.Hooks -> LibraryNames(Res.string.magpie_library_hooks, Res.string.magpie_library_hooks_what, Res.string.magpie_library_hooks_next, Res.plurals.magpie_library_n_hooks)
    LibraryKind.Projects -> LibraryNames(Res.string.magpie_library_projects, Res.string.magpie_library_projects_what, Res.string.magpie_library_projects_next, Res.plurals.magpie_library_n_projects)
    LibraryKind.Plugins -> LibraryNames(Res.string.magpie_library_plugins, Res.string.magpie_library_plugins_what, Res.string.magpie_library_plugins_next, Res.plurals.magpie_library_n_plugins)
    LibraryKind.Artifacts -> LibraryNames(Res.string.magpie_library_artifacts, Res.string.magpie_library_artifacts_what, Res.string.magpie_library_artifacts_next, Res.plurals.magpie_library_n_artifacts)
    LibraryKind.Memory -> LibraryNames(Res.string.magpie_library_memory, Res.string.magpie_library_memory_what, Res.string.magpie_library_memory_next, Res.plurals.magpie_library_n_memories)
    LibraryKind.Shared -> LibraryNames(Res.string.magpie_library_shared, Res.string.magpie_library_shared_what, Res.string.magpie_library_shared_next, Res.plurals.magpie_library_n_shared)
}

@Composable
private fun libraryLabel(kind: LibraryKind): String = stringResource(libraryNames(kind).label)

@Composable
private fun libraryWhat(kind: LibraryKind): String = stringResource(libraryNames(kind).what)

@Composable
private fun libraryNext(kind: LibraryKind): String = stringResource(libraryNames(kind).next)

@Composable
private fun libraryCountOf(kind: LibraryKind, n: Int): String = pluralStringResource(libraryNames(kind).count, n, n)

/** "3 skills", "1 hook", "2 MCP servers" for a plugin's or project's parts; an unknown part as "4 widget". */
@Composable
private fun libraryPartCount(part: String, n: Int): String = when (part.lowercase().removeSuffix("s")) {
    "skill" -> pluralStringResource(Res.plurals.magpie_library_n_skills, n, n)
    "command" -> pluralStringResource(Res.plurals.magpie_library_n_commands, n, n)
    "subagent", "agent" -> pluralStringResource(Res.plurals.magpie_library_n_subagents, n, n)
    "hook" -> pluralStringResource(Res.plurals.magpie_library_n_hooks, n, n)
    "mcp", "server" -> pluralStringResource(Res.plurals.magpie_library_n_servers, n, n)
    "plugin" -> pluralStringResource(Res.plurals.magpie_library_n_plugins, n, n)
    "rule" -> pluralStringResource(Res.plurals.magpie_library_n_rules, n, n)
    else -> "$n $part"
}

@Composable
private fun libraryBreakdownTitle(breakdown: LibraryBreakdown): String = stringResource(
    when (breakdown) {
        LibraryBreakdown.ByKind -> Res.string.magpie_library_by_kind
        LibraryBreakdown.ByAgentInstalled -> Res.string.magpie_library_by_where
        LibraryBreakdown.ByType -> Res.string.magpie_library_by_type
        LibraryBreakdown.BySharing -> Res.string.magpie_library_by_sharing
        LibraryBreakdown.ByAgent -> Res.string.magpie_library_by_agent
    },
)

@Composable
private fun libraryBreakdownLabel(breakdown: LibraryBreakdown, key: String): String = when (breakdown) {
    LibraryBreakdown.ByKind -> libraryMemoryKind(key)
    LibraryBreakdown.ByAgentInstalled -> key.ifBlank { stringResource(Res.string.magpie_library_magpie_library) }
    LibraryBreakdown.ByType -> stringResource(if (key == "instructions") Res.string.magpie_library_instruction_sets else Res.string.magpie_library_rules_short)
    LibraryBreakdown.BySharing -> stringResource(if (key == "shared") Res.string.magpie_library_shared_chip else Res.string.magpie_library_only_here)
    LibraryBreakdown.ByAgent -> key
}
