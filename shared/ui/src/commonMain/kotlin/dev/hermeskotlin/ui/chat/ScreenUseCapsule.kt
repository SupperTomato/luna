package dev.hermeskotlin.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.SCREEN_USE_SHOWN_MS
import dev.hermeskotlin.core.chat.ScreenUseKind
import dev.hermeskotlin.core.chat.ScreenUseNotice
import dev.hermeskotlin.core.chat.ScreenUseTracker
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.screenUseTold
import dev.hermeskotlin.core.settings.withScreenUseQuiet
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.math.abs
import kotlin.time.Clock
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * "<bot> is using its browser / the computer's screen": a small pane over the chat when its bot starts a `browser_*` or
 * `computer_use` tool live, once per bot per few minutes. It goes after a few seconds, on a swipe or ✕; Stop ends the
 * turn, and "Not for this bot" turns the notice off for this bot (Settings › Chat brings it back).
 */
@Composable
internal fun ScreenUseCapsule(state: ChatState, bot: String?, onStop: () -> Unit) {
    val settings = LocalAppSettings.current
    val tracker = remember(bot) { ScreenUseTracker() }
    var notice by remember(bot) { mutableStateOf<ScreenUseNotice?>(null) }
    LaunchedEffect(state, bot) {
        val next = tracker.next(state, bot, Clock.System.now().toEpochMilliseconds()) ?: return@LaunchedEffect
        if (settings.screenUseTold(bot)) notice = next
    }
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        delay(SCREEN_USE_SHOWN_MS)
        notice = null
    }
    var shown by remember { mutableStateOf<ScreenUseNotice?>(null) }
    notice?.let { shown = it }
    val moves = lunaMotionAllowed()
    AnimatedVisibility(
        visible = notice != null,
        enter = if (moves) fadeIn() + slideInVertically { -it } else fadeIn(),
        exit = if (moves) fadeOut() + slideOutVertically { -it } else fadeOut(),
    ) {
        shown?.let { current ->
            val name = LocalBotFaces.current.find(current.bot)?.label ?: current.bot ?: stringResource(Res.string.screenuse_your_bot)
            var dragged by remember { mutableStateOf(0f) }
            Surface(
                Modifier
                    .widthIn(max = 460.dp)
                    .padding(horizontal = PageCardSide)
                    .draggable(
                        rememberDraggableState { dragged += it },
                        Orientation.Horizontal,
                        onDragStopped = { if (abs(dragged) > SWIPE_PX) notice = null; dragged = 0f },
                    ),
                elevated = true,
            ) {
                Column(Modifier.padding(start = PageGutter - PageCardSide, end = 2.dp, top = 4.dp, bottom = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Still: the step it speaks of has the moon that breathes.
                        WorkMoon(WorkState.UnderWay, breathes = false)
                        Text(
                            stringResource(if (current.kind == ScreenUseKind.Browser) Res.string.screenuse_browser else Res.string.screenuse_screen, name),
                            Modifier.weight(1f).padding(start = WorkGap, end = 4.dp),
                            style = lunaRowWords,
                            color = Theme[colors][text],
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(Glyphs.X, contentDescription = stringResource(Res.string.screenuse_dismiss), onClick = { notice = null }, iconSize = 18.dp)
                    }
                    // The first key's word starts where the words over it do.
                    FlowRow(Modifier.padding(start = WorkMoonSize + WorkGap - ButtonSize.Small.horizontalPadding)) {
                        // Watch the bot's screen, where the gateway offers one (botscreen/BotScreenEntry.kt).
                        dev.hermeskotlin.ui.botscreen.BotScreenWatchButton(current.bot, name) { notice = null }
                        Button(stringResource(Res.string.screenuse_stop), onClick = { notice = null; onStop() }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                        Button(stringResource(Res.string.screenuse_mute_bot), onClick = {
                            notice = null
                            screenUseSettings()?.update { it.withScreenUseQuiet(current.bot, true) }
                        }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                    }
                }
            }
        }
    }
}

private fun screenUseSettings(): SettingsStore? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<SettingsStore>() }.getOrNull()

private const val SWIPE_PX = 80f
