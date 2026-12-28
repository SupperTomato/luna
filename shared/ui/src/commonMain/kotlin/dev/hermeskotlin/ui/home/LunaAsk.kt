package dev.hermeskotlin.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.ChevronLeft
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Settings2
import dev.hermeskotlin.designsystem.icons.SquarePen
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.shell.LunaDestination
import dev.hermeskotlin.ui.shell.icon
import dev.hermeskotlin.ui.shell.label
import org.jetbrains.compose.resources.stringResource

/**
 * The page behind the bar's one line: what is typed stands at its head as large as a title, with no box round it. It
 * looks through chats, pages and settings as it is typed; the keyboard's own key asks Hermes ([onAsk]). [focusAsks] going
 * up asks for the keyboard again.
 */
@Composable
internal fun LunaAskField(state: TextFieldState, focusAsks: Int, onAsk: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusAsks) { focus.requestFocus() }
    val prompt = stringResource(Res.string.moon_home_ask)
    val style = Theme[typography][title].atMost(38.dp)
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 10.dp, top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(Glyphs.ChevronLeft, contentDescription = stringResource(Res.string.sessions_close_search), onClick = onClose)
            if (state.text.isNotEmpty()) IconButton(Glyphs.X, contentDescription = stringResource(Res.string.moon_home_ask_clear), onClick = { state.clearText() })
        }
        BasicTextField(
            state,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp).focusRequester(focus).semantics { contentDescription = prompt },
            textStyle = style.copy(color = Theme[colors][text]),
            cursorBrush = SolidColor(Theme[colors][accent]),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            onKeyboardAction = { onAsk() },
            decorator = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (state.text.isEmpty()) Text(prompt, style = style, color = Theme[colors][textMuted], singleLine = true, overflow = TextOverflow.Ellipsis)
                    field()
                }
            },
        )
    }
}

/**
 * What the page offers above the chats it finds: with something [typed], asking Hermes that and the places it names;
 * before that, a new chat, a talk, and every place there is.
 */
@Composable
internal fun LunaAskOffers(
    typed: String,
    places: List<LunaDestination>,
    onAsk: (String) -> Unit,
    onNewChat: () -> Unit,
    onTalk: () -> Unit,
    onPlace: (LunaDestination) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp)) {
        if (typed.isNotBlank()) {
            AskRow(Glyphs.ArrowUp, stringResource(Res.string.moon_home_ask_hermes), detail = typed, onClick = { onAsk(typed) })
        } else {
            AskRow(Glyphs.SquarePen, stringResource(Res.string.luna_shell_new_chat), onClick = onNewChat)
            AskRow(Glyphs.AudioLines, stringResource(Res.string.luna_shell_dock_talk), onClick = onTalk)
        }
        val named = places.map { it to stringResource(it.label) }.filter { (_, name) -> typed.isBlank() || typed.trim().let { name.contains(it, ignoreCase = true) } }
        if (named.isNotEmpty()) {
            if (typed.isBlank()) LunaSectionLabel(stringResource(Res.string.moon_home_places))
            named.forEach { (place, name) -> AskRow(place.icon, name, onClick = { onPlace(place) }) }
        }
        if (typed.isNotBlank()) AskRow(Glyphs.Settings2, stringResource(Res.string.moon_home_ask_settings), detail = typed, onClick = onSettings)
    }
}

/** One thing the page offers: its symbol, what it is, and in quotes what it is about. */
@Composable
private fun AskRow(icon: ImageVector, words: String, onClick: () -> Unit, detail: String? = null) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(shape)
            .handCursor()
            .clickable(interaction, rememberHoverIndication(Theme[colors][text], shape), role = Role.Button, onClick = onClick)
            .padding(horizontal = LunaGutter, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIcon(icon, Theme[colors][accentText], size = TintedIconSize.Row)
        Column(Modifier.weight(1f)) {
            Text(words, style = Theme[typography][body].copy(fontWeight = FontWeight.Medium), color = Theme[colors][text], maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text("\u201C$detail\u201D", style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
