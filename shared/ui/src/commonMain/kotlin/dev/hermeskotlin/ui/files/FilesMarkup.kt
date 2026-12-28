package dev.hermeskotlin.ui.files

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Undo2
import dev.hermeskotlin.designsystem.icons.X
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.ChatActions
import dev.hermeskotlin.ui.chat.ChatViewModel
import dev.hermeskotlin.ui.chat.decodeImageBitmap
import dev.hermeskotlin.ui.chat.viewerGround
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** The five pen colours: red, yellow, green, blue, white. */
val FILES_MARK_COLORS = listOf(Color(0xFFFF3B30), Color(0xFFFFCC00), Color(0xFF34C759), Color(0xFF0A84FF), Color.White)

/**
 * One freehand line on a picture: its [points] as fractions of the picture's width and height (0..1, so they don't
 * depend on how large it shows), its colour, and its [width] as a fraction of the picture's longer edge.
 */
data class FilesStroke(val color: Color, val width: Float, val points: List<Offset>)

/** Pen width as a fraction of the picture's longer edge. */
const val FILES_PEN_WIDTH = 0.008f

/** Where a picture of [image] size sits fitted (centred, whole) in [box]. */
fun filesFittedRect(image: Size, box: Size): Rect {
    if (image.width <= 0f || image.height <= 0f || box.width <= 0f || box.height <= 0f) return Rect.Zero
    val scale = min(box.width / image.width, box.height / image.height)
    val w = image.width * scale
    val h = image.height * scale
    val left = (box.width - w) / 2
    val top = (box.height - h) / 2
    return Rect(left, top, left + w, top + h)
}

/** [at] in [rect] as fractions of its size, kept on the picture. */
fun filesToPicture(at: Offset, rect: Rect): Offset = Offset(
    ((at.x - rect.left) / rect.width).coerceIn(0f, 1f),
    ((at.y - rect.top) / rect.height).coerceIn(0f, 1f),
)

/** [strokes] drawn into [path]-ready points over a [width]×[height] area. */
private fun FilesStroke.path(width: Float, height: Float): Path = Path().apply {
    points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x * width, p.y * height) else lineTo(p.x * width, p.y * height) }
    // A dot: a line of no length draws nothing with a round cap on every platform, so it gets a tiny one.
    if (points.size == 1) lineTo(points[0].x * width + 0.5f, points[0].y * height)
}

/** [image] with [strokes] drawn into it, as a new picture of the same size. */
fun filesFlatten(image: ImageBitmap, strokes: List<FilesStroke>): ImageBitmap {
    val out = ImageBitmap(image.width, image.height)
    val canvas = androidx.compose.ui.graphics.Canvas(out)
    canvas.drawImage(image, Offset.Zero, Paint())
    val edge = max(image.width, image.height).toFloat()
    strokes.forEach { stroke ->
        val paint = Paint().apply {
            color = stroke.color
            style = PaintingStyle.Stroke
            strokeWidth = stroke.width * edge
            strokeCap = StrokeCap.Round
            strokeJoin = StrokeJoin.Round
            isAntiAlias = true
        }
        canvas.drawPath(stroke.path(image.width.toFloat(), image.height.toFloat()), paint)
    }
    return out
}

/** [image] as a JPEG of [quality] (0-100). */
internal expect fun filesEncodeJpeg(image: ImageBitmap, quality: Int): ByteArray

/** A picture in the composer's tray, tapped to look at it full size (chatfinish5) and draw on it from there. */
@Composable
internal fun filesMarkupTap(name: String, onTap: () -> Unit): Modifier {
    val label = stringResource(Res.string.cf5_draft_open, name)
    return Modifier.handCursor().clickable(onClickLabel = label, onClick = onTap)
}

/** [image] as a PNG. */
internal expect fun filesEncodePng(image: ImageBitmap): ByteArray

/**
 * Taps on a picture in the composer's tray open the markup editor; what's drawn replaces the picture there, flattened
 * into it, so the agent sees what was circled. Returns the opener for the tray, drawing the editor itself.
 */
@Composable
internal fun rememberFilesMarkup(actions: ChatActions): (OutgoingAttachment) -> Unit {
    var editing by remember { mutableStateOf<OutgoingAttachment?>(null) }
    editing?.let { picture ->
        FilesMarkupEditor(
            picture,
            onDismiss = { editing = null },
            onDone = { marked ->
                editing = null
                (actions as? ChatViewModel)?.let { vm ->
                    vm.removeAttachment(picture.id)
                    vm.addAttachments(listOf(marked))
                }
            },
        )
    }
    return remember { { a: OutgoingAttachment -> if (a.mimeType.startsWith("image/") && a.source == null && a.bytes.isNotEmpty()) editing = a } }
}

/**
 * Freehand drawing in [FILES_MARK_COLORS] over [picture], with Undo; Done hands back the flattened picture. The inks and the
 * keys stand under the picture rather than over it, as it is drawn on right up to its edges.
 */
