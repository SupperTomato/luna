package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.display
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.title as titleType
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * What the app shows instead of its screens while App lock is locked, until [onUnlock] succeeds: tonight's Moon alone in
 * its sky, and at the foot, under the thumb, what it waits for and the key. The Moon takes the room the words leave and
 * stays away where that is too little; in a low window the words scroll, and the key never leaves it.
 */
@Composable
fun AppLockCover(onUnlock: () -> Unit) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Theme[colors][background])
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        val low = maxHeight < LOW_WINDOW
        Column(Modifier.widthIn(max = COLUMN_MOST).fillMaxSize().padding(bottom = if (low) 16.dp else 24.dp)) {
            if (!low) SkyAbove(Modifier.weight(1f).fillMaxWidth())
            Column(
                (if (low) Modifier.weight(1f).verticalScrollWithBar() else Modifier)
                    .fillMaxWidth()
                    .padding(horizontal = PageGutter, vertical = if (low) 16.dp else 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(Res.string.app_lock_title),
                    style = Theme[typography][if (low) titleType else display],
                    color = Theme[colors][textColor],
                    modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(Res.string.app_lock_detail), style = Theme[typography][body], color = Theme[colors][textSecondary])
            }
            Button(
                stringResource(Res.string.common_unlock),
                onClick = onUnlock,
                size = ButtonSize.Large,
                modifier = Modifier.padding(horizontal = PageGutter).fillMaxWidth(),
            )
        }
    }
}

/** The Moon, partly out of the page's far side, as large as the room over the words allows. */
@Composable
private fun SkyAbove(modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val size = minOf(MOON_MOST, maxHeight - MOON_TOP)
        if (size >= MOON_LEAST) RealMoon(size, Modifier.align(Alignment.TopEnd).offset(x = size * 0.3f, y = MOON_TOP))
    }
}

/** Under this height there is no sky to speak of: the words and the key take it all. */
private val LOW_WINDOW = 400.dp

/** How wide the words and the key get on a tablet. */
private val COLUMN_MOST = 480.dp

private val MOON_MOST = 320.dp
private val MOON_LEAST = 120.dp
private val MOON_TOP = 24.dp
