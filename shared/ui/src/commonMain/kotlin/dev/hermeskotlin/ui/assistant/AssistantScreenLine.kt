package dev.hermeskotlin.ui.assistant

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.LassoSelect
import dev.hermeskotlin.designsystem.icons.ScanText
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusXSmall
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.rememberImageBitmap
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** The call-up's screen is there to go along with the question, or on its way. */
internal val AssistantCardState.offersScreen: Boolean
    get() = circled == null && screenOffered && !screen.missed && !(screen.context.isEmpty && screen.pending == 0)

/**
 * What can go along with the question, on one line over it with its small picture first: the part of the screen that was
 * circled, the whole screen for the call-up's first question, or why there is none. Nothing where there is nothing to show.
 */
@Composable
internal fun AssistantScreenLine(state: AssistantCardState, actions: AssistantActions, onOpenScreenSettings: () -> Unit) {
    when {
        state.circled != null -> CircledLine(state.circled, onCircleAgain = actions::startCircling, onRemove = actions::dropCircled)
        state.offersScreen -> OfferedLine(state.screen, state.includeScreen, onIncluded = actions::setIncludeScreen, onCircle = actions::startCircling)
        state.screenOffered && state.screen.missed -> MissedLine(onOpenScreenSettings)
    }
}

/**
 * The screen, sent only once the user says yes: the whole line is the one checkbox, and the moon at its end is full when
 * the screen goes along. Its picture and the app it came from show either way.
 */
@Composable
private fun OfferedLine(screen: ScreenCapture, included: Boolean, onIncluded: (Boolean) -> Unit, onCircle: () -> Unit) {
    val context = screen.context
    val circles = screen.screenshot != null
    Row(Modifier.fillMaxWidth().padding(start = PageCardSide, end = if (circles) KeySide else PageCardSide), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .handCursor()
                .clickable(
                    role = Role.Checkbox,
                    onClickLabel = stringResource(if (included) Res.string.assistant_leave_screen_out else Res.string.assistant_include_screen),
                ) { onIncluded(!included) }
                .semantics { toggleableState = ToggleableState(included) }
                .heightIn(min = 60.dp)
                .padding(horizontal = SheetGutter - PageCardSide, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(PictureGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val shot = screen.screenshot?.let { rememberImageBitmap(it, maxEdge = 160) }
            when {
                shot != null -> Image(
                    shot, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = PictureWidth, height = 44.dp).clip(RoundedCornerShape(Theme[radii][radiusXSmall])),
                )
                screen.pending > 0 -> LineMark { Spinner(Modifier.size(18.dp)) }
                else -> ScreenMark()
            }
            LineWords(
                stringResource(if (included) Res.string.assistant_this_screen else Res.string.assistant_include_this_screen),
                when {
                    screen.pending > 0 && context.isEmpty -> stringResource(Res.string.assistant_reading_screen)
                    context.screenshot == null -> listOfNotNull(screen.app, stringResource(Res.string.assistant_text_only)).joinToString()
                    else -> screen.app ?: stringResource(Res.string.assistant_screenshot)
                },
            )
            PhaseMark(if (included) 1f else 0f, size = 18.dp, tone = if (included) PhaseTone.Lit else PhaseTone.Quiet)
        }
        if (circles) IconButton(Glyphs.LassoSelect, contentDescription = stringResource(Res.string.assistant_circle_part), onClick = onCircle)
    }
}

/** The part the user circled, held for their question: the crop as it is, to circle again or take away. */
@Composable
private fun CircledLine(part: ScreenContext, onCircleAgain: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = SheetGutter, end = KeySide, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(PictureGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val crop = part.screenshot?.let { rememberImageBitmap(it, maxEdge = 320) }
        if (crop != null) {
            // Whole, not cut again: a wide strip should still read as the strip that was circled.
            Image(
                crop, contentDescription = stringResource(Res.string.assistant_what_you_circled), contentScale = ContentScale.Fit,
                modifier = Modifier.heightIn(max = 44.dp).widthIn(max = 72.dp).clip(RoundedCornerShape(Theme[radii][radiusXSmall])),
            )
        } else {
            LineMark { Spinner(Modifier.size(18.dp)) }
        }
        LineWords(stringResource(Res.string.assistant_circled), part.app)
        // Side by side with no gap: each is a whole target, and the words keep the room on a narrow phone.
        Row {
            IconButton(Glyphs.LassoSelect, contentDescription = stringResource(Res.string.assistant_circle_again), onClick = onCircleAgain)
            IconButton(Glyphs.X, contentDescription = stringResource(Res.string.assistant_remove_circled), onClick = onRemove)
        }
    }
}

/**
 * Android said the screen was coming and sent none of it: the assistant settings don't share the screen. Says so and where
 * to change it, instead of an offer that waits forever.
 */
@Composable
private fun MissedLine(onOpenSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = SheetGutter, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(PictureGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScreenMark()
        Beside(
            start = { Column { LineText(stringResource(Res.string.assistant_cant_see_screen), stringResource(Res.string.assistant_turn_on_screen_text)) } },
            end = {
                Box(Modifier.padding(vertical = 4.dp)) {
                    Button(stringResource(Res.string.common_settings), onClick = onOpenSettings, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
                }
            },
            modifier = Modifier.weight(1f),
            onBaseline = false,
        )
    }
}

/** What stands at the line's start where there is no picture, as wide as one, so that the words keep their edge. */
@Composable
private fun LineMark(content: @Composable () -> Unit) = Box(Modifier.size(PictureWidth), contentAlignment = Alignment.Center) { content() }

@Composable
private fun ScreenMark() = LineMark {
    UnstyledIcon(Glyphs.ScanText.duotone(), contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(25.dp))
}

@Composable
private fun RowScope.LineWords(title: String, quiet: String?) = Column(Modifier.weight(1f)) { LineText(title, quiet) }

/** The line's words, in the type of the panel's other rows. */
@Composable
private fun LineText(title: String, quiet: String?) {
    Text(title, style = Theme[typography][body].copy(fontSize = 16.5.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp), color = Theme[colors][textColor])
    if (quiet != null) {
        Text(quiet, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The picture's width and the air after it: together the mark and the air of the panel's rows, so their words stand on one edge. */
private val PictureWidth = 28.dp
private val PictureGap = 13.dp
