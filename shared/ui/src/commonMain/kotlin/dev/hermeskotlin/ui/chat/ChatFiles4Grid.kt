package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.History
import dev.hermeskotlin.designsystem.icons.RefreshCw
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.SessionDocument
import dev.hermeskotlin.core.files4.ChatFiles4History
import dev.hermeskotlin.core.files4.ChatFiles4Older
import dev.hermeskotlin.core.files4.chatFiles4Key
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.core.media.GatewayFileKind
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.surface
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Thumbnails decoded while the chat's Files page is open, the [capacity] most recently used kept: scrolling back reuses
 * them; closing the page drops them all.
 */
internal class ChatFiles4Thumbnails(private val capacity: Int = 40) {
    private val bitmaps = LinkedHashMap<String, ImageBitmap>()

    operator fun get(key: String): ImageBitmap? = bitmaps.remove(key)?.also { bitmaps[key] = it }

    operator fun set(key: String, bitmap: ImageBitmap) {
        bitmaps.remove(key)
        bitmaps[key] = bitmap
        while (bitmaps.size > capacity) bitmaps.remove(bitmaps.keys.first())
    }

    val size: Int get() = bitmaps.size
}

/**
 * The chat's files with its pictures to be seen: those of each group are one mosaic as wide as the page's panes, over the
 * group's other files as rows. A picture is fetched only once its row is on screen, and kept in [thumbnails]. [footer] goes
 * after the last row.
 */
@Composable
internal fun ChatFiles4Grid(
    documents: List<SessionDocument>,
    thumbnails: ChatFiles4Thumbnails,
    loadThumbnail: suspend (GatewayFile) -> ImageBitmap?,
    onOpen: (GatewayFile) -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {},
) {
    BoxWithConstraints(modifier) {
        val room = maxWidth - PageCardSide * 2
        val across = (room / PICTURE_ROOM).toInt().coerceAtLeast(2)
        DocumentList(
            documents, onOpen, Modifier.fillMaxSize(),
            mosaic = { group, pictures ->
                val sizes = mosaicRows(pictures.size, across)
                var from = 0
                sizes.forEachIndexed { at, size ->
                    val row = pictures.subList(from, from + size)
                    from += size
                    item(key = "m:$group:" + chatFiles4Key(row.first()), contentType = "pictures") {
                        MosaicRow(row, room, across, first = at == 0, last = at == sizes.lastIndex, thumbnails, loadThumbnail, onOpen)
                    }
                }
            },
            footer = footer,
        )
    }
}

/** What a picture of the mosaic takes at the least before another joins it in the row. */
private val PICTURE_ROOM = 170.dp

/**
 * How many pictures stand in each row of a mosaic of [count]: [across], then one more, by turns, so that they never line up
 * into a table. The last row is never one picture by itself: it takes a second from a longer row before it, or joins it.
 */
internal fun mosaicRows(count: Int, across: Int): List<Int> {
    val rows = mutableListOf<Int>()
    var left = count
    while (left > 0) {
        val row = minOf(left, if (rows.size % 2 == 0) across else across + 1)
        rows += row
        left -= row
    }
    if (rows.size > 1 && rows.last() == 1) {
        rows.removeAt(rows.lastIndex)
        if (rows.last() > across) {
            rows[rows.lastIndex] = across
            rows += 2
        } else {
            rows[rows.lastIndex] = across + 1
        }
    }
    return rows
}

/**
 * One row of the mosaic in [room], which holds [across] to a row and more. Its height comes from their number alone, so that
 * nothing under it moves while they arrive, and their widths from their shapes once all of them are in, so that they move
 * sideways once at the most. The first row and the last have the block's round corners.
 */
@Composable
private fun MosaicRow(
    pictures: List<SessionDocument>,
    room: Dp,
    across: Int,
    first: Boolean,
    last: Boolean,
    thumbnails: ChatFiles4Thumbnails,
    loadThumbnail: suspend (GatewayFile) -> ImageBitmap?,
    onOpen: (GatewayFile) -> Unit,
) {
    val seen = pictures.map { document -> key(chatFiles4Key(document)) { rememberThumbnail(document, thumbnails, loadThumbnail) } }
    val known = seen.all { it != null }
    val shapes = seen.map { if (known) it?.bitmap.shape() else UNSEEN_SHAPE }
    val abreast = maxOf(pictures.size, across)
    val height = if (pictures.size == 1) minOf(room / 1.6f, ALONE_MOST) else (room - GalleryGap * (abreast - 1)) / abreast / 1.1f
    // A row that isn't full keeps its pictures' own widths rather than draw them out.
    val drawnOut = pictures.size >= across || height * shapes.sum() + GalleryGap * (pictures.size - 1) > room
    val round = Theme[radii][radiusLarge]
    val top = if (first) round else 0.dp
    val bottom = if (last) round else 0.dp
    Row(
        Modifier
            .padding(start = PageCardSide, end = PageCardSide, top = if (first) 6.dp else GalleryGap, bottom = if (last) 8.dp else 0.dp)
            .then(if (drawnOut) Modifier.fillMaxWidth() else Modifier)
            .height(height)
            .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)),
        horizontalArrangement = Arrangement.spacedBy(GalleryGap),
    ) {
        pictures.forEachIndexed { at, document ->
            key(chatFiles4Key(document)) {
                MosaicPicture(document, seen[at], onOpen, Modifier.fillMaxHeight().then(if (drawnOut) Modifier.weight(shapes[at]) else Modifier.width(height * shapes[at])))
            }
        }
    }
}

