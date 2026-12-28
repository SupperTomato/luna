package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.skilltools.SkillAnswerField
import dev.hermeskotlin.core.skilltools.SkillAnswers
import dev.hermeskotlin.core.skilltools.SkillDraft
import dev.hermeskotlin.core.skilltools.SkillProblem
import dev.hermeskotlin.core.skilltools.SkillProblemKind
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.icons.BookOpen
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminConfirmSheet
import dev.hermeskotlin.ui.admin.AdminEntryOver
import dev.hermeskotlin.ui.admin.AdminNotice
import dev.hermeskotlin.ui.admin.AdminPage
import dev.hermeskotlin.ui.admin.AdminPageKey
import dev.hermeskotlin.ui.admin.AdminSessionExpiry
import dev.hermeskotlin.ui.admin.AdminStatement
import dev.hermeskotlin.ui.admin.AdminTextPage
import dev.hermeskotlin.ui.admin.comesIntoSight
import dev.hermeskotlin.ui.admin.noticeText
import dev.hermeskotlin.ui.admin.rememberAdminConfirm
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.workspace.WordKey
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Teaching Hermes a routine: a few questions, then the SKILL.md written from the answers to read through, which is saved
 * on a yes. Back goes from the draft to the answers before it leaves the page.
 */
@Composable
internal fun TeachSkillPage(gateway: SavedGateway, profile: String?, onBack: () -> Unit, onSaved: () -> Unit) {
    val model: SkillAuthoringViewModel = koinViewModel(key = "st3-teach-${profile ?: "default"}")
    LaunchedEffect(gateway, profile) {
        model.onSaved = onSaved
        model.bind(gateway.gatewayUrl, profile)
    }
    DisposableEffect(model) { onDispose { model.unbind() } }
    AdminSessionExpiry(model, onBack)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    // Kept while the draft is read; nothing typed is kept once the page closes.
    val routine = remember { Routine() }
    DisposableEffect(routine) { onDispose { routine.clear() } }
    val saved = state.savedName
    if (saved != null) {
        TaughtPage(saved, onDone = onBack)
    } else {
        val edit = {
            // Why one draft wasn't saved says nothing of the next.
            model.dismissNotice()
            model.backToForm()
        }
        AdminEntryOver(
            state.draft, onClose = edit,
            entry = { draft ->
                val name = state.answers?.name.orEmpty()
                val save = stringResource(Res.string.st3_teach_save)
                val ask = AdminAsk(
                    save,
                    if (profile != null) stringResource(Res.string.st3_teach_save_ask_profile, name, profile) else stringResource(Res.string.st3_teach_save_ask, name),
                    save,
                ) { model.save() }
                DraftPage(name, draft, notice, saving = busy == "save", onEdit = edit, onSave = { confirm.ask(ask) })
            },
        ) {
            QuestionsPage(routine, profile, onBack, onReview = { model.review(it) })
        }
    }
    AdminConfirmSheet(confirm)
}

/** What is typed into the form. */
private class Routine {
    val whenToUse = TextFieldState()
    val steps = TextFieldState()
    val doneWhen = TextFieldState()
    val askWhen = TextFieldState()
    val name = TextFieldState()

    fun answers() = SkillAnswers(name.text.toString(), whenToUse.text.toString(), SkillDraft.stepsFromLines(steps.text.toString()), doneWhen.text.toString(), askWhen.text.toString())

    /** Without a name of its own the skill takes one from when it is used. */
    fun nameIt() {
        if (name.text.isNotBlank()) return
        val suggested = SkillDraft.suggestName(whenToUse.text.toString().take(40))
        if (suggested.isNotEmpty()) name.edit { replace(0, length, suggested) }
    }

    fun clear() = listOf(whenToUse, steps, doneWhen, askWhen, name).forEach { it.clearText() }
}

/** The question a try stopped at. Each try makes one of its own, so that the page goes there again. */
private class Stop(val question: SkillAnswerField)

/** The first of the page's questions with a problem: the name is asked for last, though its problem is the first of the list. */
internal fun firstToMend(problems: List<SkillProblem>): SkillAnswerField? =
    (problems.firstOrNull { it.field != SkillAnswerField.Name } ?: problems.firstOrNull())?.field

