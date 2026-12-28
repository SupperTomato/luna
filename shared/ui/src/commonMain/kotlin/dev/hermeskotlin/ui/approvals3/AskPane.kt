package dev.hermeskotlin.ui.approvals3

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.DialogPanel
import com.composeunstyled.Scrim
import com.composeunstyled.Text
import com.composeunstyled.UnstyledDialog
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.EclipsedMoon
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.OpenModals
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.faint
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.scrollbar
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.eyebrow
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.scrim
import dev.hermeskotlin.designsystem.section as sectionStyle
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.surfaceElevated
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.home.lunaNight
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.settings.rememberLunaPress
import org.jetbrains.compose.resources.stringResource

/*
 * The one pane everything Hermes asks for stands on, and the parts it is made of, always in this order: the question,
 * what happens and where, what exactly it touches, the one lit key, and the other answers in plain words under it.
 */

/** What the pane has room for, for the parts on it: the Moon at its corner, a title [beside] it, and a [tight] room. */
private data class AskLook(val moon: Boolean = false, val beside: Boolean = false, val tight: Boolean = false)

private val LocalAskLook = compositionLocalOf { AskLook() }

/** Whether the pane has the Moon over its corner, and the most it may be tall. */
internal data class AskFit(val moon: Boolean, val most: Dp)

/**
 * How a pane fits [room], what there is from the top of its screen to its foot: [share] of it, so that what it is about
 * still shows above, with a strip over it for the Moon. A short room (a cover screen, the keyboard up) it takes whole and
 * without the Moon, as every line counts there.
 */
internal fun askFit(room: Dp, share: Float): AskFit =
    if (room < ASK_MOON_FROM) AskFit(moon = false, most = room)
    else AskFit(moon = true, most = maxOf(ASK_MOON_FROM, room * share) - ASK_MOON_ABOVE)

/**
 * The pane Hermes asks on: opaque, as a chat may run on behind it, faintly warm, with the Moon in the Earth's shadow
 * rising out of its upper corner. [top] is the quiet line over the question; the question and what it is about ([body])
 * scroll where they are longer than the room; the answers ([foot]) always stay in view, so that saying no is never
 * further away than saying yes. [share] is how much of the height it may take at most. [floating] lifts it, for a pane
 * over a dimmed screen.
 */
@Composable
internal fun AskPane(
    modifier: Modifier = Modifier,
    share: Float = ASK_SHARE,
    floating: Boolean = false,
    scroll: ScrollState = rememberScrollState(),
    top: (@Composable () -> Unit)? = null,
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val room = if (constraints.hasBoundedHeight) maxHeight else window.takeIf { it > 0.dp } ?: ASK_ROOM
        val fit = askFit(room, share)
        val wash = Theme[colors][eclipse].fade(if (lunaNight()) 0.13f else 0.07f)
        // What of the Moon stands above the pane; the pane's own edge cuts it.
        if (fit.moon) EclipsedMoon(ASK_MOON, Modifier.align(Alignment.TopEnd).padding(end = ASK_MOON_SIDE))
        Box(
            Modifier
                .padding(top = if (fit.moon) ASK_MOON_ABOVE else 0.dp)
                .fillMaxWidth()
                .heightIn(max = fit.most)
                .glass(RoundedCornerShape(Theme[radii][radiusLarge]), Theme[colors][surfaceElevated], floating = floating)
                .drawBehind { drawRect(Brush.verticalGradient(0f to wash, 0.72f to wash.fade(0f))) },
        ) {
            if (fit.moon) {
                // The rest of it, as if through the glass. Each stroke is faded by itself: a layer would cut its light off square.
                EclipsedMoon(
                    ASK_MOON,
                    Modifier.align(Alignment.TopEnd).offset(x = -ASK_MOON_SIDE, y = -ASK_MOON_ABOVE).faint(0.5f),
                )
            }
            CompositionLocalProvider(
                LocalAskLook provides AskLook(moon = fit.moon, beside = fit.moon && top == null, tight = !fit.moon),
                LocalIndication provides rememberLunaPress(),
            ) {
                Column(Modifier.fillMaxWidth().padding(top = if (top != null) 0.dp else if (fit.moon) 22.dp else 16.dp, bottom = 8.dp)) {
                    top?.invoke()
                    Column(
                        Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .scrollbar(scroll)
                            .verticalScroll(scroll)
                            .padding(horizontal = LunaRowInset),
                        verticalArrangement = Arrangement.spacedBy(if (fit.moon) 16.dp else 12.dp),
                        content = body,
                    )
                    if (foot != null) {
                        Column(
                            Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, top = if (fit.moon) 16.dp else 10.dp),
                            content = foot,
                        )
                    }
                }
            }
        }
    }
}

