package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.Pause

/**
 * No player in the desktop app yet: audio and video keep their file card, whose Save opens the file in the
 * computer's own player.
 */
@Composable
internal actual fun rememberChatMediaPlayer(): ChatMediaPlayer = NoMediaPlayer

@Composable
internal actual fun videoPlayIcon(playing: Boolean): ImageVector = if (playing) Glyphs.Pause else Glyphs.Play

@Composable
internal actual fun rememberVideoTouchExploration(): Boolean = false

/** Never shown: with [NoMediaPlayer] no video opens. */
@Composable
internal actual fun VideoSurface(player: ChatMediaPlayer, modifier: Modifier, controls: Boolean) = Unit
