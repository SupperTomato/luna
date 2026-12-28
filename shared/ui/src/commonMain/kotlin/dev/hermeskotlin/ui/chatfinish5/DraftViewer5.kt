package dev.hermeskotlin.ui.chatfinish5

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.PenLine
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.core.chat.AttachmentKind
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.chat.ReplyMedia
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.ui.chat.ImageViewer
import dev.hermeskotlin.ui.chat.LocalMediaLoader
import dev.hermeskotlin.ui.chat.ReplyImageGalleryState
import dev.hermeskotlin.ui.chat.ViewerDraftActions
import dev.hermeskotlin.ui.chat.ViewerGallery
import dev.hermeskotlin.ui.chat.ViewerImage
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The composer's photos before they're sent (chatfinish5): a tap on one opens Luna's own image viewer
 * (chat/MediaViews.kt ImageViewer) over all the draft's photos, with pinch zoom and a swipe or the strip between
 * them, and Mark up (the round-3 editor, files/FilesMarkup.kt), Remove and Close. Videos and other files keep their
 * own tap. The bytes are the draft's own: nothing is fetched.
 */
internal const val CHATFINISH5_DRAFT_SOURCE = "luna-draft:"

/** The draft's photos the viewer can show: pictures held in memory (a streamed file isn't one). */
internal fun chatFinish5DraftPhotos(attachments: List<OutgoingAttachment>): List<OutgoingAttachment> =
    attachments.filter { it.kind == AttachmentKind.Image && it.source == null && it.bytes.isNotEmpty() }

/** [photos] as the viewer's gallery, each under its attachment id. */
internal fun chatFinish5DraftMedia(photos: List<OutgoingAttachment>): List<ReplyMedia> =
    photos.map { ReplyMedia(CHATFINISH5_DRAFT_SOURCE + it.id, it.name, isImage = true) }

/** The photo shown once [removed] leaves [ids]: the next one, else the one before; null when none is left. */
internal fun chatFinish5AfterRemove(ids: List<String>, removed: String): String? {
    val at = ids.indexOf(removed)
    if (at < 0) return ids.firstOrNull()
    val rest = ids.filterIndexed { i, _ -> i != at }
    return rest.getOrNull(at) ?: rest.getOrNull(at - 1)
}

/**
 * The draft viewer: returns what a tap on a draft tile does, and draws the viewer while it's open. [onRemove] takes a
 * photo out of the draft; [markUp] opens the editor on one.
 */
@Composable
fun rememberChatFinish5DraftViewer(
    attachments: List<OutgoingAttachment>,
    onRemove: (String) -> Unit,
    markUp: (OutgoingAttachment) -> Unit,
): (OutgoingAttachment) -> Unit {
    val photos = remember(attachments) { chatFinish5DraftPhotos(attachments) }
    val latest by rememberUpdatedState(photos)
    val remove by rememberUpdatedState(onRemove)
    val edit by rememberUpdatedState(markUp)
    // Each opening is its own viewer (ImageViewer is keyed on its request).
    var session by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf(false) }
    val state = remember { ReplyImageGalleryState() }
    if (open) {
        LaunchedEffect(photos.isEmpty()) { if (photos.isEmpty()) open = false }
        if (photos.isNotEmpty()) {
            val media = remember(photos) { chatFinish5DraftMedia(photos) }
            val gallery = remember(session) { ViewerGallery(media, state) }
            SideEffect { if (gallery.images != media) gallery.updateImages(media) }
            val request = remember(session) {
                val first = gallery.selected
                ViewerImage(
                    first.name,
                    source = first.source,
                    gallery = gallery,
                    draft = ViewerDraftActions(
                        markUp = { source ->
                            latest.firstOrNull { CHATFINISH5_DRAFT_SOURCE + it.id == source }?.let { photo ->
                                open = false
                                edit(photo)
                            }
                        },
                        remove = { source ->
                            val id = source.removePrefix(CHATFINISH5_DRAFT_SOURCE)
                            chatFinish5AfterRemove(latest.map { it.id }, id)?.let { state.chosenSource = CHATFINISH5_DRAFT_SOURCE + it }
                            remove(id)
                        },
                    ),
                )
            }
            val outer = LocalMediaLoader.current
            val load: suspend (String) -> ByteArray? = remember(outer) {
                { source ->
                    if (source.startsWith(CHATFINISH5_DRAFT_SOURCE)) latest.firstOrNull { CHATFINISH5_DRAFT_SOURCE + it.id == source }?.bytes
                    else outer(source)
                }
            }
            CompositionLocalProvider(LocalMediaLoader provides load) {
                ImageViewer(request, onDismiss = { open = false })
            }
        }
    }
    return remember {
        { tapped: OutgoingAttachment ->
            if (latest.any { it.id == tapped.id }) {
                state.chosenSource = CHATFINISH5_DRAFT_SOURCE + tapped.id
                session++
                open = true
            }
        }
    }
}

/** The viewer's keys for a draft photo, beside its name: Mark up and Remove. */
@Composable
internal fun ChatFinish5DraftButtons(draft: ViewerDraftActions, source: String?) {
    val ink = Theme[colors][text]
    IconButton(Glyphs.PenLine, contentDescription = stringResource(Res.string.cf5_draft_markup), onClick = { source?.let(draft.markUp) }, tint = ink)
    IconButton(Glyphs.Trash2, contentDescription = stringResource(Res.string.cf5_draft_remove), onClick = { source?.let(draft.remove) }, tint = ink)
}
