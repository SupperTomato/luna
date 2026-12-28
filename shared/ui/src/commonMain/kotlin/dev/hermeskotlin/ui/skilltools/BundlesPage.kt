package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.skilltools.BundleProblem
import dev.hermeskotlin.core.skilltools.SkillBundle
import dev.hermeskotlin.core.skilltools.SkillBundlesApi
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminConfirmSheet
import dev.hermeskotlin.ui.admin.AdminDangerWords
import dev.hermeskotlin.ui.admin.AdminEntryOver
import dev.hermeskotlin.ui.admin.AdminLoadError
import dev.hermeskotlin.ui.admin.AdminLoading
import dev.hermeskotlin.ui.admin.AdminNews
import dev.hermeskotlin.ui.admin.AdminNotice
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.admin.AdminPage
import dev.hermeskotlin.ui.admin.AdminPageKey
import dev.hermeskotlin.ui.admin.AdminRow
import dev.hermeskotlin.ui.admin.AdminSessionExpiry
import dev.hermeskotlin.ui.admin.AdminSheet
import dev.hermeskotlin.ui.admin.AdminSheetKey
import dev.hermeskotlin.ui.admin.AdminSheetWords
import dev.hermeskotlin.ui.admin.AdminStatement
import dev.hermeskotlin.ui.admin.noticeText
import dev.hermeskotlin.ui.admin.rememberAdminConfirm
import dev.hermeskotlin.ui.admin.workspaceFinds
import dev.hermeskotlin.ui.bots.PickMark
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Skill bundles: what one is, the key that makes one, and those there are by the `/command` each answers to. A bundle's
 * own page says which skills it loads and what Hermes is told with them.
 */
@Composable
internal fun BundlesPage(gateway: SavedGateway, profile: String?, onBack: () -> Unit) {
    val model: SkillBundlesViewModel = koinViewModel(key = "st3-bundles-${profile ?: "default"}")
    LaunchedEffect(gateway, profile) { model.bind(gateway.gatewayUrl, profile) }
    DisposableEffect(model) { onDispose { model.unbind() } }
    AdminSessionExpiry(model, onBack)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    // The bundle whose page is open, by its command, and the one that is being made.
    var open by remember { mutableStateOf<String?>(null) }
    var making by remember { mutableStateOf<BundleDraft?>(null) }
    val opened = state.bundles?.firstOrNull { it.slug == open }
    val gone = open != null && opened == null
    LaunchedEffect(gone) { if (gone) open = null }
    // Made, the form has done its work; refused, it stays as it was filled in.
    LaunchedEffect(notice) { if (making?.sent == true && notice?.error == false) making = null }

    val newTitle = stringResource(Res.string.st3_bundle_new)
    val createWord = stringResource(Res.string.st3_bundle_create)
    val createAsk = st3Words(Res.string.st3_bundle_create_ask, 2)
    val createAskProfile = st3Words(Res.string.st3_bundle_create_ask_profile, 3)
    val deleteTitle = stringResource(Res.string.st3_bundle_delete)
    val deleteAsk = st3Words(Res.string.st3_bundle_delete_ask, 1)
    val deleteWord = stringResource(Res.string.common_remove)
    AdminEntryOver(
        opened, onClose = { open = null },
        entry = { bundle ->
            BundlePage(
                bundle, notice, busy, onBack = { open = null },
                onDelete = { confirm.ask(AdminAsk(deleteTitle, deleteAsk.of("/" + bundle.slug), deleteWord, destructive = true) { model.delete(bundle) }) },
            )
        },
    ) {
        AdminEntryOver(
            making, onClose = { making = null },
            entry = { draft ->
                NewBundlePage(
                    draft, state, profile, notice, busy, onBack = { making = null },
                    onCreate = {
                        val name = draft.name.text.toString().trim()
                        val skills = draft.picked.toList()
                        val command = "/" + SkillBundlesApi.slugOf(name)
                        val loads = skills.joinToString(", ")
                        val question = if (profile != null) createAskProfile.of(command, loads, profile) else createAsk.of(command, loads)
                        confirm.ask(AdminAsk(newTitle, question, createWord) {
                            draft.sent = true
                            model.create(name, skills, draft.description.text.toString(), draft.instruction.text.toString())
                        })
                    },
                )
            },
        ) {
            BundleList(
                state, profile, notice, busy, onBack, onRefresh = model::refresh,
                // What the last change left is about the list, not about the page that opens.
                onNew = {
                    model.dismissNotice()
                    making = BundleDraft()
                },
                onOpen = { bundle ->
                    model.dismissNotice()
                    open = bundle.slug
                },
            )
        }
    }
    AdminConfirmSheet(confirm)
}