/** The quiet line over a question: who asks, the key that folds the pane so the chat behind it can be read, and what else waits. */
@Composable
internal fun AskTop(more: String? = null, onFold: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            // Clear of the Moon, which stands at its end.
            .padding(start = LunaRowInset, end = if (LocalAskLook.current.moon) ASK_MOON + ASK_MOON_SIDE + 4.dp else LunaRowInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.chat_clarify_title),
            style = Theme[typography][eyebrow],
            color = Theme[colors][eclipse],
            modifier = Modifier.weight(1f, fill = false),
        )
        if (onFold != null) {
            IconButton(Glyphs.ChevronDown, contentDescription = stringResource(Res.string.chat_request_minimize), onClick = onFold, iconSize = 18.dp)
        }
        if (more != null) {
            Text(more, style = Theme[typography][caption], color = Theme[colors][textTertiary], modifier = Modifier.padding(start = if (onFold == null) 12.dp else 2.dp))
        }
    }
}

/**
 * How large a question of [length] characters is set: 0 a title, 1 a heading, 2 a section's name. A long one, one
 * [beside] the Moon and one in a [tight] room step down, so that what it is about still shows with it.
 */
internal fun askTitleStep(length: Int, beside: Boolean, tight: Boolean): Int = when {
    tight -> if (length <= 60) 1 else 2
    length <= (if (beside) 28 else 60) -> 0
    length <= 140 -> 1
    else -> 2
}

/** The question itself, in the serif. */
@Composable
internal fun AskTitle(words: String) {
    val look = LocalAskLook.current
    val style = when (askTitleStep(words.length, look.beside, look.tight)) {
        0 -> titleStyle
        1 -> headingStyle
        else -> sectionStyle
    }
    Text(
        words,
        style = Theme[typography][style],
        color = Theme[colors][textColor],
        modifier = Modifier.fillMaxWidth().padding(end = if (look.beside) ASK_MOON + 4.dp else 0.dp).semantics { heading() },
    )
}

/** [why] as a sentence of its own, closed with its script's stop where whoever wrote it left that out. */
internal fun askStopped(why: String): String {
    val words = why.trim()
    val last = words.lastOrNull() ?: return words
    return when {
        last in ".!?:;…。！？：；" -> words
        last.code in 0x3000..0x9FFF || last.code in 0xF900..0xFFEF -> words + "。"
        else -> "$words."
    }
}

/** What happens and where, in a plain sentence; what makes it worth a second look ([risk]) follows in the colour of what waits for the user. */
@Composable
internal fun AskSaid(words: String?, risk: String? = null) {
    val alert = Theme[colors][eclipse]
    val said = remember(words, risk, alert) {
        buildAnnotatedString {
            if (words != null) append(words)
            if (!risk.isNullOrBlank()) {
                if (words != null && !words.endsWith('。')) append(' ')
                withStyle(SpanStyle(color = alert)) { append(askStopped(risk)) }
            }
        }
    }
    Text(said, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
}

/** The question with what it means right under it, and whatever else belongs to it ([under]). */
@Composable
internal fun AskHead(title: String, said: String?, risk: String? = null, under: @Composable () -> Unit = {}) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AskTitle(title)
        if (said != null || !risk.isNullOrBlank()) AskSaid(said, risk)
        under()
    }
}

/**
 * The exact command, wrapped so nothing hides off to the side. A long one scrolls where it is until "Show full command"
 * lets it have all the lines it needs; Copy takes all of it either way. [onEdit] is offered with it, as it is the
 * command that is edited.
 */
