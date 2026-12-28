package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.admin.AdminRowEnd
import dev.hermeskotlin.ui.admin.AdminSwitch
import dev.hermeskotlin.ui.admin.AdminWorldSize
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.sessions_switch_off_locked
import dev.hermeskotlin.ui.resources.sessions_switch_on_locked
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaMarked
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.workspace.rowPress
import org.jetbrains.compose.resources.stringResource

/*
 * What the pages of this area share beyond the kit: a row that can be switched on and also looked into, and the ways a
 * page of one thing (a skill, a server, the curator) is written: a paragraph in the book's voice, a part under its name,
 * a fact with its value at the other margin.
 */

/** How tall a row that stands on the page is at least: a thumb's on a phone, a pointer's on a desktop. */
internal val PageRowLeast: Dp
    @Composable
    get() = if (LocalDesktopLayout.current) 52.dp else 62.dp

/**
 * A thing one can switch on and also look into. The words open its page and the switch at the end turns it on, each a
 * target and a node of its own; switched off, its name goes a step quieter. A [seed] gives it a world that wears its
 * [state]. Without [onCheckedChange] the switch only shows how the thing is set, and says who sets it ([lockedNote]).
 * [found] is what was searched for, marked in the name.
 */
@Composable
internal fun OpenSwitchRow(
    title: String,
    line: String?,
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    seed: String? = null,
    state: WorldMark? = null,
    lineInk: Color = Theme[colors][textTertiary],
    lines: Int = 1,
    lockedNote: String = "",
    found: String = "",
) = OpenRow(
    lunaMarked(title, found), line, onOpen, modifier, seed = seed, state = state, ink = Theme[colors][if (checked) text else textSecondary], lineInk = lineInk, lines = lines,
) {
    if (onCheckedChange != null) AdminSwitch(title, checked, onCheckedChange) else SetElsewhere(title, checked, lockedNote)
}

/**
 * A row whose words open the page of what it is about, while what stands at its [end] does something of its own: each a
 * target and a node by itself.
 */
@Composable
internal fun OpenRow(
    title: AnnotatedString,
    line: String?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    seed: String? = null,
    state: WorldMark? = null,
    ink: Color = Theme[colors][text],
    lineInk: Color = Theme[colors][textTertiary],
    lines: Int = 1,
    end: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(modifier.fillMaxWidth().padding(end = AdminRowEnd), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(shape)
                .handCursor()
                .clickable(interactionSource = null, indication = rowPress(shape), role = Role.Button, onClick = onOpen)
                .heightIn(min = PageRowLeast)
                .padding(start = LunaRowInset, end = 10.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (seed != null) World(seed, size = AdminWorldSize, mark = state)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = lunaRowWords, color = ink)
                if (!line.isNullOrBlank()) {
                    Text(line, style = Theme[typography][bodySmall], color = lineInk, maxLines = lines, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        end()
    }
}

/** A switch that isn't the user's to turn, on the place of one that is. */
@Composable
private fun SetElsewhere(title: String, checked: Boolean, note: String) {
    val says = stringResource(if (checked) Res.string.sessions_switch_on_locked else Res.string.sessions_switch_off_locked, note)
    Box(
        Modifier
            .height(MinTouchTarget)
            .alpha(0.45f)
            .semantics {
                contentDescription = title
                stateDescription = says
            }
            .padding(start = 4.dp, end = LunaRowInset - AdminRowEnd),
        contentAlignment = Alignment.Center,
    ) {
        Switch(checked)
    }
}

/** What a page says of the thing it is about, in the book's voice and on the page's margin; a long text steps down to the size one reads in. */
@Composable
internal fun PageSentence(words: String, modifier: Modifier = Modifier, ink: Color = Theme[colors][text]) {
    val style = Theme[typography][if (words.length <= LONG_SENTENCE) section else body]
    Box(modifier.padding(horizontal = LunaRowInset)) {
        CopyableOnDesktop { Text(words, style = style, color = ink) }
    }
}

/** Past this many letters a paragraph reads better in the sans. */
private const val LONG_SENTENCE = 260

/** A paragraph on the page's margin. */
@Composable
internal fun PageParagraph(words: String, modifier: Modifier = Modifier) =
    Text(words, style = Theme[typography][body], color = Theme[colors][textSecondary], modifier = modifier.padding(horizontal = LunaRowInset))

/** A part of a page that is read, not operated: its name in the serif, and what it says under it. */
@Composable
internal fun PagePart(name: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LunaGroupLabel(name)
        content()
    }
}

/**
 * One fact of a page: what it is, and at the other margin its [value], which goes under the name when the two don't fit
 * on a line. [mono] is for a value that is code, a path or an id.
 */
@Composable
internal fun PageFact(name: String, value: String, modifier: Modifier = Modifier, mono: Boolean = false) {
    Beside(
        start = { Text(name, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) },
        end = {
            Box {
                CopyableOnDesktop { Text(value, style = Theme[typography][if (mono) code else bodySmall], color = Theme[colors][text]) }
            }
        },
        modifier = modifier.fillMaxWidth().heightIn(min = 30.dp).padding(horizontal = LunaRowInset, vertical = 4.dp).semantics(mergeDescendants = true) {},
    )
}

/** Why the gateway refused what is on the page, over the key at the page's foot. A reason of many lines scrolls in its own place. */
@Composable
internal fun FootRefusal(why: String) {
    Column(Modifier.heightIn(max = REFUSAL_MOST).verticalScrollWithBar()) {
        AdminOutcome(why, running = false, failed = true, modifier = Modifier.padding(start = PageGutter, end = PageGutter, bottom = 12.dp))
    }
}

/** How tall a reason grows before it scrolls: a parser's can run to many lines. */
private val REFUSAL_MOST = 132.dp