@Composable
private fun BundleList(
    state: BundlesState,
    profile: String?,
    notice: AdminNotice?,
    busy: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onNew: () -> Unit,
    onOpen: (SkillBundle) -> Unit,
) {
    val bundles = state.bundles
    val error = state.loadError
    AdminPage(stringResource(Res.string.st3_bundles_title), onBack, subtitle = profile, loading = bundles == null && error == null, onRefresh = onRefresh) {
        AdminNews(notice)
        if (bundles == null) {
            if (error != null) AdminLoadError(error, onRefresh) else AdminLoading()
            return@AdminPage
        }
        // The list as it was read before stays under why it couldn't be read again.
        if (error != null) AdminOutcome(noticeText(error), running = false, failed = true, modifier = Modifier.padding(horizontal = LunaRowInset))
        val about = stringResource(Res.string.st3_bundles_intro)
        if (bundles.isEmpty()) AdminStatement(stringResource(Res.string.st3_bundles_none), about) else PageParagraph(about)
        AdminPageKey(stringResource(Res.string.st3_bundle_new), onClick = onNew, enabled = busy == null, icon = Glyphs.Plus)
        if (bundles.isNotEmpty()) {
            Column {
                for (bundle in bundles) {
                    val use = bundle.description.trim()
                    val skills = bundle.skills.joinToString(", ")
                    AdminRow(
                        "/" + bundle.slug, use.ifEmpty { skills }, lineInk = Theme[colors][if (use.isEmpty()) textTertiary else textSecondary],
                        more = skills.takeIf { use.isNotEmpty() }, onClick = { onOpen(bundle) },
                    )
                }
            }
        }
    }
}

/** One bundle: what it is for, the skills it loads, what Hermes is told with them, and taking it away, which leaves the skills. */
@Composable
private fun BundlePage(bundle: SkillBundle, notice: AdminNotice?, busy: String?, onBack: () -> Unit, onDelete: () -> Unit) {
    val command = "/" + bundle.slug
    AdminPage(command, onBack, subtitle = stringResource(Res.string.moon_skills_bundle_how)) {
        AdminNews(notice)
        if (bundle.description.isNotBlank()) PageSentence(bundle.description.trim())
        if (bundle.skills.isNotEmpty()) {
            PagePart(stringResource(Res.string.moon_skills_bundle_loads)) {
                Column(Modifier.padding(horizontal = LunaRowInset), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (skill in bundle.skills) Text(skill, style = lunaRowWords, color = Theme[colors][text])
                }
            }
        }
        if (bundle.instruction.isNotBlank()) PagePart(stringResource(Res.string.moon_skills_bundle_told)) { PageParagraph(bundle.instruction.trim()) }
        AdminDangerWords(stringResource(Res.string.st3_bundle_delete_named, command), onDelete, enabled = busy == null)
    }
}

/** A bundle as it is filled in, until the gateway has it. */
private class BundleDraft {
    val name = TextFieldState()
    val description = TextFieldState()
    val instruction = TextFieldState()
    val picked = mutableStateListOf<String>()

    /** Create was pressed: from then on the page says what is missing. */
    var tried by mutableStateOf(false)

    /** The gateway was asked to make it. */
    var sent by mutableStateOf(false)

    fun problems(state: BundlesState): List<BundleProblem> = SkillBundlesApi.problems(name.text.toString(), picked, state.bundles.orEmpty(), state.skills.toSet())
}