@Composable
internal fun AskCommand(command: String, onEdit: (() -> Unit)? = null, editEnabled: Boolean = true) {
    var full by remember(command) { mutableStateOf(false) }
    var lines by remember(command) { mutableIntStateOf(0) }
    val long = lines > ASK_COMMAND_LINES
    val words = long || onEdit != null
    val mono = Theme[typography][code]
    val scroll = rememberScrollState()
    // Half a line more than it promises: a line cut in two says that there are others.
    val most = with(LocalDensity.current) { ((if (mono.lineHeight.isSp) mono.lineHeight else 20.sp) * (ASK_COMMAND_LINES + 0.5f)).toDp() }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Theme[radii][radiusMedium])).background(Theme[colors][well])) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp)) {
            Box(
                Modifier
                    .weight(1f)
                    .padding(top = 14.dp, bottom = if (words) 4.dp else 14.dp)
                    .then(
                        when {
                            full -> Modifier
                            long -> Modifier.heightIn(max = most).scrollbar(scroll).verticalScroll(scroll)
                            // Held to the same height until it is known how long it is.
                            else -> Modifier.heightIn(max = most)
                        },
                    ),
            ) {
                // Part of it can be selected to copy on the desktop. It runs left to right in every language: turned round,
                // its slashes and dots would stand where they don't belong.
                CopyableOnDesktop {
                    BasicText(
                        command,
                        style = mono.copy(color = Theme[colors][textColor], textDirection = TextDirection.Ltr),
                        onTextLayout = { lines = it.lineCount },
                    )
                }
            }
            CopyButton(command, Modifier.padding(if (LocalDesktopLayout.current) 6.dp else 0.dp).size(MinTouchTarget))
        }
        if (words) {
            // Their own room for a finger's press starts them on the command's line.
            FlowRow(Modifier.padding(horizontal = 14.dp - ASK_WORD_AIR)) {
                if (long) AskWord(stringResource(if (full) Res.string.chat_show_less else Res.string.chat_approval_full_command), onClick = { full = !full })
                if (onEdit != null) {
                    AskWord(stringResource(Res.string.approvals3_edit), onClick = onEdit, enabled = editEnabled, spoken = stringResource(Res.string.approvals3_edit_spoken))
                }
            }
        }
    }
}

/**
 * One option over the whole width, with a line under it where its [words] need one ([detail]). [act] is what a tap on it
 * does: it answers, or it picks, and then [picked] says whether the moon at its end is full. [number] is what an answer by
 * voice calls it. [end] stands in the moon's place where an option is switched rather than picked.
 */
@Composable
internal fun AskOption(
    words: String,
    act: Modifier,
    detail: String? = null,
    picked: Boolean? = null,
    number: Int? = null,
    enabled: Boolean = true,
    end: @Composable () -> Unit = { if (picked != null) PhaseMark(if (picked) 1f else 0f, size = 18.dp) },
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .background(Theme[colors][if (picked == true) surface3 else surface2])
            .handCursor(enabled)
            .then(act)
            .heightIn(min = MinTouchTarget + 4.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(words, style = lunaRowWords, color = Theme[colors][if (enabled) textColor else textTertiary])
            if (detail != null) Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        if (number != null) {
            Text(number.toString(), style = Theme[typography][caption], color = Theme[colors][textTertiary], modifier = Modifier.clearAndSetSemantics {})
        }
        end()
    }
}

/**
 * The one lit key: what the user most likely came to do. [hint] is the key of the keyboard that does the same, for the
 * eye alone, as a screen reader is told by the button.
 */
@Composable
internal fun AskKey(
    words: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
    hint: String? = null,
) {
    Box(modifier.fillMaxWidth()) {
        Button(
            words,
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
            variant = variant,
            size = if (LocalAskLook.current.tight) ButtonSize.Medium else ButtonSize.Large,
            enabled = enabled,
            loading = loading,
        )
        if (hint != null) {
            Text(
                hint,
                style = Theme[typography][caption],
                color = if (enabled) Theme[colors][onAccent].fade(0.62f) else Theme[colors][textTertiary],
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 18.dp).clearAndSetSemantics {},
            )
        }
    }
}

