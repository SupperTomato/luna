package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography

/** The column a [LedgerRow]'s time stands in, wider with larger text: a heading over such rows starts at the same edge. */
@Composable
fun ledgerTimeWidth(compact: Boolean = false): Dp = (if (compact) 46.dp else 54.dp) * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

/**
 * One line of Luna's ledger, the way chats, events and past runs are listed: when it was on the left, in a column of its
 * own, then what it was, with a [detail] under it, and at the far right a [mark] when it has a state worth showing (a
 * [PhaseMark]). No avatar, no box and no divider: the column of times holds the page together. [fresh] brings out one
 * not seen yet. The caller's [modifier] makes it a button.
 *
 * [lead] stands in the time's place (a tick while several are picked), [beside] follows the title (a pin, a tag) and
 * [after] ends the detail's line. [gutter] is how far in the row starts; [compact] is the wide sidebar's smaller row.
 */
@Composable
fun LedgerRow(
    time: String,
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    fresh: Boolean = false,
    detailColor: Color = if (fresh) Theme[colors][textSecondary] else Theme[colors][textTertiary],
    detailLines: Int = 1,
    gutter: Dp = 24.dp,
    compact: Boolean = false,
    lead: (@Composable () -> Unit)? = null,
    beside: (@Composable RowScope.() -> Unit)? = null,
    after: (@Composable () -> Unit)? = null,
    mark: (@Composable () -> Unit)? = null,
) {
    val line = if (compact) 20.sp else 23.sp
    Row(modifier.fillMaxWidth().padding(horizontal = gutter, vertical = if (compact) 8.dp else 11.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.width(ledgerTimeWidth(compact))) {
            if (lead != null) lead()
            else Text(
                time,
                style = Theme[typography][caption].copy(lineHeight = line),
                color = Theme[colors][if (fresh) textTertiary else textMuted],
                singleLine = true,
                overflow = TextOverflow.Clip,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 1.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = Theme[typography][body].copy(
                        fontSize = if (compact) 14.5.sp else 16.5.sp, lineHeight = line, fontWeight = if (fresh) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = Theme[colors][textColor],
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (beside != null) beside()
            }
            if (!detail.isNullOrEmpty() || after != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val style = Theme[typography][bodySmall]
                Text(
                    detail.orEmpty(), style = if (compact) style.copy(fontSize = 13.sp, lineHeight = 18.sp) else style,
                    color = detailColor, maxLines = detailLines, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (after != null) after()
            }
        }
        if (mark != null) Box(Modifier.padding(start = 12.dp).height(with(LocalDensity.current) { line.toDp() }), contentAlignment = Alignment.Center) { mark() }
    }
}
