package dev.hermeskotlin.wear

import android.content.Context
import androidx.annotation.OptIn
import androidx.annotation.PluralsRes
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.expression.ProtoLayoutExperimental
import androidx.wear.tiles.TileService
import dev.hermeskotlin.wearlink.ChatList
import dev.hermeskotlin.wearlink.WatchQuickPrompt
import dev.hermeskotlin.wearlink.WatchRing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/*
 * Luna's tile: a moon, one line and one key. The moon is tonight's, or in eclipse while something waits for the user. The
 * line says what waits, and how many chats were active today; with nothing to count it is the last reply's first words. The
 * key, lit like the one at the foot of every page of the app, starts a call. Everything counted is only what the watch
 * really knows: chats with activity today in the last list the phone sent, and the approvals and questions ringing now.
 */

/** What the tile counts: chats active today, and the approvals and questions Hermes is ringing about now. */
internal data class LunaTileCounts(val chatsToday: Int = 0, val approvals: Int = 0, val questions: Int = 0) {
    /** Something waits for the user: the line is in copper, and the moon in eclipse. */
    val waits: Boolean get() = approvals > 0 || questions > 0
}

/** One thing the tile counts: how many, the plural that says it beside another, and the one that says it [alone]. */
internal data class LunaTileCount(val count: Int, @PluralsRes val label: Int, @PluralsRes val alone: Int = label)

/** The things [counts] has to say, two at most (a line's length): what waits for the user first, then the chats. */
internal fun lunaTileCounts(counts: LunaTileCounts): List<LunaTileCount> = listOfNotNull(
    LunaTileCount(counts.approvals, R.plurals.luna_wear_tile_approvals).takeIf { counts.approvals > 0 },
    LunaTileCount(counts.questions, R.plurals.luna_wear_tile_questions).takeIf { counts.questions > 0 },
    LunaTileCount(counts.chatsToday, R.plurals.luna_wear_tile_chats, alone = R.plurals.luna_wear_tile_chats_today).takeIf { counts.chatsToday > 0 },
).take(2)

/** [counts] as the tile's line, null when there is nothing to count. */
internal fun lunaTileCountLine(context: Context, counts: LunaTileCounts): String? {
    val things = lunaTileCounts(counts)
    val words = things.map { context.resources.getQuantityString(if (things.size == 1) it.alone else it.label, it.count, it.count) }
    return when (words.size) {
        0 -> null
        1 -> words[0]
        else -> context.getString(R.string.moon_watch_facts, words[0], words[1])
    }
}

/** How many of [list]'s chats had activity on [today] (in [zone]); bots aren't chats. */
internal fun chatsActiveOn(list: ChatList, today: LocalDate, zone: ZoneId): Int = list.chats.count { chat ->
    val at = chat.activityAt ?: return@count false
    Instant.ofEpochMilli((at * 1000).toLong()).atZone(zone).toLocalDate() == today
}

/** The approvals and questions (an agent wanting to talk counts as one) ringing in [ringing]. */
internal fun ringCounts(ringing: Collection<WatchRing>): Pair<Int, Int> =
    ringing.count { it.approval && !it.agent } to ringing.count { !it.approval || it.agent }

/**
 * The count of today's chats, kept on the watch so the tile can show it between the phone's lists. Stored with its
 * day: tomorrow it counts for nothing until a new list comes.
 */
internal class LunaTileNotes(context: Context) {
    private val prefs = context.getSharedPreferences("luna_tile", Context.MODE_PRIVATE)

    /** Today's count, or 0 when the last one was noted another day. */
    fun chatsToday(today: LocalDate = LocalDate.now()): Int =
        if (prefs.getString(DAY, null) == today.toString()) prefs.getInt(CHATS, 0) else 0

    /** Notes [count] for [today]; true when that changes what the tile shows. */
    fun noteChats(count: Int, today: LocalDate = LocalDate.now()): Boolean {
        if (chatsToday(today) == count && prefs.getString(DAY, null) == today.toString()) return false
        prefs.edit {
            putString(DAY, today.toString())
            putInt(CHATS, count)
        }
        return true
    }

    private companion object {
        const val DAY = "chats_day"
        const val CHATS = "chats_today"
    }
}

/** Asks the system to draw the tile again. */
internal fun requestLunaTile(context: Context) {
    runCatching { TileService.getUpdater(context).requestUpdate(AskTileService::class.java) }
}

