package dev.hermeskotlin.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * A page of numbers on its way, as Insights lays them out: the headline figure on the page's margin, the month's moons on
 * their pane, then a few models with their thin bars.
 */
@Composable
fun ReportSkeleton() {
    val loading = stringResource(Res.string.app_loading)
    Column(
        Modifier.fillMaxSize().padding(top = 8.dp).semantics(mergeDescendants = true) { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Column(Modifier.padding(horizontal = PageGutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Skeleton(Modifier.width(184.dp).height(46.dp), RoundedCornerShape(Theme[radii][radiusSmall]))
            Skeleton(Modifier.width(228.dp).height(12.dp), CircleShape)
        }
        Column(
            Modifier.padding(horizontal = PageCardSide).fillMaxWidth().glass(RoundedCornerShape(Theme[radii][radiusLarge])).padding(horizontal = 12.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            repeat(4) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { repeat(7) { Skeleton(Modifier.size(30.dp), CircleShape) } }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = PageGutter), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            listOf(0.4f, 0.28f, 0.34f).forEach { width ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Skeleton(Modifier.fillMaxWidth(width).height(12.dp), CircleShape)
                    Skeleton(Modifier.fillMaxWidth().height(3.dp), CircleShape)
                }
            }
        }
    }
}

/** A list on its way, drawn as the list will be: [rows] stand-in rows on the page itself, each a round mark, a title and a quieter line. */
@Composable
fun ListSkeleton(rows: Int = 6) {
    val loading = stringResource(Res.string.app_loading)
    Column(Modifier.fillMaxSize().padding(horizontal = PageGutter, vertical = 6.dp).semantics(mergeDescendants = true) { contentDescription = loading }) {
        repeat(rows) { i ->
            Row(
                // Each a little fainter than the one above, as a list that nobody knows the end of.
                Modifier.fillMaxWidth().height(66.dp).alpha((1f - i * 0.13f).coerceAtLeast(0.2f)),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Skeleton(Modifier.size(28.dp), CircleShape)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Skeleton(Modifier.fillMaxWidth(LINE_WIDTHS[i % LINE_WIDTHS.size]).height(12.dp), CircleShape)
                    Skeleton(Modifier.fillMaxWidth(LINE_WIDTHS[(i + 3) % LINE_WIDTHS.size] * 0.8f).height(9.dp), CircleShape)
                }
            }
        }
    }
}

private val LINE_WIDTHS = listOf(0.7f, 0.5f, 0.85f, 0.6f, 0.4f, 0.75f)