/** The questions, one under another on the page. What keeps the answers from being drafted stands under its field from the first try on. */
@Composable
private fun QuestionsPage(routine: Routine, profile: String?, onBack: () -> Unit, onReview: (SkillAnswers) -> Unit) {
    var tried by remember { mutableStateOf(false) }
    var stop by remember { mutableStateOf<Stop?>(null) }
    val problems = if (tried) SkillDraft.problems(routine.answers()) else emptyList()
    AdminPage(stringResource(Res.string.st3_teach_title), onBack, subtitle = profile) {
        PageParagraph(stringResource(Res.string.st3_teach_intro))
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            TextField(
                routine.whenToUse, sightOf(stop) { it == SkillAnswerField.WhenToUse },
                label = stringResource(Res.string.st3_teach_when), placeholder = stringResource(Res.string.st3_teach_when_example),
                singleLine = false, maxLines = 5, error = problemOf(problems, SkillAnswerField.WhenToUse),
            )
            val step = problems.firstNotNullOfOrNull { problem -> (problem.field as? SkillAnswerField.Step)?.let { it.number to problem.kind } }
            TextField(
                routine.steps, sightOf(stop) { it is SkillAnswerField.Step },
                label = stringResource(Res.string.st3_teach_steps), placeholder = stringResource(Res.string.st3_teach_steps_example),
                supportingText = stringResource(Res.string.st3_teach_steps_hint), singleLine = false, maxLines = 12,
                error = step?.let { (number, kind) -> stringResource(Res.string.st3_teach_step_problem, number, problemText(kind)) },
            )
            TextField(
                routine.doneWhen, sightOf(stop) { it == SkillAnswerField.DoneWhen },
                label = stringResource(Res.string.st3_teach_done), placeholder = stringResource(Res.string.st3_teach_done_example),
                singleLine = false, maxLines = 4, error = problemOf(problems, SkillAnswerField.DoneWhen),
            )
            TextField(
                routine.askWhen, sightOf(stop) { it == SkillAnswerField.AskWhen },
                label = stringResource(Res.string.st3_teach_ask), placeholder = stringResource(Res.string.st3_teach_ask_example),
                singleLine = false, maxLines = 4, error = problemOf(problems, SkillAnswerField.AskWhen),
            )
            // Last: once the rest is written one knows what to call it, and left blank it is named after the first answer.
            TextField(
                routine.name, sightOf(stop) { it == SkillAnswerField.Name },
                label = stringResource(Res.string.st3_teach_name), placeholder = "weekly-report",
                supportingText = stringResource(Res.string.st3_teach_name_hint), error = problemOf(problems, SkillAnswerField.Name),
            )
        }
        AdminPageKey(
            stringResource(Res.string.st3_teach_review), icon = Glyphs.BookOpen,
            onClick = {
                tried = true
                routine.nameIt()
                val answers = routine.answers()
                stop = firstToMend(SkillDraft.problems(answers))?.let { Stop(it) }
                onReview(answers)
            },
        )
    }
}

/** Brings the field of the question a try stopped at into sight: the key that tries stands at the end of a long page. */
@Composable
private fun sightOf(stop: Stop?, asks: (SkillAnswerField) -> Boolean): Modifier =
    if (stop != null && asks(stop.question)) Modifier.comesIntoSight(stop) else Modifier

@Composable
private fun problemOf(problems: List<SkillProblem>, question: SkillAnswerField): String? = problems.firstOrNull { it.field == question }?.let { problemText(it.kind) }

/** The file as it would be saved, on a well as large as the page, with the key that saves it at the foot. */
@Composable
private fun DraftPage(name: String, draft: String, notice: AdminNotice?, saving: Boolean, onEdit: () -> Unit, onSave: () -> Unit) {
    AdminTextPage(
        name, onBack = onEdit, subtitle = stringResource(Res.string.st3_teach_draft),
        foot = {
            if (notice != null) FootRefusal(noticeText(notice))
            Row(Modifier.fillMaxWidth().padding(horizontal = PageGutter), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                WordKey(stringResource(Res.string.st3_teach_edit), onClick = onEdit, enabled = !saving)
                Button(stringResource(Res.string.st3_teach_save), onClick = onSave, modifier = Modifier.weight(1f), size = ButtonSize.Large, enabled = !saving, loading = saving)
            }
        },
    ) { end ->
        val scroll = rememberScrollState()
        ScrollbarBox(scroll, Modifier.fillMaxSize(), bottomInset = end) {
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(start = PageGutter, end = PageGutter, top = 20.dp, bottom = end + 40.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Text(stringResource(Res.string.st3_teach_review_hint), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                CopyableOnDesktop { Text(draft, style = Theme[typography][code], color = Theme[colors][text]) }
            }
        }
    }
}

/** That Hermes has it, and what one can do with it from here. */
@Composable
private fun TaughtPage(name: String, onDone: () -> Unit) {
    AdminPage(stringResource(Res.string.st3_teach_title), onBack = onDone) {
        AdminStatement(stringResource(Res.string.st3_teach_saved, name), aside = { PhaseMark(1f, size = 22.dp) })
        PageParagraph(stringResource(Res.string.st3_teach_saved_hint, name))
        AdminPageKey(stringResource(Res.string.st3_done), onClick = onDone)
    }
}

@Composable
private fun problemText(kind: SkillProblemKind): String = stringResource(
    when (kind) {
        SkillProblemKind.Missing -> Res.string.st3_teach_missing
        SkillProblemKind.BadName -> Res.string.st3_teach_bad_name
        SkillProblemKind.Secret -> Res.string.st3_teach_secret
        SkillProblemKind.RawValue -> Res.string.st3_teach_raw_value
        SkillProblemKind.TooLong -> Res.string.st3_teach_too_long
    },
)
