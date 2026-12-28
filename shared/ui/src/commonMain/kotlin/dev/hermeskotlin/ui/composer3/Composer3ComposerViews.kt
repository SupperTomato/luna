package dev.hermeskotlin.ui.composer3

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.composer3.Composer3Clock
import dev.hermeskotlin.core.composer3.Composer3Mode
import dev.hermeskotlin.core.composer3.Composer3SavedPrompt
import dev.hermeskotlin.core.composer3.Composer3SchedulePhrases
import dev.hermeskotlin.core.composer3.Composer3When
import dev.hermeskotlin.core.composer3.composer3Date
import dev.hermeskotlin.core.composer3.composer3DayOfWeek
import dev.hermeskotlin.core.composer3.composer3RepeatsAsk
import dev.hermeskotlin.core.composer3.gatewaySchedule
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.SuggestionChip
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.icons.AlarmClock
import dev.hermeskotlin.designsystem.icons.Binoculars
import dev.hermeskotlin.designsystem.icons.Bot
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.MessageCircleQuestion
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.ChatActions
import dev.hermeskotlin.ui.chat.ComposerEdge
import dev.hermeskotlin.ui.chat.ComposerLine
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.fill
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.resources.*
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource

/** The device's clock for the schedule parser: the local day and time, and the zone's offset. */
fun composer3Clock(nowMillis: Long = Clock.System.now().toEpochMilliseconds()): Composer3Clock {
    val m = localMoment(nowMillis)
    val localMinutes = m.epochDay * 1_440 + m.hour * 60 + m.minute
    val utcMinutes = nowMillis.floorDiv(60_000L)
    return Composer3Clock(m.epochDay, m.hour, m.minute, (localMinutes - utcMinutes).toInt())
}

/** A mode's own icon, the same on the composer's button, the line over the field and the sheet that sets it. */
internal fun composer3ModeIcon(mode: Composer3Mode): ImageVector = when (mode) {
    Composer3Mode.Agent -> Glyphs.Bot
    Composer3Mode.Plan -> Glyphs.ListChecks
    Composer3Mode.Ask -> Glyphs.MessageCircleQuestion
}

/** The composer's button for saved prompts, the mode, Schedule this and Watch (beside +). */
@Composable
fun Composer3ToolsButton(enabled: Boolean = true) {
    val chat = LocalComposer3Chat.current ?: return
    val mode = chat.mode()
    val usual = mode == Composer3Mode.Agent
    IconButton(
        // Agent is how messages always go, so the button only says that there is more to set; another mode shows itself.
        if (usual) Glyphs.SlidersHorizontal else composer3ModeIcon(mode),
        contentDescription = stringResource(Res.string.composer3_tools),
        onClick = { chat.toolsOpen = true },
        enabled = enabled,
        tint = Theme[colors][if (usual) textSecondary else accentText],
    )
}

/** What a mode's composer says while empty; null in Agent, which keeps the chat's own words. */
@Composable
fun composer3Placeholder(): String? {
    val chat = LocalComposer3Chat.current ?: return null
    return when (chat.mode()) {
        Composer3Mode.Agent -> null
        Composer3Mode.Plan -> stringResource(Res.string.composer3_mode_plan_placeholder)
        Composer3Mode.Ask -> stringResource(Res.string.composer3_mode_ask_placeholder)
    }
}

/**
 * Over the composer's field, each on a line of its own and none in a box: the mode while it isn't Agent, the pinned saved
 * prompts on an empty chat, the offer to schedule what reads as a reminder or schedule, the offer to watch what was asked
 * before, and the last notice.
 */
