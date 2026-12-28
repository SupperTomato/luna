package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.TextInput
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.UnstyledTextField
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.cron.DeliveryTarget
import dev.hermeskotlin.core.cron.Routines
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.core.models.displayProviderName
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentStroke
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.SegmentedControl
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.commitComposingOnEnter
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.scrollbar
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.input
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.Shortcut
import dev.hermeskotlin.ui.ShortcutHandler
import dev.hermeskotlin.ui.components.LocalMoment
import dev.hermeskotlin.ui.components.LunaTopBar
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import dev.hermeskotlin.ui.components.fill
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.keysLabel
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaValueRow
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource

/**
 * The form for a new or existing scheduled job, read as a sentence one fills in: what it does, when it runs, where the
 * answer goes, and under which name and model. The schedule is free text that the gateway parses, so the examples just
 * fill it in; anything Hermes's `/cron` accepts works here too. The next runs it makes and the key to save stay in sight
 * under the form. For a bot's routine ([routineOf] names the bot) the name is needed, as Bot Mode lists routines by it.
 */
@Composable
internal fun JobEditorPage(
    editor: JobEditor,
    prompt: TextFieldState,
    schedule: TextFieldState,
    name: TextFieldState,
    deliveryTargets: List<DeliveryTarget>,
    onSetDeliver: (String) -> Unit,
    onPickModel: () -> Unit,
    onClearModel: () -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    routineOf: String? = null,
    /** The Advanced section's fields; null leaves it out. */
    advanced: CronAdvancedForm? = null,
    /** The time zone and missed-run section's fields; null leaves it out. */
    timing: Ops4CronTimingForm? = null,
    /** The jobs the gateway has, the one being edited among them; the next runs are told from what it has planned. */
    jobs: List<CronJob> = emptyList(),
) {
    val routine = routineOf != null
    val free = !editor.saving
    // A job may deliver somewhere the target list doesn't name (a specific chat, or `origin`); keep it selectable.
    val targets = if (deliveryTargets.none { it.id == editor.deliver }) {
        deliveryTargets + DeliveryTarget(id = editor.deliver)
    } else {
        deliveryTargets
    }
    ShortcutHandler(enabled = free) { (it == Shortcut.Save).also { save -> if (save) onSave() } }
    Column(Modifier.fillMaxSize().imePadding()) {
        LunaTopBar(
            stringResource(
                when {
                    editor.isNew && routine -> Res.string.sessions_new_routine
                    editor.isNew -> Res.string.sessions_new_job
                    routine -> Res.string.sessions_edit_routine
                    else -> Res.string.sessions_edit_job
                },
            ),
            onBack = onClose,
        )
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // Over a keyboard or on a cover screen there is room for the form or for its keys: they go to the form's end.
            val low = maxHeight < LOW_FORM
            val scroll = rememberScrollState()
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .scrollbar(scroll)
                        .verticalScroll(scroll)
                        .formWidth()
                        .padding(top = 4.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    // A script-only job runs no agent, so it has no prompt to ask for.
                    if (advanced?.runsAgent != false) {
                        EditorPart(stringResource(Res.string.luna_scheduled_section_task)) {
                            JobField(
                                prompt,
                                label = stringResource(Res.string.sessions_job_prompt),
                                placeholder = stringResource(Res.string.sessions_job_prompt_example),
                                enabled = free,
                                hint = routineOf?.let { stringResource(Res.string.sessions_routine_prompt_hint, it) }
                                    ?: stringResource(Res.string.sessions_job_prompt_hint),
                                large = true,
                                labelled = false,
                                // A new job starts at its prompt; an edit leaves the focus for what's being changed.
                                autofocus = editor.isNew,
                            )
                        }
                    }
                    EditorPart(stringResource(Res.string.luna_scheduled_section_when)) {
                        ScheduleExamples(schedule)
                        JobField(
                            schedule,
                            label = stringResource(Res.string.moon_pages_edit_own),
                            placeholder = "every 30m",
                            enabled = free,
                            hint = stringResource(
                                if (editor.isNew) Res.string.sessions_job_schedule_hint_new else Res.string.sessions_job_schedule_hint_edit,
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        )
                        timing?.let { Ops4CronTimingSection(it, enabled = free) }
                    }
                    EditorPart(stringResource(Res.string.moon_pages_edit_where)) {
                        JobPlaces(targets, picked = editor.deliver, onPick = onSetDeliver, botLabel = routineOf)
                    }
                    EditorPart(stringResource(Res.string.luna_scheduled_section_details)) {
                        JobField(
                            name,
                            label = stringResource(Res.string.sessions_project_name),
                            placeholder = stringResource(if (routine) Res.string.sessions_routine_name_example else Res.string.sessions_optional),
                            enabled = free,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        )
                        JobModel(editor, onPick = onPickModel, onClear = onClearModel)
                    }
                    advanced?.let { CronAdvancedSection(it, enabled = free) }
                    if (low) SaveKeys(editor, routine, onSave, onClose, Modifier.padding(horizontal = PageGutter))
                }
                Column(
                    Modifier.fillMaxWidth().formWidth().padding(start = PageGutter, end = PageGutter, top = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    editor.error?.let { error ->
                        val reason = error.text()
                        // A gateway's own words can be many: they scroll here rather than push the form off the page.
                        Box(Modifier.heightIn(max = 112.dp).verticalScrollWithBar()) {
                            CopyableOnDesktop { Text(reason, style = Theme[typography][bodySmall], color = Theme[colors][danger]) }
                        }
                    }
                    val zone = timing?.timezone?.text?.toString()?.trim().orEmpty()
                    val job = jobs.firstOrNull { it.id == editor.jobId }
                    if (isDesktop && !low) {
                        Beside(
                            start = { NextRuns(schedule, zone, job, jobs) },
                            end = { SaveKeys(editor, routine, onSave, onClose) },
                            gap = 24.dp,
                            onBaseline = false,
                        )
                    } else {
                        NextRuns(schedule, zone, job, jobs)
                        if (!low) SaveKeys(editor, routine, onSave, onClose)
                    }
                }
            }
        }
    }
}