/** The form of a new bundle. Its skills are ticked in a sheet of their own, so that the key stays near however many there are. */
@Composable
private fun NewBundlePage(draft: BundleDraft, state: BundlesState, profile: String?, notice: AdminNotice?, busy: String?, onBack: () -> Unit, onCreate: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val problems = if (draft.tried) draft.problems(state) else emptyList()
    AdminPage(stringResource(Res.string.st3_bundle_new), onBack, subtitle = profile) {
        AdminNews(notice)
        Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
            val slug = SkillBundlesApi.slugOf(draft.name.text.toString())
            TextField(
                draft.name, label = stringResource(Res.string.st3_bundle_name), placeholder = "research",
                supportingText = if (slug.isNotEmpty()) stringResource(Res.string.st3_bundle_command, "/$slug") else null,
                error = problems.firstOrNull { it != BundleProblem.NoSkills }?.let { bundleProblemText(it) },
            )
            val none = BundleProblem.NoSkills in problems
            AdminRow(
                pluralStringResource(Res.plurals.st3_bundle_pick, draft.picked.size, draft.picked.size),
                when {
                    none -> stringResource(Res.string.st3_bundle_no_skills)
                    draft.picked.isEmpty() -> stringResource(Res.string.moon_skills_bundle_pick)
                    else -> draft.picked.joinToString(", ")
                },
                icon = Glyphs.ListChecks, lineInk = Theme[colors][if (none) danger else textTertiary], enabled = state.skills.isNotEmpty(), onClick = { picking = true },
            )
            TextField(draft.description, label = stringResource(Res.string.st3_bundle_description), singleLine = false, maxLines = 3)
            TextField(
                draft.instruction, label = stringResource(Res.string.st3_bundle_instruction),
                supportingText = stringResource(Res.string.st3_bundle_instruction_hint), singleLine = false, maxLines = 4,
            )
        }
        AdminPageKey(
            stringResource(Res.string.st3_bundle_create), enabled = busy == null, loading = busy == "create",
            onClick = {
                draft.tried = true
                if (draft.problems(state).isEmpty()) onCreate()
            },
        )
    }
    SkillPicker(state.skills.takeIf { picking }, draft.picked, onDone = { picking = false })
}

/** The [skills] a bundle can load, each to tick. More than a screen holds can be narrowed, and what is ticked stays so. */
@Composable
private fun SkillPicker(skills: List<String>?, picked: MutableList<String>, onDone: () -> Unit) {
    val find = remember { TextFieldState() }
    AdminSheet(skills, onDone, keys = { AdminSheetKey(stringResource(Res.string.st3_done), onClick = onDone) }) { all ->
        LunaSheetTitle(pluralStringResource(Res.plurals.st3_bundle_pick, picked.size, picked.size))
        if (all.size > FIND_FROM) {
            TextField(
                find, Modifier.padding(start = LunaSheetCardEdge, end = LunaSheetCardEdge, bottom = 8.dp),
                placeholder = pluralStringResource(Res.plurals.sessions_search_skills, all.size, all.size), leadingIcon = Glyphs.Search, clearable = true,
            )
        }
        val query = find.text.toString()
        val found = all.filter { workspaceFinds(query, it) }
        if (found.isEmpty()) AdminSheetWords(stringResource(Res.string.sessions_no_skills_match, query.trim()))
        LunaSheetCard {
            for (skill in found) PickSkill(skill, skill in picked) { if (skill in picked) picked.remove(skill) else picked.add(skill) }
        }
    }
}

/** From how many skills on the picker has a field to find one in. */
private const val FIND_FROM = 8

@Composable
private fun PickSkill(name: String, picked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .toggleable(value = picked, role = Role.Checkbox) { onToggle() }
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = LunaSheetRowEdge, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = lunaRowWords, color = Theme[colors][text], modifier = Modifier.weight(1f))
        PickMark(picked)
    }
}

@Composable
private fun bundleProblemText(p: BundleProblem): String = stringResource(
    when (p) {
        BundleProblem.NoName -> Res.string.st3_bundle_no_name
        BundleProblem.BadName -> Res.string.st3_bundle_bad_name
        BundleProblem.ReservedName -> Res.string.st3_bundle_reserved
        BundleProblem.Taken -> Res.string.st3_bundle_taken
        BundleProblem.NoSkills -> Res.string.st3_bundle_no_skills
    },
)