/** An answer in plain words with a whole key's height to hit. [spoken] is what a screen reader hears where the words alone say too little. */
@Composable
internal fun AskWord(
    words: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Theme[colors][textSecondary],
    spoken: String? = null,
    hint: String? = null,
) {
    Row(
        modifier
            .heightIn(min = MinTouchTarget)
            .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
            .handCursor(enabled)
            .clickable(interactionSource = null, indication = rememberLunaPress(), enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (spoken == null) Modifier else Modifier.semantics { contentDescription = spoken })
            .padding(horizontal = ASK_WORD_AIR),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            words,
            style = Theme[typography][bodySmall].copy(fontWeight = FontWeight.SemiBold),
            color = if (enabled) color else Theme[colors][textMuted],
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (hint != null) {
            Text(hint, style = Theme[typography][caption], color = Theme[colors][textTertiary], modifier = Modifier.clearAndSetSemantics {})
        }
    }
}

/**
 * How wide each of a row of answers is in [room], or null where they only fit one under another. [whole] is what each
 * takes on one line, [least] what its longest word takes. Equal shares while every answer fits in one; else each its own
 * line and an equal part of what is left; else each its longest word and as much of the rest as it still lacks.
 */
internal fun askWordWidths(whole: List<Int>, least: List<Int>, room: Int): List<Int>? {
    if (whole.isEmpty()) return emptyList()
    val share = room / whole.size
    val widths = when {
        whole.all { it <= share } -> whole.map { share }
        whole.sum() <= room -> whole.map { it + (room - whole.sum()) / whole.size }
        least.sum() <= room -> {
            val lacking = whole.sum() - least.sum()
            whole.mapIndexed { i, wants -> least[i] + (room - least.sum()) * (wants - least[i]) / lacking }
        }
        else -> return null
    }
    // What the divisions left over goes to the last, so the row ends where the key over it does.
    return widths.dropLast(1) + (room - widths.dropLast(1).sum())
}

/** A row of answers ([AskWord]s) measured for a room: [beside] each other, or one under another where they only fit so. */
private class WordRow(private val words: List<Placeable>, private val beside: Boolean) {
    val height = if (beside) words.maxOfOrNull { it.height } ?: 0 else words.sumOf { it.height }

    fun Placeable.PlacementScope.place(top: Int) {
        var at = 0
        for (word in words) {
            if (beside) word.placeRelative(at, top + (height - word.height) / 2) else word.placeRelative(0, top + at)
            at += if (beside) word.width else word.height
        }
    }
}

private fun measureWords(words: List<Measurable>, room: Int): WordRow {
    val widths = askWordWidths(
        whole = words.map { it.maxIntrinsicWidth(Constraints.Infinity) },
        least = words.map { it.minIntrinsicWidth(Constraints.Infinity) },
        room = room,
    )
    return WordRow(words.mapIndexed { i, word -> word.measure(Constraints.fixedWidth(widths?.get(i) ?: room)) }, beside = widths != null)
}

/** Answers in plain words on a line of their own, for a pane that has more of them than fit under its key. */
@Composable
internal fun AskWords(modifier: Modifier = Modifier, words: @Composable () -> Unit) {
    Layout(content = words, modifier = modifier.fillMaxWidth()) { measurables, constraints ->
        val row = measureWords(measurables, constraints.maxWidth)
        layout(constraints.maxWidth, row.height) { with(row) { place(0) } }
    }
}

/**
 * The answers: the lit [key] over the whole width, and under it on one line the other answers ([words], each an
 * [AskWord]). A pane wide enough has them all on one line, and so has a short one with a single word.
 */
@Composable
internal fun AskAnswers(modifier: Modifier = Modifier, words: @Composable () -> Unit = {}, key: @Composable () -> Unit) {
    val tight = LocalAskLook.current.tight
    Layout(
        content = {
            Box(propagateMinConstraints = true) { key() }
            words()
        },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val room = constraints.maxWidth
        val others = measurables.drop(1)
        val apart = 12.dp.roundToPx()
        val end = 4.dp.roundToPx()
        val natural = others.map { maxOf(it.maxIntrinsicWidth(Constraints.Infinity), ASK_WORD_LEAST.roundToPx()) }
        val left = if (others.isEmpty()) room else room - natural.sum() - apart
        val wide = room >= ASK_WIDE.roundToPx() && left >= ASK_KEY_LEAST.roundToPx()
        if (wide || (tight && others.size == 1 && left >= room / 2)) {
            val face = measurables.first().measure(Constraints.fixedWidth(if (wide) minOf(left, ASK_KEY.roundToPx()) else left))
            val placed = others.mapIndexed { i, word -> word.measure(Constraints.fixedWidth(natural[i])) }
            val tall = maxOf(face.height, placed.maxOfOrNull { it.height } ?: 0)
            return@Layout layout(room, tall + end) {
                face.placeRelative(0, (tall - face.height) / 2)
                var x = face.width + apart
                for (word in placed) {
                    word.placeRelative(x, (tall - word.height) / 2)
                    x += word.width
                }
            }
        }
        val face = measurables.first().measure(Constraints.fixedWidth(room))
        if (others.isEmpty()) return@Layout layout(room, face.height + end) { face.placeRelative(0, 0) }
        val under = face.height + (if (tight) 2.dp else 6.dp).roundToPx()
        val row = measureWords(others, room)
        layout(room, under + row.height) {
            face.placeRelative(0, 0)
            with(row) { place(under) }
        }
    }
}