/** Under this height the form keeps only the next runs in sight. */
private val LOW_FORM = 400.dp

/** A form's fields stay a form's width on a wide desktop page, not the page's; the scrollbar stays at the pane's edge. */
private fun Modifier.formWidth(): Modifier =
    // wrapContentWidth frees the width fillMaxWidth fixed, so the cap holds.
    if (isDesktop) wrapContentWidth(Alignment.Start).widthIn(max = 672.dp) else this

/** One part of the sentence: what it is about, in the page's serif, over what one fills in. */
@Composable
private fun EditorPart(words: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionLabel(words, Modifier.padding(horizontal = PageGutter))
        content()
    }
}

/**
 * A field of the job form: a soft pane whose words stand on the page's margin, its [label] over it and a quiet [hint] under
 * it. A [large] one is set in the page's serif and grows with what is told. Not [labelled], the label is left to a screen
 * reader, where what stands over the field says it already.
 */
@Composable
internal fun JobField(
    state: TextFieldState,
    label: String,
    placeholder: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    hint: String? = null,
    large: Boolean = false,
    labelled: Boolean = true,
    /** On the desktop, takes the focus as it shows, so it is typed in straight away. */
    autofocus: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val desktop = LocalDesktopLayout.current
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val words = Theme[typography][if (large) headingStyle else body]
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val requester = remember { FocusRequester() }
    if (autofocus && desktop) {
        LaunchedEffect(Unit) {
            // The page is only put in on the frame after it opens.
            withFrameNanos {}
            withFrameNanos {}
            runCatching { requester.requestFocus() }
        }
    }
    Column(modifier.fillMaxWidth().padding(horizontal = PageCardSide), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (labelled) Text(label, style = Theme[typography][labelStyle], color = Theme[colors][textSecondary], modifier = Modifier.padding(horizontal = PageGutter - PageCardSide))
        UnstyledTextField(
            state = state,
            enabled = enabled,
            accessibilityLabel = label,
            textStyle = words,
            textColor = Theme[colors][if (enabled) textColor else textTertiary],
            cursorBrush = SolidColor(Theme[colors][accent]),
            // UnstyledTextField defaults to unspecified colors, which hides the selection and its handles.
            selectionColors = LocalTextSelectionColors.current,
            lineLimits = if (large) TextFieldLineLimits.MultiLine(maxHeightInLines = 8) else TextFieldLineLimits.SingleLine,
            keyboardOptions = keyboardOptions,
            interactionSource = interaction,
            modifier = Modifier
                .focusRequester(requester)
                .then(if (large) Modifier.commitComposingOnEnter(state) else Modifier)
                .fillMaxWidth()
                .glass(shape, color = Theme[colors][if (enabled) input else well])
                .border(1.5.dp, if (focused) Theme[colors][accentStroke] else Color.Transparent, shape)
                .defaultMinSize(minHeight = if (large) 112.dp else MinTouchTarget)
                .padding(horizontal = PageGutter - PageCardSide, vertical = if (large) 14.dp else if (desktop) 7.dp else 12.dp),
        ) {
            TextInput(
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(placeholder, style = words, color = Theme[colors][textTertiary], maxLines = if (large) 4 else 1, overflow = TextOverflow.Ellipsis)
                },
            )
        }
        if (hint != null) Text(hint, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = PageGutter - PageCardSide))
    }
}

/** A switch of the job form, standing on the page like the fields round it. */
@Composable
internal fun JobSwitch(title: String, detail: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Box(Modifier.padding(horizontal = PageCardSide)) { SwitchRow(title, detail, checked, onChange, enabled = enabled) }
}