@Composable
fun Composer3AboveField(actions: ChatActions, emptyChat: Boolean) {
    val chat = LocalComposer3Chat.current ?: return
    val settings = LocalAppSettings.current.composer3
    val composer = actions.composer
    val mode = chat.mode()
    if (mode != Composer3Mode.Agent) {
        ComposerLine(
            stringResource(if (mode == Composer3Mode.Plan) Res.string.composer3_mode_plan_on else Res.string.composer3_mode_ask_on),
            icon = composer3ModeIcon(mode),
            dismiss = stringResource(Res.string.composer3_mode_back_to_agent),
            onDismiss = { chat.setMode(Composer3Mode.Agent) },
        )
    }
    val typed by remember(composer) { derivedStateOf { composer.text.toString() } }
    if (emptyChat && typed.isBlank()) {
        val pinned = settings.savedPrompts.filter { it.pinned }
        if (pinned.isNotEmpty()) {
            val scroll = rememberScrollState()
            Row(
                Modifier.fillMaxWidth().fadeWhereMore(scroll, sideways = true).horizontalScroll(scroll).padding(horizontal = ComposerEdge),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pinned.forEach { prompt -> SuggestionChip(prompt.label, onClick = { chat.usePrompt(prompt) }) }
            }
        }
    }
    // A reminder or schedule in what's typed: offered, never made unasked.
    val intent = remember(typed, settings.scheduleDetect, chat.jobs) {
        if (!settings.scheduleDetect || chat.jobs == null || typed.isBlank()) null
        else Composer3SchedulePhrases.parse(typed, composer3Clock())
    }
    if (intent != null && chat.dismissedSuggestion != typed && chat.schedule == null) {
        ComposerLine(
            stringResource(Res.string.composer3_schedule_suggest, composer3WhenWords(intent.whenAt)),
            icon = Glyphs.AlarmClock,
            action = stringResource(Res.string.composer3_schedule_review),
            onAction = {
                chat.schedule = Composer3ScheduleDraft(
                    prompt = intent.prompt,
                    schedule = intent.whenAt.gatewaySchedule(composer3Clock().offsetMinutes),
                    name = intent.name,
                    words = intent.whenAt,
                    fromComposer = true,
                )
            },
            dismiss = stringResource(Res.string.composer3_dismiss),
            onDismiss = { chat.dismissedSuggestion = typed },
        )
    } else if (settings.suggestWatchers && chat.jobs != null && typed.isNotBlank() && chat.dismissedWatch != typed) {
        val earlier = remember(chat.messages) {
            chat.messages.filterIsInstance<ChatMessage.User>().filterNot { it.hidden }.map { it.text }.takeLast(40)
        }
        val repeats = remember(typed, earlier) { composer3RepeatsAsk(typed, earlier) }
        if (repeats) {
            ComposerLine(
                stringResource(Res.string.composer3_watch_suggest),
                icon = Glyphs.Binoculars,
                action = stringResource(Res.string.composer3_watch_action),
                onAction = { chat.watch = Composer3WatchDraft(typed.trim()) },
                dismiss = stringResource(Res.string.composer3_dismiss),
                onDismiss = { chat.dismissedWatch = typed },
            )
        }
    }
    // It goes again by itself.
    chat.notice?.let { ComposerLine(it) }
}

/** A saved prompt used from a chip or the list: sent at once when it says so and nothing is typed, else put in the composer. */
fun Composer3Chat.usePrompt(prompt: Composer3SavedPrompt) {
    val composer = actions.composer
    if (prompt.sendNow && composer.text.isBlank() && connected) {
        composer.setTextAndPlaceCursorAtEnd(prompt.text)
        actions.send()
    } else {
        composer.insertAtCursor(prompt.text)
    }
}

/** Puts [text] where the cursor is (over any selection), with a space or line before it when it would run on. */
fun TextFieldState.insertAtCursor(text: String) {
    edit {
        val start = selection.min
        val end = selection.max
        val before = if (start > 0 && !this.asCharSequence()[start - 1].isWhitespace()) " " else ""
        replace(start, end, before + text)
        placeCursorBeforeCharAt(start + before.length + text.length)
    }
}

/** [w] in plain words: "Weekdays at 09:00", "Once, tomorrow at 10:00", "Once, Sat Dec 19 at 10:00", "Every 2 hours". */
@Composable
fun composer3WhenWords(w: Composer3When): String = when (w) {
    is Composer3When.Once -> {
        val today = composer3Clock().epochDay
        val day = when (w.epochDay - today) {
            0L -> stringResource(Res.string.composer3_today)
            1L -> stringResource(Res.string.composer3_tomorrow)
            else -> composer3DayWords(w.epochDay, today)
        }
        stringResource(Res.string.composer3_when_once, day, clock(w.hour, w.minute))
    }
    is Composer3When.Every -> when {
        w.minutes % 1_440 == 0 && w.minutes / 1_440 == 1 -> stringResource(Res.string.composer3_when_every_day_interval)
        w.minutes % 1_440 == 0 -> stringResource(Res.string.composer3_when_every_days, w.minutes / 1_440)
        w.minutes == 60 -> stringResource(Res.string.composer3_when_every_hour)
        w.minutes % 60 == 0 -> stringResource(Res.string.composer3_when_every_hours, w.minutes / 60)
        else -> stringResource(Res.string.composer3_when_every_minutes, w.minutes)
    }
    is Composer3When.Days -> {
        val at = clock(w.hour, w.minute)
        val names = stringResource(Res.string.composer3_day_names).split(',').map { it.trim() }
        when {
            w.daily -> stringResource(Res.string.composer3_when_daily, at)
            w.weekdays -> stringResource(Res.string.composer3_when_weekdays, at)
            w.weekends -> stringResource(Res.string.composer3_when_weekends, at)
            else -> stringResource(Res.string.composer3_when_days, w.days.sorted().joinToString(", ") { names.getOrNull(it - 1).orEmpty() }, at)
        }
    }
}

/** A day some way off, with its weekday to check it by: "Sat Dec 19", and its year when that isn't the one of [today]. */
internal fun composer3DayWords(epochDay: Long, today: Long, time: TimeWords = TimeWords.current): String {
    val (year, month, day) = composer3Date(epochDay)
    val date = fill(time.monthDay, time.monthsShort[month - 1], day)
    val dated = if (year == composer3Date(today).first) date else fill(time.withYear, date, year)
    return fill(time.weekdayAt, time.weekdaysShort[composer3DayOfWeek(epochDay) - 1], dated)
}

private fun clock(hour: Int, minute: Int) = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

/** The settings flow, for composables that react to the composer3 settings without an app graph. */
@Composable
internal fun Composer3Chat.liveSettings() = settings?.settings?.collectAsState()?.value?.composer3 ?: settingsNow()
