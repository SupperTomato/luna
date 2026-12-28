package dev.hermeskotlin.ui.desktop4

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.desktop4.LocalComputer4Risk
import dev.hermeskotlin.core.desktop4.LocalComputer4Step
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.eyebrow
import dev.hermeskotlin.designsystem.icons.CornerDownRight
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.approvals3.AskOption
import dev.hermeskotlin.ui.approvals3.AskSaid
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/* The parts of "Run on this computer?" (LocalComputer4Ask): how it looks only; what runs is decided in LocalComputer4Chat. */

/** [path] with [home] written as `~`, as the user would type it. */
internal fun localComputer4Shown(path: String, home: String?): String {
    val h = home?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return path
    return when {
        path == h -> "~"
        path.startsWith("$h/") -> "~" + path.substring(h.length)
        else -> path
    }
}

/** The host for the Run button: its first label, so a long domain name doesn't push the words off the key. */
internal fun localComputer4ShortHost(host: String): String = host.substringBefore('.').ifEmpty { host }.let { if (it.length > 24) it.take(23) + "…" else it }

/**
 * [line] as drawn: a word joiner (U+2060, drawn as nothing) after each `-` and `/` inside a word, so a wrap never
 * splits `--flag` or a path at its punctuation and makes it read as something else. Only for drawing.
 */
internal fun localComputer4Unbroken(line: String): String = buildString(line.length + 8) {
    line.forEachIndexed { i, c ->
        append(c)
        if ((c == '-' || c == '/') && i + 1 < line.length && !line[i + 1].isWhitespace()) append('\u2060')
    }
}

private fun LocalComputer4Risk.words(): StringResource = when (this) {
    LocalComputer4Risk.Admin -> Res.string.d4_lc_risk_admin
    LocalComputer4Risk.Deletes -> Res.string.d4_lc_risk_deletes
    LocalComputer4Risk.Disks -> Res.string.d4_lc_risk_disks
    LocalComputer4Risk.System -> Res.string.d4_lc_risk_system
    LocalComputer4Risk.PipesToShell -> Res.string.d4_lc_risk_pipe
    LocalComputer4Risk.Download -> Res.string.d4_lc_risk_download
    LocalComputer4Risk.Pushes -> Res.string.d4_lc_risk_push
    LocalComputer4Risk.Secrets -> Res.string.d4_lc_risk_secrets
    LocalComputer4Risk.OutsideHome -> Res.string.d4_lc_risk_outside
}

/** Every rule a risky step hit, as one sentence: "Deletes files, runs as admin". */
@Composable
private fun riskWords(reasons: List<LocalComputer4Risk>): String {
    if (reasons.isEmpty()) return stringResource(Res.string.d4_lc_risk_generic)
    val all = reasons.map { stringResource(it.words()) }
    return all.mapIndexed { i, words -> if (i == 0) words else words.replaceFirstChar { it.lowercase() } }.joinToString()
}

/** Where the steps run, in a sentence: the computer, as you, and the shell's folder when it's known. */
@Composable
internal fun LocalComputer4Where(host: String, folder: String?) {
    Text(
        if (folder.isNullOrBlank()) stringResource(Res.string.moon_asks_here_on, host) else stringResource(Res.string.moon_asks_here_in, host, folder),
        style = Theme[typography][bodySmall],
        color = Theme[colors][textColor],
    )
}

/**
 * One step: which it is, what writing a file does and what makes a risky one risky, then the block as written, and under
 * it either why it can't be always allowed or that choice, where the question offers it. The choice is saved on Run, for
 * this exact command, on this computer, in every linked chat, until it is cleared in Settings › Desktop.
 */
@Composable
internal fun LocalComputer4StepView(
    index: Int,
    total: Int,
    step: LocalComputer4Step,
    harm: Boolean,
    reasons: List<LocalComputer4Risk>,
    allowOffered: Boolean,
    allowed: Boolean,
    onAllow: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (total > 1 || step.isWrite || harm) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // A lone step is all there is: the question says the rest.
                if (total > 1) {
                    Text(
                        stringResource(if (step.isWrite) Res.string.moon_asks_step_write else Res.string.moon_asks_step_command, index + 1, total),
                        style = Theme[typography][eyebrow],
                        color = Theme[colors][textColor],
                    )
                }
                if (step.isWrite || harm) {
                    AskSaid(
                        if (step.isWrite) stringResource(Res.string.d4_lc_write_how) else null,
                        risk = if (harm) riskWords(reasons) else null,
                    )
                }
            }
        }
        LocalComputer4Lines(
            (if (step.isWrite) step.content.trimEnd() else step.script.trimEnd()).take(4000),
            path = step.path,
        )
        when {
            harm -> Text(stringResource(Res.string.d4_lc_risky_asks), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            allowOffered -> AskOption(
                stringResource(Res.string.d4_lc_always),
                act = Modifier.toggleable(value = allowed, role = Role.Checkbox) { onAllow() },
                detail = stringResource(Res.string.d4_lc_always_scope, stringResource(Res.string.settings_section_desktop)),
                picked = allowed,
            )
        }
    }
}

/**
 * The block as written, line by line: each line numbered in a gutter, and a line too long for the width wraps with a
 * ↳ mark in the gutter instead of a number, so a wrap never reads as a new line. A file's [path] heads its block, so the
 * path and what goes in it read as one thing. Code runs left to right in every language, its gutter with it.
 */
@Composable
private fun LocalComputer4Lines(text: String, path: String?) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    val lines = remember(text) { text.split('\n') }
    val style = Theme[typography][code]
    val ink = Theme[colors][textColor]
    val dim = Theme[colors][textTertiary]
    val density = LocalDensity.current
    val gutter = (8 * lines.size.toString().length * density.fontScale + 6).dp
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .background(Theme[colors][well])
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        if (path != null) {
            BasicText(localComputer4Unbroken(path), style = style.copy(color = ink, fontWeight = FontWeight.SemiBold))
            Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(Theme[colors][stroke]))
        }
        lines.forEachIndexed { n, line ->
            var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
            Row {
                Box(Modifier.width(gutter)) {
                    BasicText((n + 1).toString(), style = style.copy(color = dim))
                    layout?.let { set ->
                        for (k in 1 until set.lineCount) {
                            val top = set.getLineTop(k)
                            val height = set.getLineBottom(k) - top
                            val icon = with(density) { (height * 0.62f).toDp() }.coerceAtMost(13.dp)
                            UnstyledIcon(
                                Glyphs.CornerDownRight,
                                contentDescription = null,
                                tint = Theme[colors][textSecondary],
                                modifier = Modifier.offset { IntOffset(0, (top + (height - icon.toPx()) / 2).toInt()) }.size(icon),
                            )
                        }
                    }
                }
                BasicText(
                    localComputer4Unbroken(line).ifEmpty { " " },
                    style = style.copy(color = ink),
                    onTextLayout = { layout = it },
                    modifier = Modifier.weight(1f).padding(start = 6.dp),
                )
            }
        }
    }
}

/** What to know right over the answers: how many of the steps are risky, and that Run waits until all were seen ([waits]). */
@Composable
internal fun LocalComputer4Before(risky: Int, total: Int, waits: Boolean) {
    val counted = risky > 0 && total > 1
    if (!counted && !waits) return
    Column(Modifier.padding(bottom = 10.dp)) {
        if (counted) Text(stringResource(Res.string.d4_lc_risky_count, risky, total), style = Theme[typography][bodySmall], color = Theme[colors][eclipse])
        if (waits) Text(stringResource(Res.string.d4_lc_scroll_hint), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    }
}