/** Keeps the tile's counts current: a new chat list notes today's chats; a ring starting or ending redraws it. */
internal fun followForLunaTile(context: Context, chats: StateFlow<ChatList?>, ringing: StateFlow<Map<String, WatchRing>>, scope: CoroutineScope) {
    val notes = LunaTileNotes(context)
    scope.launch {
        chats.filterNotNull().collect { list ->
            if (list.error == null && notes.noteChats(chatsActiveOn(list, LocalDate.now(), ZoneId.systemDefault()))) requestLunaTile(context)
        }
    }
    scope.launch {
        ringing.map { ringCounts(it.values) }.distinctUntilChanged().drop(1).collect { requestLunaTile(context) }
    }
}

/** What the tile is drawn with: its counts, the last reply (shown when there's nothing to count), the key's colours and the moon. */
internal class LunaTileModel(
    val counts: LunaTileCounts,
    val lastReply: String?,
    /** The lit key's colour and the ink on it: moonlight, or the accent the phone sent. */
    val fill: Int = TILE_LIGHT,
    val onFill: Int = TILE_ON_LIGHT,
    /** Which of the [MoonPictures] is tonight's. */
    val moon: Int = WatchMoonPhase.at(System.currentTimeMillis()).picture,
    /** The quick prompts the phone picked (B1-8); none: the tile without them. */
    val prompts: List<WatchQuickPrompt> = emptyList(),
)

/**
 * The tile's layout for [model]: the moon and its line, which open the app ([open]), over the key that starts a call
 * ([call]). With quick prompts ([promptLaunch], a tap on one) the key itself is the moon, at the top, and up to three of
 * them stand under it and the line as soft keys, or two whose words need two lines. The images are [AskTileService]'s.
 */
internal fun lunaTileLayout(
    context: Context,
    model: LunaTileModel,
    call: ModifiersBuilders.Clickable,
    open: ModifiersBuilders.Clickable,
    promptLaunch: ((WatchQuickPrompt) -> ModifiersBuilders.Clickable)? = null,
): LayoutElementBuilders.LayoutElement {
    val opens = ModifiersBuilders.Modifiers.Builder().setClickable(open).build()
    val column = LayoutElementBuilders.Column.Builder().setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
    val counted = lunaTileCountLine(context, model.counts)
    if (promptLaunch != null && model.prompts.isNotEmpty()) {
        column.addContent(callKey(context, model, call, TILE_KEY_SMALL))
        var row = 0
        if (counted != null) {
            val words = LayoutElementBuilders.Box.Builder().setModifiers(opens)
                .addContent(line(counted, model.counts.waits, TILE_LINE_SMALL, maxLines = 1)).build()
            column.addContent(spacer(2f)).addContent(words)
            row++
        }
        val tall = lunaTilePromptsTall(context, model.prompts.take(lunaTilePromptCount(counted != null, model.prompts.size)), row)
        model.prompts.take(lunaTilePromptCount(counted != null, model.prompts.size, tall)).forEach { prompt ->
            val width = if (!tall) TILE_PROMPT_WIDTHS[row] else if (counted != null) TILE_TALL_ALONE else TILE_TALL_WIDTHS[row]
            column.addContent(spacer(4f)).addContent(lunaTilePromptKey(context, prompt, promptLaunch(prompt), width, tall, TILE_SOFT_KEY, TILE_INK))
            row++
        }
    } else {
        val words = counted ?: model.lastReply ?: context.getString(R.string.wear_start_call)
        val moon = LayoutElementBuilders.Image.Builder()
            .setResourceId(if (model.counts.waits) AskTileService.ECLIPSE else AskTileService.moonId(model.moon))
            .setWidth(dp(TILE_MOON))
            .setHeight(dp(TILE_MOON))
            .build()
        // Two lines: a third would push the key into the round edge.
        val head = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setModifiers(opens)
            .addContent(moon)
            .addContent(spacer(5f))
            .addContent(line(words, model.counts.waits, TILE_LINE, maxLines = 2))
            .build()
        column.addContent(head).addContent(spacer(5f)).addContent(callKey(context, model, call, TILE_KEY))
    }
    return LayoutElementBuilders.Box.Builder()
        .setWidth(expand())
        .setHeight(expand())
        .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
        .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
        .addContent(column.build())
        .build()
}

/**
 * The lit key that starts a call, [size] across with the light round it. In moonlight it is a sphere lit from the upper
 * left, an image; in an accent the phone sent it is a flat disc in that colour in a soft ring.
 */
