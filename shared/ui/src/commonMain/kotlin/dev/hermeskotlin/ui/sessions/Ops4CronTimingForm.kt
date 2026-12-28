package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.cron.CronJobDraft
import dev.hermeskotlin.core.cron.Ops4CatchUp
import dev.hermeskotlin.core.cron.Ops4CronTiming
import dev.hermeskotlin.core.cron.Ops4CronTimingProblem
import dev.hermeskotlin.core.cron.ops4DeviceTimeZone
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.LocalMoment
import dev.hermeskotlin.ui.resources.*
import kotlinx.serialization.json.JsonElement
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The job form's "Time zone and missed runs" section: the job's own time zone, how many minutes late a missed run may still
 * start, and whether runs missed beyond that run once or are skipped. Nothing is sent until Save; an edit sends only what
 * changed ([changes]).
 */
class Ops4CronTimingForm {
    val timezone = TextFieldState()
    val grace = TextFieldState()
    var catchUp by mutableStateOf(Ops4CatchUp.Default)
    var expanded by mutableStateOf(false)

    /** What the form opened with. */
    var opened: Ops4CronTiming = Ops4CronTiming()
        private set

    fun load(job: CronJob?) {
        val fields = job?.let(Ops4CronTiming::of) ?: Ops4CronTiming()
        opened = fields
        timezone.setTextAndPlaceCursorAtEnd(fields.timezone)
        grace.setTextAndPlaceCursorAtEnd(fields.graceMinutes?.toString().orEmpty())
        catchUp = fields.catchUp
        expanded = fields.inUse
    }

    /** The fields now; minutes that aren't a number read as the default (and [problem] says so). */
    fun snapshot(): Ops4CronTiming = Ops4CronTiming(
        timezone = timezone.text.toString().trim(),
        graceMinutes = Ops4CronTiming.parseGrace(grace.text.toString()).getOrNull(),
        catchUp = catchUp,
    )

    fun problem(): Ops4CronTimingProblem? =
        if (Ops4CronTiming.parseGrace(grace.text.toString()).isFailure) Ops4CronTimingProblem.GraceOutOfRange else snapshot().problem()

    fun applyTo(draft: CronJobDraft): CronJobDraft = snapshot().applyTo(draft)

    fun changes(): Map<String, JsonElement> = snapshot().changes(opened)

    /** What the form says, to tell whether leaving it drops changes. */
    fun formKey(): String = listOf(timezone.text.toString(), grace.text.toString(), catchUp.name).joinToString("\u0000")
}

internal fun Ops4CronTimingProblem.message(): StringResource = when (this) {
    Ops4CronTimingProblem.GraceOutOfRange -> Res.string.ops4_cron_grace_range
    Ops4CronTimingProblem.ZoneName -> Res.string.ops4_cron_zone_name
}

/** The moment [epochMillis] by the clock of the time zone [zone], an IANA name; null for a name no zone has. */
internal expect fun momentIn(zone: String, epochMillis: Long): LocalMoment?

/** The section, folded until opened (open already when the job sets any of it). */
@Composable
internal fun Ops4CronTimingSection(form: Ops4CronTimingForm, enabled: Boolean) {
    JobFold(
        stringResource(Res.string.ops4_cron_timing),
        stringResource(Res.string.ops4_cron_timing_detail),
        open = form.expanded,
        onToggle = { form.expanded = !form.expanded },
    ) {
        JobField(
            form.timezone,
            label = stringResource(Res.string.ops4_cron_zone),
            placeholder = "Europe/Berlin",
            enabled = enabled,
            hint = stringResource(Res.string.ops4_cron_zone_hint),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        )
        val device = remember { runCatching { ops4DeviceTimeZone() }.getOrNull()?.takeIf { Ops4CronTiming.looksLikeZone(it) } }
        if (device != null && form.timezone.text.toString().trim() != device) {
            JobWordKey(stringResource(Res.string.ops4_cron_zone_device, device), Theme[colors][textSecondary], enabled = enabled) {
                form.timezone.setTextAndPlaceCursorAtEnd(device)
            }
        }
        JobField(
            form.grace,
            label = stringResource(Res.string.ops4_cron_grace),
            placeholder = stringResource(Res.string.ops4_cron_default),
            enabled = enabled,
            hint = stringResource(Res.string.ops4_cron_grace_hint),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        JobChoice(
            stringResource(Res.string.ops4_cron_catch_up),
            listOf(
                Ops4CatchUp.Default to stringResource(Res.string.ops4_cron_default),
                Ops4CatchUp.RunOnce to stringResource(Res.string.ops4_cron_catch_up_once),
                Ops4CatchUp.Skip to stringResource(Res.string.ops4_cron_catch_up_skip),
            ),
            selected = form.catchUp,
            enabled = enabled,
            onSelect = { form.catchUp = it },
            hint = stringResource(Res.string.ops4_cron_catch_up_hint),
        )
    }
}

/** The job page's line for these fields: "Europe/Berlin, starts up to 30 min late, missed runs skipped"; nothing when all follow the defaults. */
@Composable
internal fun Ops4CronTimingLine(job: CronJob) {
    val timing = remember(job) { Ops4CronTiming.of(job) }
    if (!timing.inUse) return
    val parts = listOfNotNull(
        timing.timezone.takeIf { it.isNotBlank() },
        timing.graceMinutes?.let { if (it == 0) stringResource(Res.string.ops4_cron_never_late) else stringResource(Res.string.ops4_cron_late_by, it) },
        when (timing.catchUp) {
            Ops4CatchUp.Default -> null
            Ops4CatchUp.RunOnce -> stringResource(Res.string.ops4_cron_missed_once)
            Ops4CatchUp.Skip -> stringResource(Res.string.ops4_cron_missed_skip)
        },
    )
    Text(parts.joinToString(", ").replaceFirstChar { it.uppercase() }, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
}
