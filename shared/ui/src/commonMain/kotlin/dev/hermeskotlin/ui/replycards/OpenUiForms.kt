package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.AnchorAlignment
import com.composeunstyled.DropdownMenuPanelScope
import com.composeunstyled.MenuItem
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.uicards4.OpenUiLang.Value.Block
import dev.hermeskotlin.core.uicards4.items
import dev.hermeskotlin.core.uicards4.text
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.input as inputFill
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import kotlinx.serialization.json.*
import org.jetbrains.compose.resources.stringResource
import kotlin.math.floor

internal class OpenUiFormState(
    val values: JsonObject,
    val onEdit: (String, JsonElement) -> Unit,
    val currentInput: MutableMap<String, TextFieldState>,
    val locked: Boolean,
    val errors: Set<String>,
)

/** A few questions and the key that sends the answers. Once sent, the answers stand in place of the fields. */
@Composable
internal fun OpenUiForm(block: Block, actions: OpenUiActions) {
    val storageKey = "form:${block.string(0)}"
    val saved = actions.saved[storageKey] as? JsonObject
    val specs = remember(block) { openUiFields(block.children(2)).distinctBy { it.string(0) } }
    val start = remember(block, saved) { JsonObject(specs.associate { field ->
        val name = field.string(0)
        name to openUiValue(field, (saved?.get("values") as? JsonObject)?.get(name))
    }) }
    var encoded by rememberSaveable { mutableStateOf(start.toString()) }
    val values = remember(encoded) { runCatching { Json.parseToJsonElement(encoded) as JsonObject }.getOrDefault(start) }
    var sent by rememberSaveable { mutableStateOf((saved?.get("submitted") as? JsonPrimitive)?.booleanOrNull == true) }
    var attempted by rememberSaveable { mutableStateOf(false) }
    val errors = if (attempted) specs.filter { it.name in listOf("Input", "Select") && it.flag(3) && openUiAnswer(it, values[it.string(0)]).isBlank() }
        .map { it.string(0) }.toSet() else emptySet()
    val currentInputs = remember { mutableMapOf<String, TextFieldState>() }
    val state = OpenUiFormState(values, { name, value ->
        if (!sent) {
            val current = runCatching { Json.parseToJsonElement(encoded) as JsonObject }.getOrDefault(start)
            encoded = JsonObject(current + (name to value)).toString()
        }
    }, currentInputs, sent, errors)
    val send = actions.send
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReplyCardGap)) {
        Text(block.string(1), style = Theme[typography][section], color = Theme[colors][textColor], modifier = Modifier.semantics { heading() })
        // Answers are rows with air of their own; fields need it between them.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (sent) 0.dp else ReplyCardGap)) {
            block.children(2).forEach { OpenUiView(it, actions, state) }
        }
        Button(
            block.string(3).ifBlank { stringResource(Res.string.uicards4_submit) },
            onClick = {
                attempted = true
                val submitted = JsonObject(values + currentInputs.mapValues { JsonPrimitive(it.value.text.toString().take(2000)) })
                encoded = submitted.toString()
                if (send != null && !sent && specs.none { it.name in listOf("Input", "Select") && it.flag(3) && openUiAnswer(it, submitted[it.string(0)]).isBlank() }) {
                    sent = true
                    send(openUiFormMessage(block.string(1), specs, submitted))
                    actions.save?.invoke(storageKey, buildJsonObject { put("submitted", true); put("values", submitted) })
                }
            },
            modifier = Modifier.cardKey(),
            variant = if (block === LocalOpenUiLeads.current.key) ButtonVariant.Primary else ButtonVariant.Secondary,
            enabled = !sent && send != null,
        )
    }
}

@Composable
internal fun OpenUiField(field: Block, form: OpenUiFormState) {
    val name = field.string(0)
    val caption = field.string(1)
    val current = form.values[name]
    if (form.locked) {
        CardFact(caption, openUiAnswer(field, current).ifBlank { "—" })
        return
    }
    val problem = if (name in form.errors) stringResource(Res.string.uicards4_required) else null
    when (field.name) {
        "Input" -> {
            val input = rememberTextFieldState((current as? JsonPrimitive)?.content.orEmpty())
            DisposableEffect(input, name) {
                form.currentInput[name] = input
                onDispose { if (form.currentInput[name] == input) form.currentInput.remove(name) }
            }
            val latest by rememberUpdatedState(form.onEdit)
            LaunchedEffect(input) {
                snapshotFlow { input.text.toString().take(2000) }.collect { latest(name, JsonPrimitive(it)) }
            }
            TextField(input, Modifier.fillMaxWidth(), label = caption, placeholder = field.string(2).ifBlank { null }, error = problem)
        }
        "Select" -> {
            val options = remember(field) { field[2].items().take(UiFieldOptionLimit).map { it.text() } }
            OpenUiSelect(caption, options, uiFieldText(current), problem) { form.onEdit(name, JsonPrimitive(it)) }
        }
        "Choice" -> {
            val multiple = field.flag(3)
            val selected = if (multiple) (current as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }.toSet()
                else setOf((current as? JsonPrimitive)?.content.orEmpty())
            val options = remember(field) { field[2].items().map { it.text() }.distinct().take(UiFieldOptionLimit).map { it to it } }
            CardOptions(caption, options, selected, multiple) { option ->
                val value = if (multiple) JsonArray((if (option in selected) selected - option else selected + option).map { JsonPrimitive(it) })
                    else JsonPrimitive(option)
                form.onEdit(name, value)
            }
        }
        "Slider" -> {
            val range = openUiRange(field)
            val value = (current as? JsonPrimitive)?.doubleOrNull ?: range.midpoint
            UiCardRangeSlider(caption, openUiAnswer(field, JsonPrimitive(value)), range.fraction(value), enabled = true) {
                form.onEdit(name, JsonPrimitive(range.at(it)))
            }
        }
    }
}

