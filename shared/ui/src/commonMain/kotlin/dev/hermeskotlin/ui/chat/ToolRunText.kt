package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ShellSummary
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.ToolRunCategory
import dev.hermeskotlin.core.chat.ToolRunClause
import dev.hermeskotlin.core.chat.ToolRuns
import dev.hermeskotlin.core.chat.TranscriptEvent
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A reply's finished calls as Hermes Desktop shows them: the calls between edits (and other cards that are the point of
 * the turn: a question, a picture, a delegation) fold into one line each, "Explored 3 files, ran 2 commands", and each
 * card stands on its own, in the order they ran. A silent run or a routine's keeps its one line.
 */
@Composable
internal fun Tools(
    tools: List<ToolActivity>, messageKey: String, inlineDetails: Boolean = false, silent: Boolean = false,
    routine: TranscriptEvent.Routine? = null, reasoning: String? = null,
) {
    val runs = remember(tools) { ToolRuns.split(tools) }
    if (silent || routine != null || runs.size <= 1) {
        // A lone schedule, board or memory call shows its receipt card (chatextras4/ReceiptCards.kt).
        dev.hermeskotlin.ui.chatextras4.ChatExtras4ReceiptOr(if (silent || routine != null) emptyList() else tools) {
            ToolsRun(tools, messageKey, inlineDetails, silent, routine, reasoning)
        }
        return
    }
    runs.forEachIndexed { index, run ->
        key(run.first().id) {
            dev.hermeskotlin.ui.chatextras4.ChatExtras4ReceiptOr(run) {
                ToolsRun(run, messageKey, inlineDetails, reasoning = reasoning.takeIf { index == 0 })
            }
        }
    }
}

/** A run's line: its clauses in Desktop's order, the first capitalised, then how many calls failed. */
@Composable
internal fun toolRunTitle(tools: List<ToolActivity>): String {
    val summary = remember(tools) { ToolRuns.summarize(tools) }
    // Where the verb leads the clause (English, Spanish…), clauses after the first start lower-case, as Desktop's.
    val lower = stringResource(Res.string.port2_run_lowercase_joins) == "yes"
    val parts = summary.clauses.map { clauseText(it) } +
        listOfNotNull(summary.failed.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.port2_run_failed, it, it) })
    if (parts.isEmpty()) return pluralStringResource(Res.plurals.chat_tools_ran, tools.size, tools.size)
    return parts.mapIndexed { index, text -> if (index == 0 || !lower) text else text.replaceFirstChar { it.lowercaseChar() } }
        .joinToString(", ")
}

@Composable
private fun clauseText(clause: ToolRunClause): String = when (clause) {
    is ToolRunClause.Counted -> pluralStringResource(counted(clause.category), clause.count, clause.count)
    is ToolRunClause.Named -> stringResource(named(clause.category), clause.target)
    is ToolRunClause.SkillsLoaded -> clause.target?.let { stringResource(Res.string.port2_run_skill_named, it) }
        ?: pluralStringResource(Res.plurals.port2_run_skills, clause.count, clause.count)
    ToolRunClause.SkillsListed -> stringResource(Res.string.port2_run_skills_listed)
}

private fun counted(category: ToolRunCategory): PluralStringResource = when (category) {
    ToolRunCategory.Edit -> Res.plurals.port2_run_edit
    ToolRunCategory.Explore -> Res.plurals.port2_run_explore
    ToolRunCategory.Search -> Res.plurals.port2_run_search
    ToolRunCategory.Read -> Res.plurals.port2_run_read
    ToolRunCategory.Browse -> Res.plurals.port2_run_browse
    ToolRunCategory.Interact -> Res.plurals.port2_run_interact
    ToolRunCategory.Analyze -> Res.plurals.port2_run_analyze
    ToolRunCategory.Run -> Res.plurals.port2_run_run
    ToolRunCategory.Delegate -> Res.plurals.port2_run_delegate
    ToolRunCategory.Other -> Res.plurals.port2_run_other
}

