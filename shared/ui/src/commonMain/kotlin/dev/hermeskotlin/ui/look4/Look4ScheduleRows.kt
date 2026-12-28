package dev.hermeskotlin.ui.look4

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.look4.Look4Slots
import dev.hermeskotlin.core.look4.withLook4SlotStart
import dev.hermeskotlin.core.look4.withLook4SlotTheme
import dev.hermeskotlin.core.phone.clockTime
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MenuChoice
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.display
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Minus
import dev.hermeskotlin.designsystem.icons.Paintbrush
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.LunaValueRow
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Saved themes by the time of day: whether they change by themselves, then the day as a ledger, each part with the time
 * it starts at and the theme it brings.
 */
@Composable
internal fun Look4ScheduleRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val schedule = settings.look4
    val saved = settings.appearance3.savedThemes
    SwitchRow(
        title = stringResource(Res.string.look4_schedule_use),
        detail = stringResource(when {
            settings.eInk4.enabled -> Res.string.look4_schedule_eink
            saved.isEmpty() -> Res.string.look4_schedule_empty
            else -> Res.string.look4_schedule_detail
        }),
        checked = schedule.schedule,
        onCheckedChange = { enabled -> onUpdate { it.copy(look4 = it.look4.copy(schedule = enabled, appliedPart = "")) } },
    )
    if (!schedule.schedule || saved.isEmpty()) return
    val noTheme = stringResource(Res.string.look4_schedule_skip)
    for (slot in schedule.slots) {
        val part = when (slot.id) {
            Look4Slots.MORNING -> stringResource(Res.string.look4_schedule_morning)
            Look4Slots.EVENING -> stringResource(Res.string.look4_schedule_evening)
            Look4Slots.NIGHT -> stringResource(Res.string.look4_schedule_night)
            else -> continue
        }
        val selected = saved.firstOrNull { it.id == slot.themeId }
        var menu by remember(slot.id) { mutableStateOf(false) }
        var time by remember(slot.id) { mutableStateOf(false) }
        Divider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            StartTime(part, slot.startMinute) { time = true }
            DropdownMenu(
                expanded = menu,
                onExpandedChange = { menu = it },
                modifier = Modifier.weight(1f),
                items = {
                    MenuChoice(noTheme, Glyphs.Minus, selected == null, onClick = {
                        menu = false
                        onUpdate { it.withLook4SlotTheme(slot.id, "") }
                    })
                    saved.forEach { theme ->
                        MenuChoice(theme.name, Glyphs.Paintbrush, selected == theme, onClick = {
                            menu = false
                            onUpdate { it.withLook4SlotTheme(slot.id, theme.id) }
                        })
                    }
                },
            ) {
                LunaValueRow(part, null, selected?.name ?: noTheme, onClick = { menu = true })
            }
        }
        if (time) Look4ScheduleTime(part, slot.startMinute, onDismiss = { time = false }) { minute ->
            onUpdate { it.withLook4SlotStart(slot.id, minute) }
            time = false
        }
    }
}

/** When a [part] of the day starts, in the column a ledger keeps for its times. Tapped, it can be set. */
@Composable
private fun StartTime(part: String, minuteOfDay: Int, onClick: () -> Unit) {
    val time = clockTime(minuteOfDay)
    val spoken = stringResource(Res.string.moon_settings_look, part, time)
    Box(
        Modifier
            .heightIn(min = 56.dp)
            .handCursor()
            .clickable(role = Role.Button, onClick = onClick)
            // A time alone doesn't say what starts then.
            .semantics { contentDescription = spoken }
            .padding(start = LunaRowInset, end = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(time, style = lunaRowWords.copy(fontFeatureSettings = "tnum"), color = Theme[colors][accentText], modifier = Modifier.clearAndSetSemantics {})
    }
}

/** Sets when the part of the day called [label] starts: hours by one, minutes by five, both going round. */
@Composable
internal fun Look4ScheduleTime(label: String, initialMinute: Int, onDismiss: () -> Unit, onSet: (Int) -> Unit) {
    var minute by remember(initialMinute) { mutableIntStateOf(initialMinute.mod(1440)) }
    Dialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = label,
        actions = {
            LunaHermesActions(alignment = Alignment.End) {
                Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.phone_quiet_set), onClick = { onSet(minute) })
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Look4TimeStep(minute / 60, 1, 24, Res.string.phone_later_hour, Res.string.phone_earlier_hour) { minute = it * 60 + minute % 60 }
            Text(":", style = Theme[typography][display], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = 4.dp))
            Look4TimeStep(minute % 60, 5, 60, Res.string.phone_later_minutes, Res.string.phone_earlier_minutes) { minute = minute / 60 * 60 + it }
        }
    }
}

@Composable
private fun Look4TimeStep(value: Int, step: Int, wrap: Int, more: StringResource, less: StringResource, onChange: (Int) -> Unit) {
    val ink = Theme[colors][textSecondary]
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(Glyphs.ChevronUp, stringResource(more), tint = ink, onClick = { onChange((value + step).mod(wrap)) })
        Text(
            value.toString().padStart(2, '0'),
            // Figures of one width, so nothing moves aside as they count.
            style = Theme[typography][display].copy(fontFeatureSettings = "tnum, lnum"),
            color = Theme[colors][text],
        )
        IconButton(Glyphs.ChevronDown, stringResource(less), tint = ink, onClick = { onChange((value - step).mod(wrap)) })
    }
}
