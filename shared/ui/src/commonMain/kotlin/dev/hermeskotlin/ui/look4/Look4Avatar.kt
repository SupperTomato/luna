package dev.hermeskotlin.ui.look4

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.appearance3.appearance3Hex
import dev.hermeskotlin.core.look4.Look4AvatarModel
import dev.hermeskotlin.core.look4.Look4LipSync
import dev.hermeskotlin.core.settings.*
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.bots.blobatar.*
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.Field
import dev.hermeskotlin.ui.settings.SwitchRow
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Whether a face speaks while Hermes does, and which: the three of them side by side, picked by what they look like. */
@Composable
internal fun Look4AvatarRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val look = settings.look4
    SwitchRow(
        title = stringResource(Res.string.look4_avatar),
        detail = stringResource(Res.string.look4_avatar_detail),
        checked = look.avatar,
        onCheckedChange = { enabled -> onUpdate { it.copy(look4 = it.look4.copy(avatar = enabled)) } },
    )
    if (look.avatar) {
        Divider()
        Field(stringResource(Res.string.look4_avatar_model)) {
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                for (model in Look4AvatarModel.entries) {
                    AvatarChoice(model, picked = model == look.avatarModel, Modifier.weight(1f)) {
                        onUpdate { it.copy(look4 = it.look4.copy(avatarModel = model)) }
                    }
                }
            }
        }
    }
}

/** One face, free on the pane: the [picked] one in full light with a small moon after its name, the others stepped back. */
@Composable
private fun AvatarChoice(model: Look4AvatarModel, picked: Boolean, modifier: Modifier, onPick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .selectable(selected = picked, role = Role.RadioButton, onClick = onPick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Look4AvatarDrawing(model, 72.dp, Modifier.alpha(if (picked) 1f else STEPPED_BACK), expression = { BlobatarExpression.Idle }) { 0f }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                look4AvatarName(model),
                style = Theme[typography][bodySmall].copy(fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium),
                color = Theme[colors][if (picked) text else textSecondary],
                modifier = Modifier.weight(1f, fill = false),
            )
            if (picked) PhaseMark(1f, size = 10.dp)
        }
    }
}

/** The light left on a face that isn't the one in use. */
private const val STEPPED_BACK = 0.5f

@Composable
private fun look4AvatarName(model: Look4AvatarModel): String = stringResource(when (model) {
    Look4AvatarModel.Round -> Res.string.look4_avatar_round
    Look4AvatarModel.Cloud -> Res.string.look4_avatar_cloud
    Look4AvatarModel.Droplet -> Res.string.look4_avatar_drop
})

@Composable
internal fun Look4SpeakingAvatar(model: Look4AvatarModel, speaking: Boolean, side: Dp, modifier: Modifier) {
    val motion = lunaMotionAllowed()
    if (motion) DisposableEffect(Unit) {
        Look4LipSync.watch()
        onDispose { Look4LipSync.unwatch() }
    }
    var mouth by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(speaking, motion) {
        mouth = 0f
        if (speaking && motion) {
            while (true) {
                withFrameNanos { }
                val target = Look4LipSync.level() ?: 0f
                mouth += (target - mouth) * if (target > mouth) 0.70f else 0.43f
            }
        }
    }
    Look4Avatar(model, side, modifier, mouth = { if (speaking && motion) mouth else 0f })
}

@Composable
internal fun Look4Avatar(model: Look4AvatarModel, side: Dp, modifier: Modifier = Modifier, mouth: () -> Float) {
    var taps by remember(model) { mutableIntStateOf(0) }
    var reacting by remember(model) { mutableStateOf(false) }
    LaunchedEffect(model, taps) {
        if (taps > 0) {
            reacting = true
            delay(1000)
            reacting = false
        }
    }
    val name = look4AvatarName(model)
    Look4AvatarDrawing(model, side,
        modifier.semantics { contentDescription = name }
            .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.look4_avatar_expression)) { taps++ },
        expression = { if (reacting) look4TapExpressions[(taps - 1).mod(look4TapExpressions.size)] else BlobatarExpression.Idle },
        mouth = mouth,
    )
}

@Composable
private fun Look4AvatarDrawing(model: Look4AvatarModel, side: Dp, modifier: Modifier, expression: () -> BlobatarExpression, mouth: () -> Float) {
    val fill = appearance3Hex(Theme[colors][accent].toArgb())
    val ink = appearance3Hex(Theme[colors][onAccent].toArgb())
    val resolved = remember(model, fill, ink) {
        val shape = when (model) {
            Look4AvatarModel.Round -> 0.11
            Look4AvatarModel.Cloud -> 0.825
            Look4AvatarModel.Droplet -> 0.8875
        }
        resolveBlobatar("voice-${model.name}", BlobatarOptions(
            traitOverrides = mapOf("shape" to fixedTrait(shape)),
            palette = BlobatarPaletteOverride(head = fill, eye = ink),
            enforceContrast = false,
        ))
    }
    val opticalScale = when (model) {
        Look4AvatarModel.Round -> 1f
        Look4AvatarModel.Cloud -> 1.12f
        Look4AvatarModel.Droplet -> 1.16f
    }
    Canvas(modifier.size(side)) {
        scale(opticalScale) { drawBlobatar(resolved, expression(), mouthOpen = mouth()) }
    }
}

private val look4TapExpressions = listOf(BlobatarExpression.Happy, BlobatarExpression.Wink, BlobatarExpression.Surprised)
