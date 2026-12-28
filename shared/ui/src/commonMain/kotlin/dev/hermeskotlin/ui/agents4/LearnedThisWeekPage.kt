package dev.hermeskotlin.ui.agents4

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.GraduationCap
import dev.hermeskotlin.designsystem.icons.Info
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Sparkles
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.agents4.LearnedSkill
import dev.hermeskotlin.core.agents4.LearnedSkillChange
import dev.hermeskotlin.core.agents4.LearnedSkills
import dev.hermeskotlin.core.agents4.LearnedSkillsApi
import dev.hermeskotlin.core.agents4.learnedEpochSeconds
import dev.hermeskotlin.core.chat.CheckpointDiff
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.admin.AdminHint
import dev.hermeskotlin.ui.admin.AdminLoadError
import dev.hermeskotlin.ui.admin.AdminNotice
import dev.hermeskotlin.ui.admin.AdminScaffold
import dev.hermeskotlin.ui.admin.LunaHermesInset
import dev.hermeskotlin.ui.admin.LunaHermesNotice
import dev.hermeskotlin.ui.admin.LunaHermesStat
import dev.hermeskotlin.ui.admin.LunaHermesTone
import dev.hermeskotlin.ui.chat.DiffText
import dev.hermeskotlin.ui.components.relativeTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaIconTile
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaMirrored
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Where the page's read stands. */
internal sealed interface LearnedLoad {
    data object Loading : LearnedLoad
    data class Ready(val learned: LearnedSkills) : LearnedLoad
    data class Failed(val why: String) : LearnedLoad
}

/**
 * Learned this week: the skills Hermes created on its own and the ones it improved in the last seven days, with a
 * headline count and each improved skill's changes as diffs. Read once as the page opens (and on Refresh).
 */
@Composable
internal fun LearnedThisWeekPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit) {
    val api = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<LearnedSkillsApi>() }.getOrNull() }
    var load by remember { mutableStateOf<LearnedLoad>(LearnedLoad.Loading) }
    var reads by remember { mutableIntStateOf(0) }
    LaunchedEffect(gateway, profile, reads) {
        load = LearnedLoad.Loading
        load = when (val got = api?.week(gateway, profile, nowEpochSeconds = kotlin.time.Clock.System.now().epochSeconds)) {
            is ApiResult.Success -> LearnedLoad.Ready(got.value)
            is ApiResult.Failed -> LearnedLoad.Failed(got.message)
            is ApiResult.Unavailable -> LearnedLoad.Failed(got.message)
            null -> LearnedLoad.Failed("")
            else -> LearnedLoad.Failed(got.toString())
        }
    }
    LearnedThisWeekView(load, profile, onBack = onBack, onRefresh = { reads++ })
}

/** The page as drawn, apart from its read, so snapshots can draw it from sample data. */
@Composable
internal fun LearnedThisWeekView(load: LearnedLoad, profile: String?, onBack: () -> Unit, onRefresh: () -> Unit, open: String? = null) {
    AdminScaffold(stringResource(Res.string.ag4_learned_title), onBack, subtitle = profile, loading = load is LearnedLoad.Loading, onRefresh = onRefresh) {
        when (load) {
            LearnedLoad.Loading -> PageRowsLoading(rows = 5)
            is LearnedLoad.Failed -> AdminLoadError(AdminNotice(raw = load.why, error = true), onRefresh)
            is LearnedLoad.Ready -> LearnedBody(load.learned, open)
        }
    }
}

/** How many skills it was, as the page's one large figure, then the skills by name, one of them open at a time. */
@Composable
private fun LearnedBody(learned: LearnedSkills, open: String?) {
    var expanded by remember { mutableStateOf(open) }
    val toggle = { skill: String -> expanded = if (expanded == skill) null else skill }
    LunaHermesStat(
        value = learned.count.toString(),
        caption = stringResource(Res.string.ag4_learned_headline),
        modifier = Modifier.padding(horizontal = LunaHermesInset),
        big = true,
    )
    if (!learned.fromPlugin) {
        LunaHermesNotice(Glyphs.Info, stringResource(Res.string.ag4_learned_needs_plugin), LunaHermesTone.Info)
    } else if (learned.ledgerOff) {
        LunaHermesNotice(Glyphs.Info, stringResource(Res.string.ag4_learned_ledger_off), LunaHermesTone.Info)
    }
    if (learned.count == 0) {
        AdminHint(stringResource(Res.string.ag4_learned_none))
        return
    }
    SkillGroup(stringResource(Res.string.ag4_learned_new), learned.created, learned, expanded, toggle)
    SkillGroup(
        stringResource(if (learned.fromPlugin) Res.string.ag4_learned_improved else Res.string.ag4_learned_active),
        learned.improved, learned, expanded, toggle,
    )
}