/** How tall a chat's only picture gets on a wide window. */
private val ALONE_MOST = 240.dp

/** The shape a picture has in the mosaic: its own, as far as its neighbours keep the room a finger needs. */
private fun ImageBitmap?.shape(): Float = if (this == null) UNSEEN_SHAPE else (width.toFloat() / height).coerceIn(0.8f, 1.7f)

/** One picture of the mosaic, which fills the place it's given. One that can't be seen is its kind's mark over its name. */
@Composable
private fun MosaicPicture(document: SessionDocument, seen: Thumbnail?, onOpen: (GatewayFile) -> Unit, modifier: Modifier) {
    val file = document.file
    Box(
        modifier
            .background(Theme[colors][surface])
            .handCursor(file != null)
            .clickable(enabled = file != null, role = Role.Button) { file?.let(onOpen) }
            .semantics { contentDescription = document.name },
        contentAlignment = Alignment.Center,
    ) {
        val picture = seen?.bitmap
        if (picture != null) {
            Image(picture, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (seen != null) {
            Column(
                Modifier.padding(horizontal = 8.dp).clearAndSetSemantics {},
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TintedIcon(kindIcon(GatewayFileKind.Image), kindTint(GatewayFileKind.Image), size = TintedIconSize.Medium)
                Text(document.name, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            }
        }
    }
}

/** What came of reading a picture: its [bitmap], or none to be had. */
private class Thumbnail(val bitmap: ImageBitmap?)

/** The thumbnail of [document], one of [thumbnails] or read with [load]; null while it is on its way. */
@Composable
private fun rememberThumbnail(document: SessionDocument, thumbnails: ChatFiles4Thumbnails, load: suspend (GatewayFile) -> ImageBitmap?): Thumbnail? {
    val kept = remember { thumbnails[chatFiles4Key(document)]?.let { Thumbnail(it) } }
    val thumbnail by produceState<Thumbnail?>(kept) {
        if (value != null) return@produceState
        val read = try {
            document.file?.let { load(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (read != null) thumbnails[chatFiles4Key(document)] = read
        value = Thumbnail(read)
    }
    return thumbnail
}

/**
 * Under the chat's files: Look further back while the gateway may hold older ones, what went wrong when a read failed
 * (with Retry), or that the start of the chat was reached. Nothing shows when the chat isn't stored yet ([older] and
 * [available] say so).
 */
@Composable
internal fun ChatFiles4Footer(available: Boolean, older: ChatFiles4Older?, loading: Boolean, onMore: () -> Unit) {
    if (!available) return
    Column(
        Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            older?.failed == true && !loading -> {
                Text(stringResource(Res.string.files4_older_failed), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                Button(stringResource(Res.string.chat_retry), onClick = onMore, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
            }
            older != null && !older.hasOlder ->
                Text(stringResource(Res.string.files4_older_all), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            else -> Button(
                stringResource(Res.string.files4_older_more),
                onClick = onMore,
                variant = ButtonVariant.Secondary,
                leadingIcon = Glyphs.History,
                loading = loading,
                enabled = !loading,
            )
        }
    }
}

/** The chat's older files as the Files page reads them, a tap at a time ([more]); [found] is null until the first tap. */
@Stable
internal class ChatFiles4OlderState(private val history: ChatFiles4History, private val scope: CoroutineScope) {
    var found by mutableStateOf<ChatFiles4Older?>(null)
        private set
    var loading by mutableStateOf(false)
        private set

    /** Reads further back, past the files already on screen ([live]); one read at a time. */
    fun more(live: List<SessionDocument>) {
        if (loading) return
        loading = true
        scope.launch {
            try {
                found = history.loadMore(live.mapTo(HashSet()) { chatFiles4Key(it) })
            } finally {
                loading = false
            }
        }
    }
}

/**
 * The older-files reader for the stored chat [sessionId], through the profile's messages route; null when the chat
 * isn't stored yet or the app has no gateway client (previews, tests).
 */
@Composable
internal fun rememberChatFiles4Older(gateway: GatewayUrl, profile: String?, sessionId: String?, cwd: String?): ChatFiles4OlderState? {
    val scope = rememberCoroutineScope()
    val sessions = remember { KoinPlatform.getKoinOrNull()?.getOrNull<SessionsApi>() }
    return remember(gateway, profile, sessionId, cwd, sessions) {
        if (sessionId == null || sessions == null) return@remember null
        val history = ChatFiles4History(cwd) { offset, limit ->
            (sessions.messages(gateway, sessionId, limit = limit, profile = profile, offset = offset, inlineImages = false) as? ApiResult.Success)?.value?.messages
        }
        ChatFiles4OlderState(history, scope)
    }
}

/** A thumbnail from a bounded download (MediaApi's size cap), decoded off the main thread; null when it isn't a picture that reads. */
internal suspend fun chatFiles4Thumbnail(read: ApiResult<ByteArray>): ImageBitmap? {
    val bytes = (read as? ApiResult.Success)?.value ?: return null
    return withContext(Dispatchers.Default) { runCatching { decodeImageBitmap(bytes, CHAT_FILES4_THUMB_EDGE) }.getOrNull() }
}

/** Sharp at the size the mosaic shows a picture on a phone. */
private const val CHAT_FILES4_THUMB_EDGE = 512
