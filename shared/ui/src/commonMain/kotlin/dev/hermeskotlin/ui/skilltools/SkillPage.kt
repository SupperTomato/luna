package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.capabilities.Skill
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.core.skilltools.SkillBundlesApi
import dev.hermeskotlin.core.skilltools.SkillContent
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.admin.AdminPage
import dev.hermeskotlin.ui.admin.AdminRow
import dev.hermeskotlin.ui.admin.AdminTextLoading
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.CapabilitiesActions
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.workspace.WordKey
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A skill's own text: on its way, here, or not to be had and why. */
private sealed interface Reading {
    data object Underway : Reading
    class Done(val skill: SkillContent) : Reading
    class Failed(val why: String?) : Reading
}

/**
 * One skill, written as a catalogue would: its name, what it does in a paragraph, whether new chats have it and whether
 * Hermes may rewrite it, when Hermes turns to it, what it may touch, and then the text itself, which [read] fetches.
 * Without [read] (a preview) the page ends before the text. A skill the hub installed can be taken off again at the end;
 * [removing], that is under way.
 */
@Composable
internal fun SkillPage(
    skill: Skill,
    actions: CapabilitiesActions,
    onBack: () -> Unit,
    removing: Boolean = false,
    read: (suspend (String) -> ApiResult<SkillContent>)? = null,
) {
    var attempt by remember(skill.name) { mutableIntStateOf(0) }
    val reader by rememberUpdatedState(read)
    val reading by produceState<Reading>(Reading.Underway, skill.name, attempt) {
        value = Reading.Underway
        value = when (val result = reader?.invoke(skill.name)) {
            null -> return@produceState
            is ApiResult.Success -> Reading.Done(result.value)
            else -> Reading.Failed(result.errorMessage)
        }
    }
    AdminPage(skill.name, onBack, subtitle = skillOrigin(skill)) {
        if (skill.description.isNotBlank()) PageSentence(skill.description.trim())
        LunaGroup(title = null) {
            SwitchRow(stringResource(Res.string.moon_skills_use), null, skill.enabled, { actions.setSkillEnabled(skill, it) })
            Divider()
            SkillLockRow(skill.locked) { actions.setSkillLocked(skill, it) }
        }
        PagePart(stringResource(Res.string.moon_skills_when)) {
            PageParagraph(
                if (skill.enabled) stringResource(Res.string.moon_skills_when_on, "/" + SkillBundlesApi.slugOf(skill.name))
                else stringResource(Res.string.moon_skills_when_off),
            )
        }
        val text = (reading as? Reading.Done)?.skill
        PagePart(stringResource(Res.string.moon_skills_touch)) {
            PageParagraph(stringResource(Res.string.moon_skills_touch_detail))
            if (text != null) SkillFactLines(remember(text) { skillFacts(text.content) })
        }
        if (read != null) SkillText(skill.name, reading, onRetry = { attempt++ })
        if (skill.provenance == "hub") {
            AdminRow(
                stringResource(Res.string.sessions_uninstall), danger = true, enabled = !removing,
                end = if (removing) { { Spinner(Modifier.size(18.dp)) } } else null,
                onClick = { actions.uninstallSkill(skill) },
            )
        }
    }
}

/** Where a skill stands in the list, where it came from, and how much Hermes has used it. */
@Composable
private fun skillOrigin(skill: Skill): String = listOfNotNull(
    skill.category?.let(::partName)?.takeIf { it.isNotBlank() },
    when (skill.provenance) {
        "bundled" -> stringResource(Res.string.moon_skills_from_hermes)
        "hub" -> stringResource(Res.string.moon_skills_from_hub)
        "external" -> stringResource(Res.string.moon_skills_from_folder)
        "agent" -> stringResource(Res.string.moon_skills_from_itself)
        else -> null
    },
    if (skill.usage > 0) pluralStringResource(Res.plurals.moon_skills_used, skill.usage, skill.usage) else stringResource(Res.string.moon_skills_unused),
).joinToString(", ").replaceFirstChar { it.uppercase() }

/** A category as a name: the gateway's own is a folder's, in small letters with dashes for spaces. */
internal fun partName(category: String): String = category.split('-', '_', ' ').filter { it.isNotBlank() }
    .joinToString(" ") { WRITTEN[it.lowercase()] ?: it }
    .replaceFirstChar { if (category.trim().lowercase().startsWith("ios") || category.trim().lowercase().startsWith("macos")) it else it.uppercaseChar() }

/** How the short words usual in such names are written, which a folder has in small letters. */
private val WRITTEN = (
    "AI API APIs CLI CRM CSS GPU HTML IoT JSON LLM LLMs MCP ML MLOps NLP OCR OS PDF QA SaaS SEO SQL SSH TTS UI URL UX VR 3D " +
        "DevOps GitHub GitLab iOS macOS YouTube"
    ).split(' ').associateBy { it.lowercase() }

/** What the text says it works with, a line each, or that it names nothing. */
@Composable
internal fun SkillFactLines(facts: SkillFacts) {
    if (facts.none) return PageParagraph(stringResource(Res.string.moon_skills_touch_none))
    Column {
        if (facts.toolsets.isNotEmpty()) PageFact(stringResource(Res.string.st3_quick_toolsets), facts.toolsets.joinToString(", "), mono = true)
        if (facts.tools.isNotEmpty()) PageFact(stringResource(Res.string.moon_skills_fact_tools), facts.tools.joinToString(", "), mono = true)
        if (facts.programs.isNotEmpty()) PageFact(stringResource(Res.string.moon_skills_fact_programs), facts.programs.joinToString(", "), mono = true)
        if (facts.keys.isNotEmpty()) PageFact(stringResource(Res.string.st3_setup_keys), facts.keys.joinToString(", "), mono = true)
        if (facts.systems.isNotEmpty()) PageFact(stringResource(Res.string.moon_skills_fact_systems), facts.systems.joinToString(", "))
    }
}

/** The text itself, as Hermes reads it, and the file it is kept in. */
@Composable
private fun SkillText(name: String, reading: Reading, onRetry: () -> Unit) {
    PagePart(stringResource(Res.string.moon_skills_text)) {
        when (reading) {
            Reading.Underway -> AdminTextLoading(side = LunaRowInset)
            is Reading.Failed -> {
                val failed = stringResource(Res.string.moon_skills_text_failed)
                AdminOutcome(reading.why?.takeIf { it.isNotBlank() } ?: failed, running = false, failed = true, modifier = Modifier.padding(horizontal = LunaRowInset))
                WordKey(stringResource(Res.string.app_try_again), onClick = onRetry, modifier = Modifier.padding(horizontal = LunaRowInset))
            }
            is Reading.Done -> {
                val words = remember(reading, name) { skillReading(reading.skill.content, name) }
                Box(Modifier.padding(horizontal = LunaRowInset)) { CopyableOnDesktop { MarkdownText(words) } }
                if (reading.skill.path.isNotBlank()) PageFact(stringResource(Res.string.moon_skills_file), reading.skill.path, Modifier.padding(top = 12.dp), mono = true)
            }
        }
    }
}
