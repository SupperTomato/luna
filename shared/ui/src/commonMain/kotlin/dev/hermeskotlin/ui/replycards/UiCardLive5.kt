package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import dev.hermeskotlin.designsystem.components.IconButton
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.uicards4.UiCardNode
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.typography
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.round

/**
 * The parts only a live card (one with a program, UiProgramCard5) draws: `tabs` (each child a tab, named by its
 * `title` or `label`) and `stepper` (label, min, max, step, value, with − and + buttons). In a card without a program
 * these stay what they were before (their children stacked), so such a card looks as it always did. True when [node]
 * was drawn here.
 */
@Composable
internal fun UiCardLive5(
    node: UiCardNode,
    path: String,
    blockHash: Int,
    values: MutableMap<String, String>,
    child: @Composable (UiCardNode, String) -> Unit,
): Boolean {
    val input = LocalUiCardInput5.current ?: return false
    return when (node.type.trim().lowercase()) {
        "tabs" -> {
            UiCardTabs5(node, path, blockHash, input, child)
            true
        }
        "stepper" -> {
            UiCardStepper5(node, path, blockHash, values, input)
            true
        }
        else -> false
    }
}

/**
 * What a live card's input remembers its value by: the value the program last drew, so a recompute that moves it
 * (a reset button, a value another input derives) shows; null in a card without a program (as before).
 */
internal fun uiCardLive5Value(node: UiCardNode, input: Any?): String? =
    if (input == null) null else (node.props["value"] ?: node.props["values"])?.toString()

@Composable
private fun UiCardTabs5(
    node: UiCardNode,
    path: String,
    blockHash: Int,
    input: (String, kotlinx.serialization.json.JsonElement?) -> Unit,
    child: @Composable (UiCardNode, String) -> Unit,
) {
    val tabs = node.children.mapIndexed { index, tab -> index to (tab.string("title") ?: tab.string("label") ?: "${index + 1}") }
    if (tabs.isEmpty()) return
    val given = node.string("value")
    var picked by rememberSaveable(blockHash, path, given) {
        mutableStateOf(tabs.indexOfFirst { it.second == given }.takeIf { it >= 0 } ?: 0)
    }
    val open = picked.coerceIn(0, tabs.lastIndex)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReplyCardGap)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tabs.forEach { (index, name) ->
                Chip(text = name, selected = index == open, modifier = Modifier.heightIn(min = 40.dp), onClick = {
                    if (index != open) {
                        picked = index
                        input(path, JsonPrimitive(name))
                    }
                })
            }
        }
        val tab = node.children[open]
        // The tab's own title is its chip; its body is drawn without it.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReplyCardGap)) {
            tab.children.forEachIndexed { index, part -> child(part, "$path/$open/$index") }
            if (tab.children.isEmpty()) child(tab, "$path/$open")
        }
    }
}

@Composable
private fun UiCardStepper5(
    node: UiCardNode,
    path: String,
    blockHash: Int,
    values: MutableMap<String, String>,
    input: (String, kotlinx.serialization.json.JsonElement?) -> Unit,
) {
    val min = (node.double("min") ?: 0.0).coerceIn(-1e12, 1e12)
    val max = (node.double("max") ?: 100.0).coerceIn(-1e12, 1e12).takeIf { it > min } ?: (min + 100.0)
    val step = (node.double("step") ?: 1.0).takeIf { it > 0 } ?: 1.0
    val start = (node.double("value") ?: min).coerceIn(min, max)
    var value by rememberSaveable(blockHash, path, uiCardLive5Value(node, input)) { mutableStateOf(start) }
    val caption = node.string("label") ?: node.string("text").orEmpty()
    val shown = stepper5Text(value)
    SideEffect { values[node.id ?: caption.ifBlank { path }] = shown }
    fun move(by: Double) {
        val next = (value + by).coerceIn(min, max)
        if (next != value) {
            value = next
            input(path, JsonPrimitive(next))
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(caption, style = Theme[typography][body], color = Theme[colors][dev.hermeskotlin.designsystem.text], modifier = Modifier.weight(1f))
        val tint = Theme[colors][dev.hermeskotlin.designsystem.accentText]
        val fill = Theme[colors][dev.hermeskotlin.designsystem.surface2]
        IconButton(Lucide.Minus, contentDescription = "$caption −".trim(), onClick = { move(-step) }, enabled = value > min, tint = tint, containerColor = fill, iconSize = 18.dp)
        Box(Modifier.widthIn(min = 36.dp), contentAlignment = Alignment.Center) {
            Text(shown, style = Theme[typography][dev.hermeskotlin.designsystem.heading], color = Theme[colors][dev.hermeskotlin.designsystem.text])
        }
        IconButton(Lucide.Plus, contentDescription = "$caption +".trim(), onClick = { move(step) }, enabled = value < max, tint = tint, containerColor = fill, iconSize = 18.dp)
    }
}

internal fun stepper5Text(value: Double): String {
    val rounded = round(value * 1000.0) / 1000.0
    return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString() else rounded.toString()
}
