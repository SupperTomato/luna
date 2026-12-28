package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.PluginField
import dev.hermeskotlin.core.chat.PluginForm
import dev.hermeskotlin.core.chat.PluginFormAction
import dev.hermeskotlin.core.chat.PluginFormStatus
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.input
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.approvals3.AskOption
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.rememberLunaPress
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.stringResource

/** Equal replayed cards and result snapshots have different authorization and drafts. */
internal class PluginFormBindingKey(private val source: Any) {
    override fun equals(other: Any?) = other is PluginFormBindingKey && source === other.source
    override fun hashCode() = source.hashCode()
}

/** Local to this rendering and its attachment. No auto-open, restored answers, or outbox. */
@Composable
internal fun PluginControls(action: PluginFormAction) = key(action) {
    val scope = rememberCoroutineScope()
    val status by action.status.collectAsState()
    PluginFormView(
        action.form, status,
        onOpen = { scope.launch { action.open() } },
        onSubmit = { values -> scope.launch { action.submit(values) } },
    )
}

// Never saveable: an answer belongs to one visible form and must not be restored on a new attachment.
private class PluginDraft(form: PluginForm) {
    val lines = form.fields.filterIsInstance<PluginField.Text>().associate { it.id to TextFieldState() }
    val selections = mutableStateMapOf<String, JsonPrimitive>().apply {
        form.fields.filterIsInstance<PluginField.Toggle>().forEach { put(it.id, JsonPrimitive(false)) }
    }

    fun answers() = selections.toMap() + lines.mapValues { JsonPrimitive(it.value.text.toString()) }
}

/**
 * A plugin's form under what the plugin said, on the pane that stands on: what became of it, its fields, whom the answers go
 * to, and the one key. Answered or no longer current, it is a single quiet line.
 */
@Composable
internal fun PluginFormView(
    form: PluginForm,
    status: PluginFormStatus,
    onOpen: () -> Unit,
    onSubmit: (Map<String, JsonPrimitive>) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FormFeedback(status)
        if (status == PluginFormStatus.Accepted || status == PluginFormStatus.Stale) return@Column
        val draft = remember(form) { PluginDraft(form) }
        val wide = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget)
        when (status) {
            PluginFormStatus.Closed, PluginFormStatus.Opening, PluginFormStatus.Unconfirmed, PluginFormStatus.Unavailable -> {
                FormNote(stringResource(Res.string.plugins86_check_owner, form.owner))
                val words = when (status) {
                    PluginFormStatus.Closed -> Res.string.plugins86_open
                    PluginFormStatus.Opening -> Res.string.plugins86_opening
                    else -> Res.string.plugins86_check
                }
                Button(stringResource(words), onOpen, wide, variant = ButtonVariant.Secondary, loading = status == PluginFormStatus.Opening)
            }
            else -> {
                val sending = status == PluginFormStatus.Sending
                CompositionLocalProvider(LocalIndication provides rememberLunaPress()) {
                    form.fields.forEach { field ->
                        key(form, field.id) {
                            PluginInput(field, draft, enabled = !sending)
                        }
                    }
                }
                FormNote(stringResource(Res.string.plugins86_owner, form.owner))
                Button(
                    stringResource(if (sending) Res.string.plugins86_sending else Res.string.plugins86_submit),
                    onClick = { onSubmit(draft.answers()) }, modifier = wide,
                    enabled = !sending && form.accepts(draft.answers()), loading = sending,
                )
            }
        }
    }
}

/** What became of the form, said as it changes. Once it is over, a moon before the words shows how: full for answered, dark for gone. */
@Composable
private fun FormFeedback(status: PluginFormStatus) {
    val words = when (status) {
        PluginFormStatus.Accepted -> Res.string.plugins86_accepted
        PluginFormStatus.Stale -> Res.string.plugins86_stale
        PluginFormStatus.Unavailable -> Res.string.plugins86_unavailable
        PluginFormStatus.Unconfirmed -> Res.string.plugins86_unconfirmed
        PluginFormStatus.Invalid -> Res.string.plugins86_invalid
        else -> return
    }
    val ink = when (status) {
        PluginFormStatus.Accepted -> textColor
        PluginFormStatus.Stale -> textSecondary
        PluginFormStatus.Unconfirmed -> eclipse
        else -> danger
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when (status) {
            PluginFormStatus.Accepted -> PhaseMark(1f, Modifier.padding(top = 3.dp), size = 14.dp)
            PluginFormStatus.Stale -> PhaseMark(0f, Modifier.padding(top = 3.dp), size = 14.dp, tone = PhaseTone.Quiet)
            else -> Unit
        }
        Text(
            stringResource(words),
            style = Theme[typography][bodySmall],
            color = Theme[colors][ink],
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** Whom the form is checked with, or whom the answers go to: said before the key it is about. */
@Composable
private fun FormNote(words: String) {
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
}

@Composable
private fun PluginInput(field: PluginField, draft: PluginDraft, enabled: Boolean) {
    when (field) {
        is PluginField.Choice -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldName(field.label)
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                field.options.forEach { option ->
                    val picked = option.id == draft.selections[field.id]?.content
                    AskOption(
                        option.label,
                        act = Modifier.selectable(picked, enabled = enabled, role = Role.RadioButton) { draft.selections[field.id] = JsonPrimitive(option.id) },
                        picked = picked,
                        enabled = enabled,
                    )
                }
            }
        }
        is PluginField.Toggle -> {
            val on = draft.selections[field.id] == JsonPrimitive(true)
            AskOption(
                field.label,
                act = Modifier.toggleable(on, enabled = enabled, role = Role.Switch) { draft.selections[field.id] = JsonPrimitive(it) },
                enabled = enabled,
                end = { Switch(on) },
            )
        }
        is PluginField.Text -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val line = draft.lines.getValue(field.id)
            FieldName(field.label, "${line.text.length}/${PluginForm.MAX_INPUT}")
            val desktop = LocalDesktopLayout.current
            val shape = RoundedCornerShape(Theme[radii][radiusMedium])
            val touched = remember { MutableInteractionSource() }
            val focused by touched.collectIsFocusedAsState()
            // Drawn as the app's own field is, which can't hold back what it is given as this one has to.
            BasicTextField(
                state = line,
                inputTransformation = InputTransformation {
                    if (length > PluginForm.MAX_INPUT || asCharSequence().any { it.isISOControl() }) revertAllChanges()
                },
                enabled = enabled, lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                textStyle = Theme[typography][body].copy(color = Theme[colors][if (enabled) textColor else textTertiary]),
                cursorBrush = SolidColor(Theme[colors][accent]),
                interactionSource = touched,
                modifier = Modifier
                    .fillMaxWidth()
                    .glass(shape, Theme[colors][input])
                    .then(if (focused) Modifier.border(1.5.dp, Theme[colors][accent], shape) else Modifier)
                    .padding(horizontal = if (desktop) 12.dp else 16.dp, vertical = if (desktop) 8.dp else 14.dp)
                    .semantics { contentDescription = field.label },
            )
        }
    }
}

/** A field's name over it, as every field of the app has one, and [count], how much of its room is taken. */
@Composable
private fun FieldName(name: String, count: String? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(name, style = Theme[typography][labelStyle], color = Theme[colors][textSecondary], modifier = Modifier.weight(1f))
        if (count != null) Text(count, style = Theme[typography][caption], color = Theme[colors][textTertiary])
    }
}