/** One of more options than a card lays out: a field that opens them under it, the picked one beside a full moon. */
@Composable
private fun OpenUiSelect(caption: String, options: List<String>, picked: String, problem: String?, onPick: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val shown = picked.ifBlank { stringResource(Res.string.uicards4_choose) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Set as the design system's text field sets its own label, which stands over the fields beside this one.
        Text(caption, style = Theme[typography][label], color = Theme[colors][textSecondary], modifier = Modifier.padding(start = 4.dp))
        DropdownMenu(
            expanded,
            { expanded = it },
            alignment = AnchorAlignment.Start,
            maxHeight = 296.dp,
            items = { options.forEach { option -> OpenUiOption(option, option == picked) { onPick(option) } } },
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(Theme[colors][inputFill])
                    .handCursor()
                    .clickable(remember { MutableInteractionSource() }, rememberHoverIndication(Theme[colors][textColor], shape), role = Role.DropdownList) { expanded = true }
                    .semantics {
                        contentDescription = "$caption, $shown"
                        if (problem != null) error(problem)
                    }
                    .heightIn(min = if (LocalDesktopLayout.current) 40.dp else 52.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(shown, style = Theme[typography][body], color = Theme[colors][if (picked.isBlank()) textTertiary else textColor], modifier = Modifier.weight(1f))
                UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(16.dp))
            }
        }
        if (problem != null) CardCaption(problem, Modifier.padding(start = 4.dp), color = Theme[colors][danger])
    }
}

/** A menu's row for a plain option: the moon before it says which one is picked, where the kit's rows need an icon. */
@Composable
private fun DropdownMenuPanelScope.OpenUiOption(words: String, picked: Boolean, onPick: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    MenuItem(
        onClick = onPick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 5.dp).clip(shape).semantics { selected = picked },
        indication = rememberHoverIndication(Theme[colors][textColor], shape),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PhaseMark(if (picked) 1f else 0f, size = 14.dp)
            CardWords(words, Modifier.weight(1f))
        }
    }
}

private const val UiFieldOptionLimit = 24

internal fun openUiFields(nodes: List<Block>): List<Block> = nodes.flatMap { node ->
    when (node.name) {
        "Input", "Select", "Choice", "Slider" -> listOf(node)
        "Stack", "Grid", "Row", "Card" -> openUiFields(node.children(0))
        "Collapsible" -> openUiFields(node.children(1))
        else -> emptyList()
    }
}

internal fun openUiFormMessage(title: String, fields: List<Block>, values: JsonObject): String = buildString {
    append(title)
    fields.forEach { field ->
        val answer = openUiAnswer(field, values[field.string(0)])
        if (answer.isNotBlank()) append("\n- ${field.string(1)}: $answer")
    }
}

private fun openUiAnswer(field: Block, value: JsonElement?): String = when (field.name) {
    "Slider" -> {
        val number = (value as? JsonPrimitive)?.doubleOrNull ?: openUiRange(field).midpoint
        val shown = if (number == number.toLong().toDouble()) number.toLong().toString() else number.toString()
        listOf(shown, field.string(5)).filter { it.isNotBlank() }.joinToString(" ")
    }
    "Choice" -> if (field.flag(3)) (value as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }.joinToString(", ") else uiFieldText(value)
    else -> uiFieldText(value).trim()
}

private fun openUiValue(field: Block, saved: JsonElement?): JsonElement {
    val options = field[2].items().map { it.text() }.take(UiFieldOptionLimit)
    return when (field.name) {
        "Slider" -> {
            val range = openUiRange(field)
            JsonPrimitive((saved as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }?.coerceIn(range.min, range.max) ?: range.midpoint)
        }
        "Input" -> JsonPrimitive(uiFieldText(saved).take(2000))
        "Choice" -> if (field.flag(3)) JsonArray((saved as? JsonArray).orEmpty().filter { uiFieldText(it) in options })
            else JsonPrimitive(uiFieldText(saved).takeIf { it in options }.orEmpty())
        else -> JsonPrimitive(uiFieldText(saved).takeIf { it in options }.orEmpty())
    }
}

private fun uiFieldText(value: JsonElement?) = (value as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()

private data class OpenUiRange(val min: Double, val max: Double, val step: Double) {
    val midpoint get() = at(0.5f)
    fun fraction(value: Double) = if (max == min) 0f else ((value - min) / (max - min)).toFloat().coerceIn(0f, 1f)
    fun at(fraction: Float): Double {
        val raw = (max - min) * fraction
        val stops = raw / step
        if (!stops.isFinite()) return (min + raw).coerceIn(min, max)
        return (min + floor(stops + 0.5) * step).coerceIn(min, max)
    }
}

private fun openUiRange(field: Block): OpenUiRange {
    val min = field.number(2) ?: 0.0
    val max = (field.number(3) ?: 100.0).coerceAtLeast(min)
    return OpenUiRange(min, max, field.number(4)?.takeIf { it > 0 } ?: 1.0)
}