@Composable
internal fun FilesMarkupEditor(picture: OutgoingAttachment, onDismiss: () -> Unit, onDone: (OutgoingAttachment) -> Unit) {
    var unreadable by remember(picture.id) { mutableStateOf(false) }
    val image by produceState<ImageBitmap?>(null, picture.id) {
        value = withContext(Dispatchers.Default) { decodeImageBitmap(picture.bytes, FILES_MARK_EDGE) }
        unreadable = value == null
    }
    val strokes = remember(picture.id) { mutableStateListOf<FilesStroke>() }
    var current by remember { mutableStateOf<FilesStroke?>(null) }
    var color by remember { mutableStateOf(FILES_MARK_COLORS[0]) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Dialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) {
        PlatformBackHandler(enabled = true, onBack = onDismiss)
        Column(Modifier.fillMaxSize().background(viewerGround()).windowInsetsPadding(WindowInsets.safeDrawing)) {
            Box(
                Modifier.weight(1f).fillMaxWidth().onSizeChanged { box = it },
                contentAlignment = Alignment.Center,
            ) {
                val shown = image
                if (shown == null) {
                    if (unreadable) Text(stringResource(Res.string.chat_picture_show_failed), style = Theme[typography][body], color = Theme[colors][textSecondary], modifier = Modifier.padding(PageGutter))
                } else {
                    val rect = filesFittedRect(Size(shown.width.toFloat(), shown.height.toFloat()), Size(box.width.toFloat(), box.height.toFloat()))
                    Image(shown, contentDescription = picture.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    Canvas(
                        Modifier.fillMaxSize()
                            .pointerInput(rect, color) {
                                detectTapGestures { at -> strokes.add(FilesStroke(color, FILES_PEN_WIDTH, listOf(filesToPicture(at, rect)))) }
                            }
                            .pointerInput(rect, color) {
                                detectDragGestures(
                                    onDragStart = { at -> current = FilesStroke(color, FILES_PEN_WIDTH, listOf(filesToPicture(at, rect))) },
                                    onDragEnd = {
                                        current?.let { strokes.add(it) }
                                        current = null
                                    },
                                    onDragCancel = { current = null },
                                ) { change, _ ->
                                    current = current?.let { it.copy(points = it.points + filesToPicture(change.position, rect)) }
                                }
                            },
                    ) {
                        val edge = max(rect.width, rect.height)
                        (strokes + listOfNotNull(current)).forEach { stroke ->
                            val path = Path().apply {
                                stroke.points.forEachIndexed { i, p ->
                                    val x = rect.left + p.x * rect.width
                                    val y = rect.top + p.y * rect.height
                                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                                }
                                if (stroke.points.size == 1) lineTo(rect.left + stroke.points[0].x * rect.width + 0.5f, rect.top + stroke.points[0].y * rect.height)
                            }
                            drawPath(path, stroke.color, style = Stroke(width = stroke.width * edge, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
            }
            FilesInks(color, onPick = { color = it })
            Row(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = PageGutter, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(Glyphs.X, contentDescription = stringResource(Res.string.common_cancel), onClick = onDismiss, tint = Theme[colors][text])
                Text(
                    stringResource(Res.string.files3_markup_title),
                    style = Theme[typography][section],
                    color = Theme[colors][text],
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() },
                )
                IconButton(
                    Glyphs.Undo2,
                    contentDescription = stringResource(Res.string.files3_markup_undo),
                    onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                    enabled = strokes.isNotEmpty(),
                    tint = Theme[colors][text],
                )
                Button(
                    stringResource(Res.string.files3_markup_done),
                    onClick = {
                        val base = image ?: return@Button
                        if (strokes.isEmpty()) return@Button onDismiss()
                        if (saving) return@Button
                        saving = true
                        scope.launch {
                            val marked = withContext(Dispatchers.Default) {
                                val flat = filesFlatten(base, strokes.toList())
                                val bytes = filesEncodeJpeg(flat, 90)
                                val thumb = decodeImageBitmap(bytes, 320)?.let { filesEncodeJpeg(it, 80) }
                                val name = picture.name.substringBeforeLast('.') + ".jpg"
                                OutgoingAttachment("att-${Random.nextLong().toULong().toString(16)}", name, "image/jpeg", bytes, thumb)
                            }
                            saving = false
                            onDone(marked)
                        }
                    },
                    modifier = Modifier.padding(start = 6.dp),
                    size = ButtonSize.Small,
                    enabled = image != null,
                    loading = saving,
                )
            }
        }
    }
}

/** The pen's inks. The picked one has a ring round it, which shows round white ink on paper too. */
@Composable
private fun FilesInks(picked: Color, onPick: (Color) -> Unit) {
    val names = listOf(
        stringResource(Res.string.files3_markup_red), stringResource(Res.string.files3_markup_yellow),
        stringResource(Res.string.files3_markup_green), stringResource(Res.string.files3_markup_blue),
        stringResource(Res.string.files3_markup_white),
    )
    // The first ink, not its touch area, stands on the page's margin.
    Row(Modifier.fillMaxWidth().padding(start = PageGutter - 12.dp, end = PageGutter - 12.dp, top = 8.dp).selectableGroup()) {
        FILES_MARK_COLORS.forEachIndexed { i, ink ->
            Box(
                Modifier.size(48.dp).clip(CircleShape).handCursor()
                    .selectable(selected = ink == picked, role = Role.RadioButton, onClick = { onPick(ink) })
                    .semantics { contentDescription = names[i] },
                contentAlignment = Alignment.Center,
            ) {
                if (ink == picked) Box(Modifier.size(36.dp).border(2.dp, Theme[colors][text], CircleShape))
                Box(Modifier.size(24.dp).background(ink, CircleShape).border(1.dp, Theme[colors][strokeStrong], CircleShape))
            }
        }
    }
}

/** The longest edge the picture is drawn on at: the size it was picked at (photos are scaled to 2048 px). */
private const val FILES_MARK_EDGE = 2048
