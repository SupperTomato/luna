package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.rooms.DesktopRoom
import dev.hermeskotlin.core.rooms.RoomMember
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.UsersRound
import dev.hermeskotlin.ui.bots.BotFace
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.inbox.Words
import dev.hermeskotlin.ui.inbox.words
import dev.hermeskotlin.ui.resources.*

/**
 * The bot behind a room member's [profile]: the gateway's own when it still has it, so its picture and
 * chosen look show, else one made up from the profile so its world stays the same.
 */
internal fun BotFaces.roomBot(profile: String?): Bot {
    val name = profile?.takeIf { it.isNotBlank() } ?: "member"
    return find(name) ?: Bot(name = name)
}

/** One member's face. */
@Composable
internal fun RoomMemberFace(bot: Bot, faces: BotFaces, size: Dp, modifier: Modifier = Modifier) {
    BotFace(bot, faces.picture(bot), size, modifier)
}

/** Where one world of a conjunction stands: how wide it is and where its middle is, as parts of the square they share. */
internal data class ConjunctionPlace(val size: Float, val x: Float, val y: Float)

/**
 * The places of a room's worlds for this many [members]: one fills the square, two or three just touch, each smaller than
 * the one before as if it stood further off. More than three are told by the names beside them.
 */
internal fun conjunction(members: Int): List<ConjunctionPlace> = when {
    members <= 0 -> emptyList()
    members == 1 -> listOf(ConjunctionPlace(1f, 0.5f, 0.5f))
    members == 2 -> listOf(ConjunctionPlace(0.65f, 0.325f, 0.325f), ConjunctionPlace(0.522f, 0.739f, 0.739f))
    else -> listOf(ConjunctionPlace(0.56f, 0.324f, 0.31f), ConjunctionPlace(0.46f, 0.726f, 0.624f), ConjunctionPlace(0.38f, 0.336f, 0.78f))
}

/**
 * Who is in a room, as a small conjunction of their worlds in a square of [size], as wide as a bot's face, so rooms' names
 * line up with bots' in a list. Silent: what's beside it says who they are.
 */
@Composable
internal fun RoomConjunction(members: List<RoomMember>, faces: BotFaces, size: Dp, modifier: Modifier = Modifier) {
    val places = remember(members.size) { conjunction(members.size) }
    val shown = remember(members, faces) { members.take(places.size).map { faces.roomBot(it.profile ?: it.memberId) } }
    Box(modifier.size(size).clearAndSetSemantics {}) {
        if (places.isEmpty()) {
            TintedIcon(
                Glyphs.UsersRound,
                Theme[colors][accentText],
                Modifier.align(Alignment.Center),
                size = if (size >= 40.dp) TintedIconSize.Row else TintedIconSize.Small,
            )
        }
        places.forEachIndexed { i, place ->
            val face = size * place.size
            RoomMemberFace(shown[i], faces, face, Modifier.offset(size * place.x - face / 2, size * place.y - face / 2))
        }
    }
}

/** A Desktop room's members as roster rows, so their faces draw exactly as their bots' rows do. */
internal fun DesktopRoom.roomMembers(): List<RoomMember> =
    members.map { RoomMember(memberId = it.name, profile = it.name, handle = it.handle, displayName = it.name) }

/**
 * A Desktop room's row subtitle: its newest line as "who: what" on one line, the member by its bot's label
 * (the mirror names it by profile, "default"); "Needs you · " first when the room asks for the user, so the
 * dot says why. "Continue on Hermes Desktop" while the copy has no lines.
 */
internal fun DesktopRoom.rowSubtitle(faces: BotFaces): Words {
    val line = lines.lastOrNull() ?: return words(Res.string.rooms_desktop_continue)
    val who = if (line.fromUser) line.speaker else faces.roomBot(line.speaker).label
    val said = "$who: ${line.text}".replace(WHITESPACE, " ").trim()
    return if (needsYou) words(Res.string.rooms_needs_you_said, said) else Words.Raw(said)
}

private val WHITESPACE = Regex("\\s+")
