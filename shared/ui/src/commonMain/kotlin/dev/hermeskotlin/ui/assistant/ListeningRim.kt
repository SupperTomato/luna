package dev.hermeskotlin.ui.assistant

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.ui.voice.LunaVoiceHorizon
import dev.hermeskotlin.ui.voice.VoiceRim

/**
 * The light the panel listens with: the voice screen's horizon ([LunaVoiceHorizon]) at the panel's foot, swelling as loud as
 * you speak. It lies behind the panel's words and takes their size ([modifier]). Its light is gone a line or two over it, so
 * that what is being said is read on the dark.
 */
@Composable
internal fun ListeningRim(level: Float, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        LunaVoiceHorizon(VoiceRim.Listening, level, drop = RimDrop, modifier = Modifier.height(RimStands), reach = RIM_REACH) {}
    }
}

/**
 * Whether a panel [height] tall listens with the rim at its foot. The rim and the key under it take [RimFoot], and what is
 * being said needs its lines over that: in less (over a keyboard, on a phone on its side) the key stays at the line's end.
 */
internal fun assistantShowsRim(height: Dp): Boolean = height >= RimPanel

/** How high the rim stands over the panel's foot, and the room it takes with the air between it and the last line of words. */
private val RimStands = 98.dp
internal val RimFoot = 126.dp

/** How much lower the rim is at the panel's sides, and how much of the voice screen's distance its light goes. */
private val RimDrop = 26.dp
private const val RIM_REACH = 0.45f

private val RimPanel = 300.dp
