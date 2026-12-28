package dev.hermeskotlin.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography

/**
 * The ink of a part's name: a step under the page's own words, so that the name is larger than the rows it is over and as
 * easily found, and still doesn't call louder than what they say.
 */
val sectionInk: Color
    @Composable get() = lerp(Theme[colors][textSecondary], Theme[colors][text], 0.72f)

/**
 * "Today", "Earlier": the name of a part of a page, in Newsreader and its own ink ([sectionInk], never all capitals), marked as a
 * heading. It starts where the rows under it do, and needs no line or box to hold them together. A long one,
 * or one in a large font, takes a second line rather than losing the words that tell its section from the next.
 */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = sectionInk) {
    val named = Theme[typography][section]
    Text(
        text,
        // A desktop's columns are narrower and nearer the eye. Large already, it grows no further than two lines hold.
        style = (if (LocalDesktopLayout.current) named.copy(fontSize = 17.sp, lineHeight = 22.sp) else named).atMost(SECTION_MOST),
        color = color,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics {
            heading()
            contentDescription = text
        },
    )
}

/** As tall as the name of a part of a page gets at the largest text sizes: still over the words under it. */
private val SECTION_MOST = 34.dp
