package dev.hermeskotlin.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accentGlow
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.glow
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.ScreenScaffold
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** Settings › App icon: every icon as the launcher draws it; the one tapped goes on the home screen with Apply. */
@Composable
fun AppIconScreen(onBack: () -> Unit) {
    val icons = rememberAppIcons()
    val sizePx = with(LocalDensity.current) { STAMP.roundToPx() }
    val pictures by produceState(emptyMap<AppIcon, ImageBitmap>(), icons, sizePx) {
        value = AppIcon.entries.mapNotNull { icon -> icons.picture(icon, sizePx)?.let { icon to it } }.toMap()
    }
    PlatformBackHandler(enabled = true, onBack = onBack)
    AppIconView(
        current = icons.current,
        pictures = pictures,
        onBack = onBack,
        onApply = icons::apply,
    )
}

/** The page itself, stateless so previews can draw it: the icons as large as stamps, the picked one lit, and Apply under them. */
@Composable
internal fun AppIconView(
    current: AppIcon,
    pictures: Map<AppIcon, ImageBitmap>,
    onBack: () -> Unit,
    onApply: (AppIcon) -> Unit,
) {
    // The tapped one; Apply puts it on the home screen. Keyed on current, so it follows an apply.
    var picked by remember(current) { mutableStateOf(current) }
    ScreenScaffold(stringResource(Res.string.settings_app_icon), onBack = onBack, scrollable = false) {
        Column(Modifier.weight(1f).verticalScrollWithBar().padding(start = LunaPageGutter, end = LunaPageGutter, bottom = 24.dp)) {
            LunaStack(spacing = 26.dp) {
                // Said before one applies it: the app goes away for a moment, and its icon perhaps for longer.
                LunaPageNote(stringResource(Res.string.app_icon_restart))
                for (group in AppIconGroup.entries) Stamps(group, picked, pictures) { picked = it }
            }
        }
        Button(
            stringResource(Res.string.common_apply),
            onClick = { onApply(picked) },
            modifier = Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 12.dp, bottom = 16.dp),
            size = ButtonSize.Large,
            enabled = picked != current,
        )
    }
}

/** The icons of one [group] under its name, in lines of as many as fit. */
@Composable
private fun Stamps(group: AppIconGroup, picked: AppIcon, pictures: Map<AppIcon, ImageBitmap>, onPick: (AppIcon) -> Unit) {
    val icons = remember(group) { AppIcon.entries.filter { it.group == group } }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        LunaGroupLabel(stringResource(group.titleRes))
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset)) {
            val across = stampsAcross(maxWidth, LocalDensity.current.fontScale)
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                for (row in icons.chunked(across)) {
                    Row(Modifier.fillMaxWidth()) {
                        for (icon in row) Stamp(icon, pictures[icon], icon == picked, Modifier.weight(1f)) { onPick(icon) }
                        // A short line keeps to the columns of the ones above it.
                        repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/**
 * How many stamps go side by side in [room] with their names at [fontScale]: a group's six, or three, so that no line of
 * six is left short; two where the names are large.
 */
internal fun stampsAcross(room: Dp, fontScale: Float): Int {
    val fit = (room / (STAMP_ROOM * fontScale.coerceAtLeast(1f))).toInt()
    return if (fit >= 6) 6 else fit.coerceIn(2, 3)
}

/** One icon with its name under it. The [picked] one is lit, and a finger lights the one it is on; the others stand in the dark. */
@Composable
private fun Stamp(icon: AppIcon, picture: ImageBitmap?, picked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val name = stringResource(icon.labelRes)
    val presses = remember { MutableInteractionSource() }
    val pressed by presses.collectIsPressedAsState()
    val light by animateFloatAsState(if (picked || pressed) 1f else UNLIT, if (lunaMotionAllowed()) tween(180) else snap())
    // The phone cuts the icons to a shape of its own: round light goes behind a square one as well as a round one.
    val around = if (picked) Modifier.glow(CircleShape, Shadow(radius = 30.dp, color = Theme[colors][accentGlow])) else Modifier
    Column(
        modifier
            .handCursor()
            .selectable(selected = picked, interactionSource = presses, indication = null, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(STAMP).then(around)) {
            val dimmed = Modifier.size(STAMP).graphicsLayer { alpha = light }
            if (picture != null) {
                Image(picture, contentDescription = null, modifier = dimmed)
            } else {
                Box(dimmed.background(Theme[colors][surface2], RoundedCornerShape(Theme[radii][radiusLarge])))
            }
        }
        Row(Modifier.padding(end = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                style = Theme[typography][bodySmall].copy(fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium),
                color = Theme[colors][if (picked) textColor else textSecondary],
                maxLines = 2,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (picked) PhaseMark(1f, size = 10.dp)
        }
    }
}

/** How large an icon stands on the page, and the room it takes with its name and the air to the next. */
private val STAMP = 80.dp
private val STAMP_ROOM = 90.dp

/** How much of an icon that isn't picked is seen. */
private const val UNLIT = 0.55f