private fun named(category: ToolRunCategory): StringResource = when (category) {
    ToolRunCategory.Edit -> Res.string.port2_run_edit_named
    ToolRunCategory.Explore -> Res.string.port2_run_explore_named
    ToolRunCategory.Search -> Res.string.port2_run_search_named
    ToolRunCategory.Read -> Res.string.port2_run_read_named
    ToolRunCategory.Browse -> Res.string.port2_run_browse_named
    ToolRunCategory.Interact -> Res.string.port2_run_interact_named
    ToolRunCategory.Analyze -> Res.string.port2_run_analyze_named
    ToolRunCategory.Run -> Res.string.port2_run_run_named
    ToolRunCategory.Delegate -> Res.string.port2_run_delegate_named
    ToolRunCategory.Other -> Res.string.port2_run_other_named
}

/** [toolRunTitle] as a run's line draws it: the clause that says how many calls failed is in the danger colour. */
@Composable
internal fun toolRunWords(tools: List<ToolActivity>): AnnotatedString {
    val title = toolRunTitle(tools)
    val failed = tools.count { it.failed }
    if (failed == 0) return AnnotatedString(title)
    // The sentence ends with it.
    val clause = pluralStringResource(Res.plurals.port2_run_failed, failed, failed)
    val ink = Theme[colors][danger]
    return remember(title, clause, ink) {
        buildAnnotatedString {
            append(title)
            addStyle(SpanStyle(color = ink), (title.length - clause.length).coerceAtLeast(0), title.length)
        }
    }
}

/** The kinds of work a step is worded as. A tool that is none of them is said by its own name. */
internal enum class StepWork { Run, Read, Edit, Search, ReadPage, OpenPage, UseBrowser, LookAt, Draw, Delegate, Plan, Remember, LoadSkill, ListSkills, Other }

internal fun stepWork(tool: String): StepWork = when (tool) {
    "terminal", "shell", "bash", "execute_code" -> StepWork.Run
    "read_file", "file_read" -> StepWork.Read
    "write_file", "patch", "edit_file" -> StepWork.Edit
    "web_search", "search", "search_files", "session_search", "session_search_recall" -> StepWork.Search
    "web_extract", "fetch", "browser" -> StepWork.ReadPage
    "browser_navigate" -> StepWork.OpenPage
    "vision_analyze" -> StepWork.LookAt
    "image_generate" -> StepWork.Draw
    "delegate_task" -> StepWork.Delegate
    "todo" -> StepWork.Plan
    "memory" -> StepWork.Remember
    "skill_view" -> StepWork.LoadSkill
    "skills_list" -> StepWork.ListSkills
    else -> if (tool.startsWith("browser_")) StepWork.UseBrowser else StepWork.Other
}

/**
 * A step in plain words: what was done and to what ("Read backup.log"), or what is being done while it runs ("Reading
 * backup.log"). The moon beside it only tells how far the step is, so the words have to say what kind of work it is.
 */
@Composable
internal fun toolStepTitle(tool: ToolActivity): String {
    // With nothing said about what it was given, the gateway's summary of what came of it is a sentence of its own.
    if (tool.detail.isNullOrBlank()) tool.summary?.lineSequence()?.firstOrNull { it.isNotBlank() }?.let { return it.trim() }
    val work = remember(tool.name) { stepWork(tool.name) }
    val given = stepTarget(work, tool)
    return if (tool.running) doingWords(work, given, tool.name) else doneWords(work, given, tool)
}

/** What a step was done to, as its sentence names it; null when the call doesn't say it in words. */
@Composable
private fun stepTarget(work: StepWork, tool: ToolActivity): String? {
    val line = remember(tool.detail, tool.input) { toolDone(tool).detail } ?: return null
    return when (work) {
        StepWork.Run -> if (tool.name == "execute_code") line else shellWords(line)
        StepWork.Search -> "“$line”"
        StepWork.ReadPage, StepWork.OpenPage -> line.substringAfter("://").removePrefix("www.").trimEnd('/')
        else -> line
    }
}

/** A command without its plumbing (`cd`, `export`, `| tail`, exit echoes), with how many more it chained. */
@Composable
private fun shellWords(command: String): String {
    val shell = remember(command) { ShellSummary.of(command) }
    return when {
        shell.command.isEmpty() -> command
        shell.more == 0 -> shell.command
        else -> pluralStringResource(Res.plurals.port2_shell_more, shell.more, shell.command, shell.more)
    }
}

