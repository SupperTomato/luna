package dev.hermeskotlin.ui.chatextras4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.SessionRefusal
import dev.hermeskotlin.core.chat.surfaceName
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.CircleCheck
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RotateCw
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.chat.ChatActions
import dev.hermeskotlin.ui.chat.DockLine
import dev.hermeskotlin.ui.chat.dockGround
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Under the "open on another device" note: Pull it here, after a confirmation, when the gateway can
 * (`session.takeover`); otherwise why it can't. Draws nothing while the chat isn't refused.
 */
@Composable
fun ChatExtras4PullOffer(state: ChatState, actions: ChatActions) {
    val extras = actions.chatextras4 ?: return
    // After a confirmed /restart: the gateway going down and coming back (CommandViews.kt).
    val restart by extras.restart.collectAsStateWithLifecycle()
    restart?.let { watch ->
        NoteRow(
            stringResource(if (watch.back) Res.string.cx4_cmd_back else Res.string.cx4_cmd_restarting),
            if (watch.back) Glyphs.CircleCheck else Glyphs.RotateCw, onDismiss = extras::dismissRestart,
            tint = if (watch.back) Theme[colors][success] else null,
        )
    }
    val refused = state.refused
    LaunchedEffect(refused) { extras.checkPull(refused) }
    val pull by extras.pull.collectAsStateWithLifecycle()
    if (refused != SessionRefusal.OpenElsewhere && pull !is PullState.Pulled && pull !is PullState.Pulling) return
    var confirm by remember { mutableStateOf(false) }
    PullOfferView(pull, onPull = { confirm = true }, onDismiss = extras::dismissPull)
    if (confirm) {
        val from = (pull as? PullState.Offer)?.from
        Dialog(
            visible = true,
            onDismissRequest = { confirm = false },
            title = stringResource(Res.string.cx4_pull_confirm_title),
            message = stringResource(Res.string.cx4_pull_confirm_body, surfaceName(from) ?: stringResource(Res.string.cx4_pull_other_device)),
            actions = {
                Button(stringResource(Res.string.common_cancel), onClick = { confirm = false }, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.cx4_pull_action), onClick = {
                    confirm = false
                    extras.pullHere()
                })
            },
        )
    }
}

/**
 * How it stands with pulling the chat here, from [pull]: pure, so it can be drawn on its own. The moon says it before the
 * words do: copper while it is the user's turn to decide, half lit while the chat is on its way, full once it is here, and
 * dark where it can't come.
 */
@Composable
internal fun PullOfferView(pull: PullState, onPull: () -> Unit, onDismiss: () -> Unit) {
    val other = stringResource(Res.string.cx4_pull_other_device)
    fun where(from: String?) = surfaceName(from) ?: other
    val (text, action) = when (pull) {
        PullState.Idle, PullState.Checking -> return
        is PullState.Offer -> stringResource(Res.string.cx4_pull_offer, where(pull.from)) to stringResource(Res.string.cx4_pull_action)
        is PullState.Busy -> stringResource(Res.string.cx4_pull_busy, where(pull.from)) to null
        PullState.Pulling -> stringResource(Res.string.cx4_pull_pulling) to null
        is PullState.Pulled -> stringResource(Res.string.cx4_pull_done, where(pull.from)) to null
        PullState.Raced -> stringResource(Res.string.cx4_pull_raced) to stringResource(Res.string.cx4_pull_action)
        PullState.AtCapacity -> stringResource(Res.string.cx4_pull_capacity) to null
        is PullState.Elsewhere -> stringResource(Res.string.cx4_pull_elsewhere, where(pull.from)) to null
        PullState.Unsupported -> stringResource(Res.string.cx4_pull_unsupported) to null
        is PullState.Failed -> (pull.message ?: stringResource(Res.string.cx4_pull_failed)) to stringResource(Res.string.cx4_pull_action)
    }
    val (lit, tone) = when {
        action != null -> 1f to PhaseTone.NeedsYou
        pull is PullState.Pulling -> 0.5f to PhaseTone.Working
        pull is PullState.Pulled -> 1f to PhaseTone.Lit
        else -> 0f to PhaseTone.Quiet
    }
    DockLine(
        text,
        lit = lit,
        tone = tone,
        action = action,
        onAction = onPull,
        onDismiss = onDismiss.takeUnless { pull is PullState.Pulling },
    )
}

/** A note of one line with a mark of its own ([icon], in [tint] when it is good news) and a way to put it away. */
@Composable
internal fun NoteRow(text: String, icon: ImageVector, tint: Color? = null, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().dockGround().padding(start = PageGutter, end = PageGutter - (MinTouchTarget - NOTE_GLYPH) / 2),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIcon(icon, tint ?: Theme[colors][accentText], size = TintedIconSize.Small)
        Text(text, style = Theme[typography][bodySmall], color = Theme[colors][dev.hermeskotlin.designsystem.text], modifier = Modifier.weight(1f).padding(vertical = 10.dp))
        IconButton(Glyphs.X, contentDescription = stringResource(Res.string.chat_dismiss), onClick = onDismiss, tint = Theme[colors][textTertiary], iconSize = NOTE_GLYPH)
    }
}

private val NOTE_GLYPH = 18.dp
