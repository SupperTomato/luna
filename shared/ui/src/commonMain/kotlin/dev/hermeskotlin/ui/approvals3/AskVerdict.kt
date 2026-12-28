package dev.hermeskotlin.ui.approvals3

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.EclipsedMoon
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.typography
import kotlin.math.PI
import kotlin.math.acos

/**
 * How things stand, in the serif, before a Moon that says it again: [lit] is how much of its face is in the light, so it
 * is full where all is well; null has it in the Earth's shadow, as something waits for the user. On a phone it stands out
 * beyond the words' margin and the page's side cuts it; a wider page has no side there, so it keeps to the margin.
 */
@Composable
internal fun AskVerdict(words: String, lit: Float?, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().heightIn(min = VERDICT_MOON)) {
        val out = if (maxWidth < VERDICT_WIDE) VERDICT_MOON_OUT else 0.dp
        val place = Modifier.align(Alignment.CenterEnd).offset(x = out)
        if (lit == null) EclipsedMoon(VERDICT_MOON, place) else RealMoon(VERDICT_MOON, place, phase = remember(lit) { moonLit(lit) })
        Text(
            words,
            style = Theme[typography][heading],
            color = Theme[colors][text],
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(end = VERDICT_MOON - out + 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** The waxing Moon with [lit] of its face in the light: 0 a new one, 1 a full one. */
internal fun moonLit(lit: Float): MoonPhase =
    MoonPhase.ofAge(acos(1 - 2 * lit.coerceIn(0f, 1f).toDouble()) / (2 * PI) * MoonPhase.SYNODIC_DAYS)

/** The Moon of a verdict, how far of it stands out beyond the words' margin, and from which width on it no longer does. */
private val VERDICT_MOON = 120.dp
private val VERDICT_MOON_OUT = 40.dp
private val VERDICT_WIDE = 480.dp
