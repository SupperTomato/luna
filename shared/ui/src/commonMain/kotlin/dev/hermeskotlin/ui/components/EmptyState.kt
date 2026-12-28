package dev.hermeskotlin.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body as bodyStyle
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.EclipsedMoon
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.rememberShownMoon
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary as textSecondaryColor
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop

/**
 * Nothing to show, all clear, or something that went wrong: a page's own words on its margin, with the Moon that says
 * which half out of the corner above them. A thin crescent for what has nothing in it yet, tonight's Moon for an "all
 * clear" ([moon]), the eclipse for an [error]; then the [title] in the serif, what to know, and an optional [action].
 *
 * On a short screen (a folded phone's cover, a phone on its side, a low window) or in a narrow pane there's no Moon, only
 * the [icon] over smaller words, so the action is in view without looking for it. It scrolls when even that or large text
 * can't fit, so the action is never cut off.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    error: Boolean = false,
    moon: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.TopCenter) {
        val short = maxHeight < 420.dp || maxWidth < 280.dp
        // Out of the page's own corner, or of the words' where the page is much wider than they are.
        val side = ((maxWidth - WORDS_MOST) / 2).coerceAtLeast(0.dp)
        if (!short) {
            val place = Modifier.align(Alignment.TopEnd).padding(end = side).offset(x = MOON_SIZE * 0.3f, y = 12.dp)
            if (error) EclipsedMoon(MOON_SIZE, place) else RealMoon(MOON_SIZE, place, phase = if (moon) rememberShownMoon() else NothingYet)
        }
        Column(
            Modifier
                .widthIn(max = WORDS_MOST)
                .fillMaxWidth()
                .verticalScrollWithBar()
                .heightIn(min = maxHeight)
                .padding(horizontal = PageGutter)
                .padding(top = if (short) 16.dp else MOON_SIZE + 22.dp, bottom = if (short) 16.dp else 48.dp),
            verticalArrangement = Arrangement.spacedBy(if (short) 6.dp else 10.dp, if (short) Alignment.CenterVertically else Alignment.Top),
        ) {
            if (short) {
                UnstyledIcon(icon.duotone(), contentDescription = null, tint = Theme[colors][if (error) danger else accentText], modifier = Modifier.padding(bottom = 4.dp).size(28.dp))
            }
            Text(
                title,
                style = Theme[typography][if (short) headingStyle else titleStyle],
                color = Theme[colors][textColor],
                modifier = Modifier.semantics { heading() },
            )
            // A title can say it all. Otherwise an error's reason or a command to run: the desktop selects it to copy.
            if (body.isNotBlank()) {
                CopyableOnDesktop { Text(body, style = Theme[typography][if (short) bodySmall else bodyStyle], color = Theme[colors][textSecondaryColor]) }
            }
            // One item in the column, however many buttons a caller puts in it.
            if (action != null) Box(Modifier.padding(top = if (short) 6.dp else 12.dp)) { action() }
        }
    }
}

/** The last thin crescent, lit on the side that's in view. */
private val NothingYet = MoonPhase.ofAge(26.4)
private val MOON_SIZE = 216.dp
private val WORDS_MOST = 440.dp
