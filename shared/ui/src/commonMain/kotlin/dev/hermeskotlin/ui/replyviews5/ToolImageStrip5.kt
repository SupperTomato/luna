package dev.hermeskotlin.ui.replyviews5

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.replyviews5.ToolImageRef5
import dev.hermeskotlin.core.replyviews5.ToolImages5
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.LocalMediaLoader
import dev.hermeskotlin.ui.chat.LocalOpenImage
import dev.hermeskotlin.ui.chat.ViewerImage
import dev.hermeskotlin.ui.chat.decodeImageBitmap
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

private val ThumbSize = 56.dp
private const val THUMB_EDGE = 256

/**
 * The pictures a tool call is looking at or made, as a row of thumbnails on its row (ToolImages5: its arguments while
 * it runs, its result once done; up to four). A gateway path loads through the chat's media loader (the gateway's file
 * API) and simply isn't shown when the gateway can't serve it. A web picture loads only with link previews on, or on a
 * tap of its tile (which says where from), since fetching it tells that server the device's address. A tap on a
 * thumbnail opens Luna's picture viewer.
 */
@Composable
internal fun ToolImageStrip5(tool: ToolActivity, modifier: Modifier = Modifier) {
    val settings = LocalAppSettings.current
    if (!settings.replyViews5.toolPictures) return
    val refs = remember(tool.name, tool.input, tool.output, tool.failed, tool.generatedImage) { ToolImages5.of(tool) }
    ToolImageRow5(refs, modifier.padding(top = 6.dp))
}

/** The pictures of a folded run of calls, under its one line, so they show without opening it. Up to [max]. */
@Composable
internal fun ToolRunGallery5(tools: List<ToolActivity>, max: Int = 6, modifier: Modifier = Modifier) {
    val settings = LocalAppSettings.current
    if (!settings.replyViews5.toolPictures) return
    val refs = remember(tools) { tools.filterNot { it.running }.flatMap { ToolImages5.of(it) }.distinctBy { it.source }.take(max) }
    ToolImageRow5(refs, modifier.padding(start = 8.dp, top = 8.dp))
}

@Composable
internal fun ToolImageRow5(refs: List<ToolImageRef5>, modifier: Modifier = Modifier, size: Dp = ThumbSize) {
    if (refs.isEmpty()) return
    val previews = LocalAppSettings.current.showLinkPreviews
    // Web pictures the user tapped to load, for as long as the row is shown.
    var allowed by remember(refs) { mutableStateOf(emptySet<String>()) }
    // Gateway pictures that couldn't be had: their tiles go, rather than leave a hole.
    var gone by remember(refs) { mutableStateOf(emptySet<String>()) }
    val shown = refs.filterNot { it.source in gone }
    if (shown.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
    val frame = Modifier.size(size).clip(shape).border(1.dp, Theme[colors][stroke], shape).background(Theme[colors][well], shape)
    val picture = bitmap
    when {
        picture != null -> {
            val label = stringResource(Res.string.rv5_picture_open, ref.name)
            Image(
                picture, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = frame.handCursor()
                    .clickable(role = Role.Image) { open(ViewerImage(ref.name, source = ref.source, bytes = bytes)) }
                    .semantics { contentDescription = label },
            )
        }
        !canLoad -> {
            // Where it would come from, and a tap to fetch it.
            val label = stringResource(Res.string.rv5_picture_web, ref.host)
            // Wider than a thumbnail, so the site it would come from can be read before the tap.
            Column(
                Modifier.height(size).widthIn(min = size * 1.6f, max = 200.dp).clip(shape).border(1.dp, Theme[colors][stroke], shape).background(Theme[colors][well], shape)
                    .handCursor().clickable(role = Role.Button, onClick = onAllow).semantics { contentDescription = label }.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                UnstyledIcon(Lucide.Globe, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(16.dp))
                Text(
                    ref.host, style = Theme[typography][caption], color = Theme[colors][textSecondary],
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
            }
        }
        failed -> Unit
        else -> Box(frame, contentAlignment = Alignment.Center) { Spinner(Modifier.size(14.dp)) }
    }
}