/** One of a few ways to go ([options], each with its words), side by side under what they are about, with a quiet [hint] under them. */
@Composable
internal fun <T> JobChoice(title: String, options: List<Pair<T, String>>, selected: T, enabled: Boolean, onSelect: (T) -> Unit, hint: String? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = PageCardSide), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = Theme[typography][labelStyle], color = Theme[colors][textSecondary], modifier = Modifier.padding(horizontal = PageGutter - PageCardSide))
        SegmentedControl(
            options = options.map { it.first },
            selected = selected,
            onSelect = onSelect,
            optionLabel = { way -> options.first { it.first == way }.second },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
        )
        if (hint != null) Text(hint, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = PageGutter - PageCardSide))
    }
}

/** A part of the form that most jobs leave alone, one row until it is opened; [open] from the start for a job that uses any of it. */
@Composable
internal fun JobFold(title: String, detail: String, open: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = PageCardSide)
                .clip(shape)
                .handCursor()
                .clickable(interactionSource = null, indication = rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Button, onClick = onToggle)
                .semantics { heading() }
                .heightIn(min = MinTouchTarget)
                .padding(horizontal = PageGutter - PageCardSide, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = lunaRowWords, color = Theme[colors][textColor])
                Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
            UnstyledIcon(if (open) Glyphs.ChevronUp else Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(14.dp))
        }
        if (open) content()
    }
}

/** When a job may run, by example: each puts its own words in the schedule's field, and is lit while they stand there. */
@Composable
private fun ScheduleExamples(schedule: TextFieldState) {
    val typed = schedule.text.toString()
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = PageCardSide).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SCHEDULE_EXAMPLES.forEach { (words, value) ->
            Chip(
                stringResource(words),
                selected = typed == value,
                onClick = { schedule.setTextAndPlaceCursorAtEnd(value) },
                modifier = Modifier.semantics { role = Role.RadioButton },
            )
        }
    }
}

/** Each example's name, and the schedule it fills in, which the gateway reads and so stays as it is. */
private val SCHEDULE_EXAMPLES = listOf(
    Res.string.sessions_preset_every_30_min to "every 30m",
    Res.string.sessions_preset_hourly to "every 1h",
    Res.string.sessions_preset_daily to "0 9 * * *",
    Res.string.sessions_preset_weekdays to "0 9 * * 1-5",
    Res.string.sessions_preset_mondays to "0 9 * * 1",
    Res.string.sessions_preset_once to "in 1h",
)

/**
 * Where each run's answer goes, one of several: the picked place ends in a full moon, the others in a dark one. What the
 * picked one asks for (a channel it lacks, a turn more) stands under its name.
 */
@Composable
private fun JobPlaces(targets: List<DeliveryTarget>, picked: String, onPick: (String) -> Unit, botLabel: String?) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val botChat = botChatName(botLabel)
    val local = stringResource(Res.string.sessions_delivery_local)
    Column(Modifier.fillMaxWidth().padding(horizontal = PageCardSide).selectableGroup()) {
        for (target in targets) {
            val here = target.id == picked
            val aside = when {
                !here -> null
                !target.homeTargetSet -> stringResource(Res.string.sessions_deliver_no_home, target.name)
                target.id == Routines.BOT_CHAT_DELIVERY -> stringResource(Res.string.sessions_deliver_bot_chat_detail, botChat)
                else -> null
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .handCursor()
                    .selectable(
                        selected = here,
                        interactionSource = null,
                        indication = rememberHoverIndication(Theme[colors][textColor], shape),
                        role = Role.RadioButton,
                        onClick = { onPick(target.id) },
                    )
                    .heightIn(min = MinTouchTarget)
                    .padding(horizontal = PageGutter - PageCardSide, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        deliveryLabel(target.id, targets, botChat, local).replaceFirstChar { it.uppercase() },
                        style = lunaRowWords,
                        color = Theme[colors][if (here) textColor else textSecondary],
                    )
                    if (aside != null) Text(aside, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                }
                PhaseMark(if (here) 1f else 0f, size = 18.dp, tone = if (here) PhaseTone.Lit else PhaseTone.Quiet)
            }
        }
    }
}

