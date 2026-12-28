package dev.hermeskotlin.ui.replyviews5

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.replyviews5.ToolImageRef5
import dev.hermeskotlin.core.replyviews5.ToolImages5
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ImageDown
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.LocalMediaLoader
import dev.hermeskotlin.ui.chat.LocalOpenImage
import dev.hermeskotlin.ui.chat.ViewerImage
import dev.hermeskotlin.ui.chat.decodeImageBitmap
import dev.hermeskotlin.ui.replycards.CardMark
import dev.hermeskotlin.ui.replycards.CardMarkGap
import dev.hermeskotlin.ui.replycards.CardQuiet
import dev.hermeskotlin.ui.replycards.cardSoftKey
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

private val ThumbSize = 64.dp
private const val THUMB_EDGE = 256

/** The air between two pictures, beside and under each other. */
private val ThumbGap = 8.dp

/**
 * The pictures a tool call is looking at or made, small and under its row (ToolImages5: its arguments while it runs, its
 * result once done; up to four). A gateway path loads through the chat's media loader (the gateway's file API) and simply
 * isn't shown when the gateway can't serve it. A web picture loads only with link previews on, or on a tap of the key that
 * stands in its place and says where from, since fetching it tells that server the device's address. A tap on a picture
 * opens Luna's picture viewer.
 */
@Composable
internal fun ToolImageStrip5(tool: ToolActivity, modifier: Modifier = Modifier) {
    val settings = LocalAppSettings.current
    if (!settings.replyViews5.toolPictures) return
    val refs = remember(tool.name, tool.input, tool.output, tool.failed, tool.generatedImage) { ToolImages5.of(tool) }
    ToolImageRow5(refs, modifier.padding(top = 8.dp))
}

/** The pictures of a folded run of calls, under its one line, so they show without opening it. Up to [max]. */
@Composable
internal fun ToolRunGallery5(tools: List<ToolActivity>, max: Int = 6, modifier: Modifier = Modifier) {
    val settings = LocalAppSettings.current
    if (!settings.replyViews5.toolPictures) return
    val refs = remember(tools) { tools.filterNot { it.running }.flatMap { ToolImages5.of(it) }.distinctBy { it.source }.take(max) }
    ToolImageRow5(refs, modifier.padding(top = 8.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ToolImageRow5(refs: List<ToolImageRef5>, modifier: Modifier = Modifier, size: Dp = ThumbSize) {
    if (refs.isEmpty()) return
    val previews = LocalAppSettings.current.showLinkPreviews
    // Web pictures the user tapped to load, for as long as the row is shown.
    var allowed by remember(refs) { mutableStateOf(emptySet<String>()) }
    // Gateway pictures that couldn't be had: their places go, rather than leave a hole.
    var gone by remember(refs) { mutableStateOf(emptySet<String>()) }
    val shown = refs.filterNot { it.source in gone }
    if (shown.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(ThumbGap), verticalArrangement = Arrangement.spacedBy(ThumbGap)) {
        shown.forEach { ref ->
            key(ref.source) {
                ToolThumb5(
                    ref, size,
                    canLoad = !ref.web || previews || ref.source in allowed,
                    onAllow = { allowed = allowed + ref.source },
                    onUnavailable = { if (!ref.web) gone = gone + ref.source },
                )
            }
        }
    }
}

@Composable
private fun ToolThumb5(ref: ToolImageRef5, size: Dp, canLoad: Boolean, onAllow: () -> Unit, onUnavailable: () -> Unit) {
    val load = LocalMediaLoader.current
    val open = LocalOpenImage.current
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    var bytes by remember(ref.source) { mutableStateOf<ByteArray?>(null) }
    var bitmap by remember(ref.source) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(ref.source) { mutableStateOf(false) }
    LaunchedEffect(ref.source, canLoad) {
        if (!canLoad || bitmap != null) return@LaunchedEffect
        val loaded = try {
            load(ref.source)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val decoded = loaded?.let { b -> withContext(Dispatchers.Default) { runCatching { decodeImageBitmap(b, THUMB_EDGE) }.getOrNull() } }
        if (decoded == null) {
            failed = true
            onUnavailable()
        } else {
            bytes = loaded
            bitmap = decoded
        }
    }
    val picture = bitmap
    when {
        picture != null -> {
            val label = stringResource(Res.string.rv5_picture_open, ref.name)
            Image(
                picture, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(shape).background(Theme[colors][well]).handCursor()
                    .clickable(role = Role.Image) { open(ViewerImage(ref.name, source = ref.source, bytes = bytes)) }
                    .semantics { contentDescription = label },
            )
        }
        !canLoad -> WebPictureKey5(ref.host, size, onAllow)
        failed -> Unit
        else -> {
            val loading = LocalDesignWords.current.loading
            Skeleton(Modifier.semantics { contentDescription = loading }.size(size), shape)
        }
    }
}

/** In the place of a web picture that isn't loaded: the key that fetches it, which says where it would come from. */
@Composable
private fun WebPictureKey5(host: String, height: Dp, onAllow: () -> Unit) {
    val label = stringResource(Res.string.rv5_picture_web, host)
    Row(
        Modifier
            .widthIn(max = 260.dp)
            .heightIn(min = height)
            .cardSoftKey(RoundedCornerShape(Theme[radii][radiusSmall]), onClick = onAllow)
            .semantics { contentDescription = label }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(CardMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CardMark(Glyphs.ImageDown)
        CardQuiet(label, Modifier.weight(1f, fill = false), color = Theme[colors][text], lines = 3)
    }
}
