package dev.hermeskotlin.ui.bots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.BotTrouble
import dev.hermeskotlin.core.chat.Waiting
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.earthshine
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.rememberImageBitmap
import dev.hermeskotlin.ui.chatnav4.botRunLine
import dev.hermeskotlin.ui.chatnav4.rememberBotRun
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.waitingWord
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

// What a bot is and does at this moment, said and drawn the same as a world, as a row and on its sheet.

/** What the Bots page knows of one bot. */
@Immutable
internal data class BotNow(
    val bot: Bot,
    val picture: ByteArray? = null,
    /** Its Bot Chat is the one open beside the list. */
    val selected: Boolean = false,
    /** Another of its chats is. */
    val outlined: Boolean = false,
    val unread: Boolean = false,
    /** A turn runs in its chat. */
    val thinking: Boolean = false,
    /** It works on something outside its chat. */
    val working: Boolean = false,
    /** Its chat is on its way after a tap. */
    val opening: Boolean = false,
    val hidden: Boolean = false,
    /** Another bot goes by the same name, so its handle is said too. */
    val showHandle: Boolean = false,
    /** Why it can't work until something is fixed. */
    val trouble: BotTrouble? = null,
    /** A routine of its that went wrong the last time. */
    val failingRoutine: CronJob? = null,
    /** What its chat waits for the user with. */
    val waiting: Waiting? = null,
) {
    /** The small moon on its face: copper for what needs the user, half lit while it works, none at rest. */
    val mark: FaceMark?
        get() = when {
            waiting != null || trouble != null || failingRoutine != null -> FaceMark.Attention
            working || thinking -> FaceMark.Active
            else -> null
        }
}

/** The gateway's own bot, the one the others stand round. */
internal val Bot.isHermes: Boolean get() = isDefault || name == Bot.DEFAULT

/** What [now]'s bot waits for or is at, in words; null while it rests. */
@Composable
internal fun botState(now: BotNow): String? {
    // Whom its running turn is for: the user, another bot or a routine (chatnav4/ChatNav4RunFor.kt).
    val run = rememberBotRun(now.bot.name, active = now.thinking)
    return when {
        // Held up on the user beats everything: nothing moves until they answer.
        now.waiting != null -> stringResource(waitingWord(now.waiting))
        now.trouble != null -> now.trouble.problem.hint
        now.failingRoutine != null -> stringResource(Res.string.bots_routine_failed, now.failingRoutine.displayName)
        now.thinking -> run?.let { botRunLine(it) } ?: stringResource(Res.string.bots_thinking)
        now.working -> stringResource(Res.string.bots_working)
        else -> null
    }
}

/** The colour of [botState]'s words beside this mark. */
@Composable
internal fun FaceMark?.ink(rest: Color = Theme[colors][textTertiary]): Color = when (this) {
    FaceMark.Attention -> Theme[colors][eclipse]
    FaceMark.Active -> Theme[colors][earthshine]
    null -> rest
}

/** How many bots wait for the user, work and rest. */
internal data class BotTally(val waiting: Int, val working: Int, val resting: Int)

internal fun botTally(marks: List<FaceMark?>): BotTally = BotTally(
    waiting = marks.count { it == FaceMark.Attention },
    working = marks.count { it == FaceMark.Active },
    resting = marks.count { it == null },
)

/** "One working, three resting": the page's quiet line, without what there is none of. A few bots are counted in words. */
@Composable
internal fun BotTally.words(): String {
    val numbers = stringArrayResource(Res.array.moon_people_numbers)
    val parts = listOf(
        Res.plurals.moon_people_waiting to waiting,
        Res.plurals.moon_people_working to working,
        Res.plurals.moon_people_resting to resting,
    ).filter { (_, count) -> count > 0 }
    return parts
        .map { (words, count) -> pluralStringResource(words, count, numbers.getOrNull(count - 1) ?: count.toString()) }
        .joinToString(", ")
        .replaceFirstChar { it.uppercaseChar() }
}

/** Whether a bot's face is a photograph from the sky, a world or the Moon, which an edge may cut. A picture or a face with eyes is shown whole. */
@Composable
internal fun wearsWorld(bot: Bot, picture: ByteArray?): Boolean =
    picture == null && !bot.meta.custom && !LocalAppSettings.current.appearance3.blobFaces

/** A bot's face. Hermes is the Moon, as he is everywhere in the app, until he is given a picture or a look of his own. */
@Composable
internal fun BotFace(bot: Bot, picture: ByteArray?, size: Dp, modifier: Modifier = Modifier) {
    if (bot.isHermes && wearsWorld(bot, picture)) RealMoon(size, modifier) else BotAvatar(bot, picture, modifier, size)
}

/** [BotFace] where it is the one large thing on a page or a sheet: a picture is read at more than a row's few pixels. */
@Composable
internal fun LargeBotFace(bot: Bot, picture: ByteArray?, size: Dp, modifier: Modifier = Modifier) {
    val bitmap = picture?.let { rememberImageBitmap(it, maxEdge = LARGE_FACE_EDGE) }
    if (bitmap != null) DecodedBotAvatar(bot, bitmap, modifier, size) else BotFace(bot, picture = null, size, modifier)
}

/**
 * A round [face] of any [size] with its bot's state on its lower rim and, when it has news, a full moon on its upper one.
 * [ground] is the colour it stands on, which keeps both apart from the face.
 */
@Composable
internal fun RimmedFace(now: BotNow, size: Dp, ground: Color, modifier: Modifier = Modifier, unread: Boolean = false, face: @Composable () -> Unit) {
    Box(modifier.size(size)) {
        face()
        // MarkedFace hangs its mark in the corner of a row's face; on a larger one the rim is further in.
        val toRim = size * RIM
        MarkedFace(
            now.mark,
            ground,
            Modifier.matchParentSize().padding((toRim - 7.dp).coerceAtLeast(0.dp)),
            description = stringResource(Res.string.bots_needs_attention).takeIf { now.mark == FaceMark.Attention },
        ) {}
        if (unread) Box(
            Modifier.align(Alignment.TopEnd).offset(x = NEWS / 2 - toRim, y = toRim - NEWS / 2).size(NEWS).background(ground, CircleShape),
            contentAlignment = Alignment.Center,
        ) { UnreadDot(stringResource(Res.string.bots_unread)) }
    }
}

/** From the corner of a circle's square to its rim, as a part of its width. */
private const val RIM = 0.1464f

/** The ring round a face's news. */
private val NEWS = 15.dp

private const val LARGE_FACE_EDGE = 640