/** The model the job runs on: the row opens the picker, and with one set, words under it put the job back on its profile's default. */
@Composable
private fun JobModel(editor: JobEditor, onPick: () -> Unit, onClear: () -> Unit) {
    // A job pinned from the CLI may have a provider or endpoint but no model; it isn't on the default either.
    val pinned = editor.model != null || editor.provider != null || editor.baseUrl != null
    Column(Modifier.fillMaxWidth()) {
        LunaValueRow(
            stringResource(Res.string.sessions_job_model),
            detail = null,
            value = listOfNotNull(editor.model?.let { displayModelName(it) }, editor.provider?.let { displayProviderName(it) })
                .ifEmpty { listOfNotNull(editor.baseUrl) }
                .joinToString(", ")
                .ifEmpty { stringResource(Res.string.sessions_job_model_default) },
            onClick = { if (!editor.saving) onPick() },
            modifier = Modifier.padding(horizontal = PageCardSide).clip(RoundedCornerShape(Theme[radii][radiusMedium])),
        )
        JobQuietLine(stringResource(Res.string.sessions_job_model_hint))
        if (pinned) {
            JobWordKey(stringResource(Res.string.sessions_job_model_clear), Theme[colors][textSecondary], enabled = !editor.saving, onClick = onClear)
        }
    }
}

/**
 * The next three times the job runs, as [formRuns] tells them, by the clock of its own time [zone], else this device's. They
 * show before anything is saved; where only the gateway can tell, one line says so. [job] is the one being edited, null for
 * a new one.
 */
@Composable
private fun NextRuns(schedule: TextFieldState, zone: String, job: CronJob?, jobs: List<CronJob>) {
    val typed = schedule.text.toString().trim()
    val times = remember(typed) { readTimes(typed) }
    val (now, runs) = remember(typed, zone, job, jobs) {
        val clock = { at: Long -> (if (zone.isEmpty()) null else momentIn(zone, at)) ?: localMoment(at) }
        val millis = Clock.System.now().toEpochMilliseconds()
        clock(millis) to formRuns(typed, zone, job, jobs, millis, NEXT_RUNS, clock)
    }
    if (runs.isEmpty()) {
        val why = when {
            // Only a one-time job is saved with the field empty.
            typed.isEmpty() && (job == null || job.editableSchedule.isNotEmpty()) -> Res.string.sessions_job_needs_schedule
            typed.isEmpty() -> Res.string.moon_pages_next_kept
            times == null -> Res.string.moon_pages_next_unread
            else -> Res.string.moon_pages_next_never
        }
        Text(stringResource(why), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        return
    }
    // A one-time job's schedule can't be written again, so its field is empty and its run the one the gateway has planned.
    val once = typed.isEmpty() || times is JobTimes.After || times is JobTimes.Once
    val title = listOfNotNull(stringResource(if (once) Res.string.moon_pages_runs_once else Res.string.moon_pages_runs_next), zone.ifEmpty { null }).joinToString(", ")
    val use24Hour = uses24HourClock()
    val patterns = dayPatterns()
    val spoken = stringResource(Res.string.moon_pages_week_day, title, runs.joinToString(", ") { dayAndClock(it, now, use24Hour, patterns) })
    val tomorrow = stringResource(Res.string.moon_pages_tomorrow)
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (run in runs) {
                Column(Modifier.weight(1f)) {
                    // Three to a line on the narrowest phone, so these don't grow with the largest text; they are said whole above.
                    Text(runDay(run, now, tomorrow), style = Theme[typography][caption].atMost(15.dp), color = Theme[colors][textSecondary], singleLine = true, overflow = TextOverflow.Ellipsis)
                    Text(clockTime(run, use24Hour, TimeWords.current), style = Theme[typography][section].atMost(20.dp), color = Theme[colors][textColor], singleLine = true, overflow = TextOverflow.Ellipsis)
                }
            }
            repeat(NEXT_RUNS - runs.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private const val NEXT_RUNS = 3

/** The day of a run, short enough for a column of three: "Today", "Tomorrow", "Thu" within the week, else the date. */
internal fun runDay(at: LocalMoment, now: LocalMoment, tomorrow: String, words: TimeWords = TimeWords.current): String = when (at.epochDay - now.epochDay) {
    0L -> words.today
    1L -> tomorrow
    in 2L..6L -> words.weekdaysShort[at.dayOfWeek - 1]
    else -> fill(words.monthDay, words.monthsShort[at.month - 1], at.day)
}

/** Save, over the page's width on a phone; on a desktop as a dialog ends: Cancel, then the main action, at the end of the line. */
@Composable
private fun SaveKeys(editor: JobEditor, routine: Boolean, onSave: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val save = stringResource(
        when {
            !editor.isNew -> Res.string.sessions_save
            routine -> Res.string.sessions_schedule_routine
            else -> Res.string.sessions_schedule_job
        },
    )
    if (isDesktop) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(stringResource(Res.string.common_cancel), onClick = onClose, variant = ButtonVariant.Ghost, enabled = !editor.saving)
            Tooltip(keysLabel("Ctrl+S")) { Button(save, onClick = onSave, modifier = Modifier.widthIn(min = 120.dp), loading = editor.saving) }
        }
    } else {
        Button(save, onClick = onSave, modifier = modifier.fillMaxWidth(), size = ButtonSize.Large, loading = editor.saving)
    }
}
