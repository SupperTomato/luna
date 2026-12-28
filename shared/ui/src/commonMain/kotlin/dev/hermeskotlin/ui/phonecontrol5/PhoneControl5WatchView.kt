package dev.hermeskotlin.ui.phonecontrol5

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.phonecontrol4.ControlSession
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.approvals3.AskAnswers
import dev.hermeskotlin.ui.approvals3.AskCompact
import dev.hermeskotlin.ui.approvals3.AskKey
import dev.hermeskotlin.ui.approvals3.AskVerdict
import dev.hermeskotlin.ui.approvals3.askStopped
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.ScreenScaffold
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The separate screen, live (phonecontrol5): what Hermes's app shows on the screen Luna made for it, as large as the page
 * lets it be, with the session's time and Stop always on screen with it. It only shows; touches on the picture go nowhere.
 * Stateless, so snapshots can draw it: [frame] null shows that nothing is drawn there yet, [session] null that no
 * separate-screen session runs.
 */
@Composable
fun PhoneControl5WatchView(frame: ImageBitmap?, session: ControlSession?, now: Long, onStop: () -> Unit, onClose: () -> Unit) {
    ScreenScaffold(
        title = stringResource(Res.string.pc5ui_watch_title),
        onBack = onClose,
        scrollable = false,
    ) {
        val picture = if (session != null) frame else null
        BoxWithConstraints(Modifier.fillMaxSize().padding(start = PageCardSide, end = PageCardSide, bottom = 12.dp)) {
            if (picture != null && maxHeight < WATCH_SHORT) {
                // A cover screen, a phone on its side: the picture keeps the height there is, and the words stand beside it.
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { WatchedScreen(picture) }
                    Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = LunaRowInset), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.fillMaxWidth().weight(1f).verticalScrollWithBar()) { WatchWords(live = true) }
                        AskCompact { WatchFoot(session, now, onStop, onClose) }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (picture != null) {
                        Box(Modifier.padding(horizontal = LunaRowInset)) { WatchWords(live = true) }
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { WatchedScreen(picture) }
                    } else {
                        Column(
                            Modifier.fillMaxWidth().weight(1f).verticalScrollWithBar().padding(horizontal = LunaRowInset),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            WatchWords(live = false)
                            AskVerdict(stringResource(if (session == null) Res.string.pc5ui_watch_none else Res.string.pc5ui_watch_empty), lit = 0f)
                        }
                    }
                    Box(Modifier.padding(horizontal = LunaRowInset)) { WatchFoot(session, now, onStop, onClose) }
                }
            }
        }
    }
}

/** What this is, under the page's title: [live] while it shows a picture, an experiment, and only to watch. */
@Composable
private fun WatchWords(live: Boolean) {
    val said = listOfNotNull(
        if (live) stringResource(Res.string.pc5ui_live) else null,
        stringResource(Res.string.pc5ui_experimental),
        stringResource(Res.string.pc5ui_watch_only),
    )
    Text(watchSentences(said), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
}

/** [parts] as sentences of their own one after another, each closed with its script's stop. */
internal fun watchSentences(parts: List<String>): String = parts.fold("") { said, next ->
    // A Chinese stop brings its own room with it.
    said + (if (said.isEmpty() || said.endsWith('。')) "" else " ") + askStopped(next)
}

/** The separate screen as it is drawn there, set in a soft pane as a phone's glass is in its frame: without that, a dark app would run out into a dark page. */
@Composable
private fun WatchedScreen(frame: ImageBitmap) {
    val corner = Theme[radii][radiusLarge]
    Box(Modifier.glass(RoundedCornerShape(corner)).padding(WATCH_FRAME)) {
        Image(
            frame,
            contentDescription = stringResource(Res.string.pc5ui_watch_picture),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .aspectRatio(frame.width.toFloat() / frame.height.coerceAtLeast(1), matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(corner - WATCH_FRAME)),
        )
    }
}

/** How long Hermes has the screen for and how far it is, over the key that ends it: always in view, as the clearest control here. */
@Composable
private fun WatchFoot(session: ControlSession?, now: Long, onStop: () -> Unit, onClose: () -> Unit) {
    val small = Theme[typography][bodySmall]
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (session == null) {
            Text(stringResource(Res.string.pc5ui_watch_ended), style = small, color = Theme[colors][textSecondary])
            AskAnswers { AskKey(stringResource(Res.string.pc5ui_close), onClick = onClose, variant = ButtonVariant.Secondary) }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PhaseMark(0.5f, size = 14.dp, tone = PhaseTone.Working)
                    Text(stringResource(Res.string.pc4ui_running), style = Theme[typography][heading], color = Theme[colors][text])
                }
                val minutes = (((session.endsAt - now).coerceAtLeast(0) + 59_999) / 60_000).toInt()
                Text(
                    pluralStringResource(Res.plurals.moon_asks_in_control, session.steps, minutes, session.steps),
                    style = small.copy(fontFeatureSettings = "tnum"),
                    color = Theme[colors][textSecondary],
                )
            }
            AskAnswers { AskKey(stringResource(Res.string.pc4ui_stop), onClick = onStop, variant = ButtonVariant.Danger) }
        }
    }
}

/** Below this height the picture and the words stand beside each other. */
private val WATCH_SHORT = 460.dp

/** How much of its frame shows round the picture. */
private val WATCH_FRAME = 6.dp