/** Answers as a pane in a short room has them, for a small notice that only says one thing: a lower key, with a single word beside it. */
@Composable
internal fun AskCompact(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAskLook provides AskLook(tight = true), content = content)
}

/** [value], and once that is gone the last one there was: what an [AskDialog] says stays as it is while it fades out. */
@Composable
internal fun <T : Any> rememberAsked(value: T?): T? {
    var last by remember { mutableStateOf(value) }
    if (value != null) last = value
    return last
}

/**
 * An [AskPane] over the dimmed screen, for what is asked wherever the user is: [title] is the question, [body] what
 * follows it, [foot] the answers. A tap beside it, Back and Escape are [onDismissRequest].
 */
@Composable
internal fun AskDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    foot: @Composable ColumnScope.() -> Unit,
    scroll: ScrollState = rememberScrollState(),
    body: @Composable ColumnScope.() -> Unit,
) {
    OpenModals.Count(visible)
    UnstyledDialog(
        visible = visible,
        onDismissRequest = onDismissRequest,
        overlay = { Scrim(scrimColor = Theme[colors][scrim], enter = fadeIn(), exit = fadeOut()) },
    ) {
        val desktop = LocalDesktopLayout.current
        // It takes the keyboard as it opens, so that Escape answers even where only its keys can be focused; a field in
        // it that took the focus first keeps it.
        val focus = remember { FocusRequester() }
        var focusInside by remember { mutableStateOf(false) }
        if (desktop) {
            LaunchedEffect(Unit) {
                withFrameNanos {}
                withFrameNanos {}
                if (!focusInside) runCatching { focus.requestFocus() }
            }
        }
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            DialogPanel(
                paneTitle = title,
                enter = fadeIn() + scaleIn(initialScale = 0.96f),
                exit = fadeOut() + scaleOut(targetScale = 0.96f),
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth().then(
                    if (!desktop) Modifier else Modifier
                        .onFocusChanged { focusInside = it.hasFocus }
                        .focusRequester(focus)
                        .focusable()
                        .onKeyEvent { event ->
                            val escape = event.type == KeyEventType.KeyDown && event.key == Key.Escape
                            if (escape) onDismissRequest()
                            escape
                        },
                ),
            ) {
                AskPane(share = 1f, floating = true, scroll = scroll, foot = foot) {
                    AskTitle(title)
                    body()
                }
            }
        }
    }
}

/** How much of the height a pane at the foot of a chat takes at most. */
private const val ASK_SHARE = 0.76f

/** The room a pane counts on where nothing bounds it (a preview in a scrolled page). */
private val ASK_ROOM = 640.dp

/** The Moon at the pane's corner: its size, how far in it stands from the pane's end, how much of it is above the pane, and the least room it shows in. */
private val ASK_MOON = 84.dp
private val ASK_MOON_SIDE = 16.dp
private val ASK_MOON_ABOVE = 34.dp
private val ASK_MOON_FROM = 460.dp

/** How many lines of a command show before the rest is scrolled to. */
private const val ASK_COMMAND_LINES = 5

/** The room for a press on either side of an answer's words, and the least an answer beside the key is wide. */
private val ASK_WORD_AIR = 8.dp
private val ASK_WORD_LEAST = 88.dp

/** From this width on the answers stand on one line, the key as wide as [ASK_KEY] and never less than [ASK_KEY_LEAST]. */
private val ASK_WIDE = 600.dp
private val ASK_KEY = 280.dp
private val ASK_KEY_LEAST = 200.dp
