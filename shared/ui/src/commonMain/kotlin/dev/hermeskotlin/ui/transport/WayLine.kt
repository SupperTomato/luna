package dev.hermeskotlin.ui.transport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.transport.TransportChoice
import dev.hermeskotlin.core.transport.TransportKind
import dev.hermeskotlin.core.transport.TransportUse
import dev.hermeskotlin.core.transport.transportIsTailnetHost
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** What a connection to a gateway goes through; nothing on the [Straight] way. */
internal enum class Way { Straight, Tailnet, Ssh, Relay }

/**
 * The way connections to the gateway at [address] take. One that is picked but not set up yet isn't taken: they keep going
 * straight. A gateway at a tailnet address is reached through the tailnet, whatever runs this device's end of it.
 */
internal fun wayTo(address: String, choice: TransportChoice): Way = when {
    choice.routed && choice.kind == TransportKind.Ssh -> Way.Ssh
    choice.routed && choice.kind == TransportKind.Relay -> Way.Relay
    GatewayUrl.parseOrNull(address)?.host?.let(::transportIsTailnetHost) == true -> Way.Tailnet
    else -> Way.Straight
}

/** The same in words, for the quiet line of a row that leads there. */
@Composable
internal fun wayWords(address: String, choice: TransportChoice): String = stringResource(
    if (choice.kind != TransportKind.Direct && !choice.routed) Res.string.t4_kind_unfinished
    else when (wayTo(address, choice)) {
        Way.Straight -> Res.string.t4_kind_direct_on
        Way.Tailnet -> Res.string.moon_lists_way_tailnet
        Way.Ssh -> Res.string.t4_kind_ssh_on
        Way.Relay -> Res.string.t4_kind_relay_on
    },
)

/**
 * The way from this device to the gateway called [gateway], drawn as moons on one line: a small lit one for the device, the
 * gateway's own world at the far end, and a dark one between them for what the connection goes through, each with its name.
 * The line is dashed on a way kept for when the straight one doesn't answer, and where the last connection [failed].
 */
@Composable
internal fun WayLine(address: String, gateway: String, choice: TransportChoice, modifier: Modifier = Modifier, failed: Boolean = false) {
    val here = stringResource(if (isDesktop) Res.string.luna_settings_group_computer else Res.string.luna_settings_group_phone)
    val through = when (wayTo(address, choice)) {
        Way.Straight -> null
        Way.Tailnet -> stringResource(Res.string.moon_lists_way_tailnet_name)
        Way.Ssh -> choice.ssh?.host
        Way.Relay -> choice.relay?.relay?.substringAfter("://")
    }
    val dashed = failed || choice.routed && choice.use == TransportUse.WhenDirectFails
    val line = Theme[colors][if (failed) danger else textTertiary]
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = FAR_WORLD).drawBehind {
                val near = NEAR_MOON.toPx()
                val gap = WAY_GAP.toPx()
                val dashes = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())) else null
                val y = size.height / 2
                // Between two moons, clear of both; measured from the side reading starts at.
                fun between(from: Float, to: Float) {
                    if (to <= from) return
                    val mirrored = layoutDirection == LayoutDirection.Rtl
                    fun x(at: Float) = if (mirrored) size.width - at else at
                    drawLine(line, Offset(x(from), y), Offset(x(to), y), 1.5.dp.toPx(), StrokeCap.Round, dashes)
                }
                val end = size.width - FAR_WORLD.toPx() - gap
                if (through == null) between(near + gap, end)
                else {
                    between(near + gap, (size.width - near) / 2 - gap)
                    between((size.width + near) / 2 + gap, end)
                }
            },
        ) {
            PhaseMark(1f, Modifier.align(Alignment.CenterStart), size = NEAR_MOON)
            if (through != null) PhaseMark(0f, Modifier.align(Alignment.Center), size = NEAR_MOON, tone = PhaseTone.Quiet)
            World(gateway, Modifier.align(Alignment.CenterEnd), size = FAR_WORLD)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val names = listOfNotNull(here, through, gateway)
            names.forEachIndexed { i, name ->
                Text(
                    name,
                    style = Theme[typography][caption].copy(
                        textAlign = when (i) {
                            0 -> TextAlign.Start
                            names.lastIndex -> TextAlign.End
                            else -> TextAlign.Center
                        },
                    ),
                    color = Theme[colors][textSecondary],
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private val NEAR_MOON = 14.dp
private val FAR_WORLD = 44.dp

/** The air between a moon and the line that goes on from it. */
private val WAY_GAP = 9.dp