@Composable
private fun doneWords(work: StepWork, given: String?, tool: ToolActivity): String = when (work) {
    StepWork.Run -> wordsTo(given, Res.string.port2_run_run_named, Res.string.moon_work_ran)
    StepWork.Read -> wordsTo(given, Res.string.port2_run_read_named, Res.string.moon_work_read_file)
    StepWork.Edit -> wordsTo(given, Res.string.port2_run_edit_named, Res.string.moon_work_edited)
    StepWork.Search -> wordsTo(given, Res.string.port2_run_search_named, Res.string.moon_work_searched)
    StepWork.ReadPage -> wordsTo(given, Res.string.port2_run_read_named, Res.string.moon_work_read_page)
    StepWork.OpenPage -> wordsTo(given, Res.string.port2_run_browse_named, Res.string.moon_work_opened_page)
    // What was clicked is an element's id, which says nothing to a reader.
    StepWork.UseBrowser -> stringResource(Res.string.moon_work_used_browser)
    StepWork.LookAt -> stringResource(Res.string.moon_work_looked)
    StepWork.Draw -> stringResource(Res.string.moon_work_made_picture)
    StepWork.Delegate -> given?.let { stringResource(Res.string.port2_run_delegate_named, it) } ?: pluralStringResource(Res.plurals.port2_run_delegate, 1, 1)
    StepWork.Plan -> stringResource(Res.string.moon_work_planned)
    StepWork.Remember -> stringResource(Res.string.moon_work_remembered)
    StepWork.LoadSkill -> given?.let { stringResource(Res.string.port2_run_skill_named, it) } ?: pluralStringResource(Res.plurals.port2_run_skills, 1, 1)
    StepWork.ListSkills -> stringResource(Res.string.port2_run_skills_listed)
    StepWork.Other -> toolDone(tool).title.text().let { words -> given?.let { stringResource(Res.string.chat_detail_line, words, it) } ?: words }
}

/** The sentence that names what the step was [given], else the one that does without. */
@Composable
private fun wordsTo(given: String?, named: StringResource, unnamed: StringResource): String =
    if (given != null) stringResource(named, given) else stringResource(unnamed)

@Composable
private fun doingWords(work: StepWork, given: String?, tool: String): String = when (work) {
    StepWork.Run -> wordsTo(given, Res.string.moon_work_running, Res.string.chat_step_running_command)
    StepWork.Read -> wordsTo(given, Res.string.moon_work_reading, Res.string.chat_step_reading_file)
    StepWork.Edit -> wordsTo(given, Res.string.moon_work_editing, Res.string.chat_step_editing_file)
    StepWork.Search -> wordsTo(given, Res.string.moon_work_searching, Res.string.chat_step_searching_web)
    StepWork.ReadPage -> wordsTo(given, Res.string.moon_work_reading, Res.string.chat_step_reading_page)
    StepWork.OpenPage -> wordsTo(given, Res.string.moon_work_opening, Res.string.chat_step_reading_page)
    StepWork.UseBrowser -> stringResource(Res.string.moon_work_using_browser)
    StepWork.LookAt -> stringResource(Res.string.moon_work_looking)
    StepWork.Draw -> stringResource(Res.string.moon_work_making_picture)
    StepWork.Delegate -> stringResource(Res.string.chat_step_delegating)
    StepWork.Plan -> stringResource(Res.string.moon_work_planning)
    StepWork.Remember -> stringResource(Res.string.moon_work_remembering)
    StepWork.LoadSkill, StepWork.ListSkills, StepWork.Other ->
        stringResource(Res.string.chat_step_using, tool.replace('_', ' ')).let { words -> given?.let { stringResource(Res.string.chat_detail_line, words, it) } ?: words }
}

/**
 * A reasoning block's heading once it's done, as Desktop words it: "Thought for 12s" ("1:05" past a minute), "Thought
 * briefly" under a second; null while it streams or when it wasn't timed (a reply read back from the transcript).
 */
@Composable
internal fun thoughtLabel(seconds: Double?, streaming: Boolean): String? {
    if (streaming || seconds == null || !seconds.isFinite()) return null
    if (seconds < 1) return stringResource(Res.string.port2_thought_briefly)
    val whole = seconds.toLong()
    val elapsed = if (whole < 60) "${whole}s" else "${whole / 60}:${(whole % 60).toString().padStart(2, '0')}"
    return stringResource(Res.string.port2_thought_for, elapsed)
}