private fun callKey(context: Context, model: LunaTileModel, call: ModifiersBuilders.Clickable, size: Float): LayoutElementBuilders.LayoutElement {
    val moonlit = model.fill == TILE_LIGHT
    val disc = size * KEY_DISC
    val key = LayoutElementBuilders.Box.Builder()
        .setWidth(dp(disc))
        .setHeight(dp(disc))
        .setModifiers(
            ModifiersBuilders.Modifiers.Builder()
                .setClickable(call)
                .apply { if (!moonlit) setBackground(round(model.fill, disc)) }
                .setSemantics(ModifiersBuilders.Semantics.Builder().setContentDescription(context.getString(R.string.wear_call_hermes)).build())
                .build(),
        )
        .addContent(
            LayoutElementBuilders.Image.Builder()
                .setResourceId(AskTileService.WAVE)
                .setColorFilter(LayoutElementBuilders.ColorFilter.Builder().setTint(argb(model.onFill)).build())
                .setWidth(dp(disc * KEY_SIGN))
                .setHeight(dp(disc * KEY_SIGN))
                .build(),
        )
        .build()
    return LayoutElementBuilders.Box.Builder()
        .setWidth(dp(size))
        .setHeight(dp(size))
        .apply {
            if (moonlit) addContent(LayoutElementBuilders.Image.Builder().setResourceId(AskTileService.KEY).setWidth(dp(size)).setHeight(dp(size)).build())
            else setModifiers(ModifiersBuilders.Modifiers.Builder().setBackground(round(softRing(model.fill), size)).build())
        }
        .addContent(key)
        .build()
}

private fun round(color: Int, size: Float) = ModifiersBuilders.Background.Builder()
    .setColor(argb(color))
    .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(size / 2)).build())
    .build()

/** The tile's line; where something [waits] for the user it is in copper. */
// FONT_WEIGHT_MEDIUM is marked experimental in protolayout; renderers without it draw the normal weight.
@OptIn(markerClass = [ProtoLayoutExperimental::class])
private fun line(words: String, waits: Boolean, size: Float, maxLines: Int) = LayoutElementBuilders.Text.Builder()
    .setText(words)
    .setMaxLines(maxLines)
    .setMultilineAlignment(LayoutElementBuilders.TEXT_ALIGN_CENTER)
    .setOverflow(LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE)
    .setFontStyle(
        LayoutElementBuilders.FontStyle.Builder()
            .setSize(sp(size))
            .setColor(argb(if (waits) TILE_WAITS else TILE_INK))
            .setWeight(LayoutElementBuilders.FONT_WEIGHT_MEDIUM)
            .build(),
    )
    .setModifiers(ModifiersBuilders.Modifiers.Builder().setPadding(ModifiersBuilders.Padding.Builder().setStart(dp(24f)).setEnd(dp(24f)).build()).build())
    .build()

private fun spacer(height: Float) = LayoutElementBuilders.Spacer.Builder().setHeight(dp(height)).build()

/** A launch of [MainActivity], with [call] set when it should start a call. */
internal fun lunaTileLaunch(context: Context, id: String, call: Boolean): ModifiersBuilders.Clickable {
    val activity = ActionBuilders.AndroidActivity.Builder()
        .setPackageName(context.packageName)
        .setClassName(MainActivity::class.java.name)
        .apply { if (call) addKeyToExtraMapping(MainActivity.EXTRA_CALL, ActionBuilders.AndroidBooleanExtra.Builder().setValue(true).build()) }
        .build()
    return ModifiersBuilders.Clickable.Builder()
        .setId(id)
        .setOnClick(ActionBuilders.LaunchAction.Builder().setAndroidActivity(activity).build())
        .build()
}

/** Moonlight and the ink on it, until the phone sends its accent. */
internal val TILE_LIGHT = Moonlight.toArgb()
internal val TILE_ON_LIGHT = OnMoonlight.toArgb()
private val TILE_INK = Ink.toArgb()
private val TILE_WAITS = Eclipse.toArgb()
private val TILE_SOFT_KEY = SoftKey.compositeOver(WatchNight).toArgb()
private const val TILE_MOON = 52f
private const val TILE_KEY = 66f
private const val TILE_KEY_SMALL = 54f
private const val TILE_LINE = 14f
private const val TILE_LINE_SMALL = 13f

/** The key's disc and the sign on it, as shares of the light it stands in and of the disc: those of the image (tile_moon.xml). */
private const val KEY_DISC = 76f / 92f
private const val KEY_SIGN = 0.46f