@Composable
private fun SkillGroup(name: String, skills: List<LearnedSkill>, learned: LearnedSkills, expanded: String?, onToggle: (String) -> Unit) {
    if (skills.isEmpty()) return
    LunaGroup(name, flat = true) {
        for (skill in skills) SkillRow(skill, learned, expanded == skill.name) { onToggle(skill.name) }
    }
}

/** One skill on the page itself. One whose changes are known opens to them, and only that one has an arrow. */
@Composable
private fun SkillRow(skill: LearnedSkill, learned: LearnedSkills, expanded: Boolean, onToggle: () -> Unit) {
    val changes = remember(learned, skill.name) { learned.changesOf(skill.name).filter { it.diff.isNotBlank() } }
    val opens = changes.isNotEmpty()
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (LocalDesktopLayout.current) 52.dp else 62.dp)
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .then(if (opens) Modifier.handCursor().clickable(role = Role.Button, onClick = onToggle) else Modifier)
                .padding(horizontal = LunaHermesInset, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LunaIconTile(if (skill.new) Glyphs.Sparkles else Glyphs.GraduationCap)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(skill.name, style = lunaRowWords, color = Theme[colors][text])
                Text(skillFacts(skill), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
            if (opens) {
                UnstyledIcon(
                    if (expanded) Glyphs.ChevronDown else Glyphs.ChevronRight,
                    contentDescription = stringResource(if (expanded) Res.string.ag4_learned_hide_changes else Res.string.ag4_learned_show_changes),
                    tint = Theme[colors][textTertiary],
                    modifier = Modifier.size(16.dp).lunaMirrored(),
                )
            }
        }
        if (expanded) {
            for (change in changes) {
                // Under the skill's own words; the diff has the width of a pane, as code needs it.
                Text(
                    changeLine(change),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textSecondary],
                    modifier = Modifier.padding(start = RowWordsStart, end = LunaHermesInset, top = 4.dp, bottom = 8.dp),
                )
                DiffWell(Modifier.padding(bottom = 12.dp)) { DiffText(CheckpointDiff(diff = change.diff)) }
            }
        }
    }
}

/** How a skill came about, how often it was changed and used: "Made by Hermes, 2d, used 2×". */
@Composable
private fun skillFacts(skill: LearnedSkill): String {
    val parts = mutableListOf<String>()
    if (skill.new) {
        parts += stringResource(if (skill.createdBy == "learn") Res.string.ag4_learned_taught else Res.string.ag4_learned_made)
        learnedEpochSeconds(skill.createdAt)?.let { parts += relativeTime(it.toDouble()) }
    }
    if (skill.patchCount > 0) {
        parts += stringResource(Res.string.ag4_learned_patched, skill.patchCount)
        if (!skill.new) learnedEpochSeconds(skill.lastPatchedAt)?.let { parts += relativeTime(it.toDouble()) }
    }
    parts += stringResource(Res.string.ag4_learned_used, skill.useCount)
    return parts.asFacts()
}

/** What was done to a skill, by whom and when: "Changed, by Hermes, 2d". */
@Composable
private fun changeLine(change: LearnedSkillChange): String {
    val done = skillChangeWords(change.action)
    val who = when (change.actor) {
        "agent" -> stringResource(Res.string.ag4_learned_by_hermes)
        "curator" -> stringResource(Res.string.ag4_learned_by_curator)
        "user" -> stringResource(Res.string.ag4_learned_by_you)
        else -> change.actor.orEmpty()
    }
    return listOf(
        if (done != null) stringResource(done) else change.action.orEmpty().replace('_', ' '),
        who,
        learnedEpochSeconds(change.ts)?.let { relativeTime(it.toDouble()) }.orEmpty(),
        if (change.truncated) stringResource(Res.string.ag4_learned_cut) else "",
    ).asFacts()
}

private fun List<String>.asFacts(): String = filter { it.isNotBlank() }.joinToString(", ").replaceFirstChar { it.uppercase() }

/** The ledger's word for a change to a skill in plain words; null for one Luna doesn't know, which is shown as it came. */
internal fun skillChangeWords(action: String?): StringResource? = when (action) {
    "create" -> Res.string.moon_work_skill_created
    "patch", "edit" -> Res.string.moon_work_skill_changed
    "write_file" -> Res.string.moon_work_skill_file
    "archive" -> Res.string.moon_work_skill_archived
    "delete" -> Res.string.moon_work_skill_deleted
    "rollback" -> Res.string.moon_work_skill_restored
    else -> null
}

/** "Learned this week" beside Teach and Bundles on the Skills page: opens the page. */
@Composable
fun LearnedThisWeekButton(gateway: GatewayUrl, profile: String?) {
    Button(
        stringResource(Res.string.ag4_learned_title),
        onClick = { Agents4Pages.open(Agents4Page.Learned(gateway, profile)) },
        variant = ButtonVariant.Secondary,
        size = ButtonSize.Small,
        leadingIcon = Glyphs.GraduationCap,
    )
}
