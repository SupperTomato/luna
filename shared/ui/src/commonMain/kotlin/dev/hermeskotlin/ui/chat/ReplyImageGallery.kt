package dev.hermeskotlin.ui.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Image
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.duotone
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ReplyMedia
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusXSmall
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.isDesktop
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal fun replyGalleryImages(media: List<ReplyMedia>): List<ReplyMedia> =
    media.filter { it.isImage && widgetFile(it) == null }.distinctBy { it.source }

/** Belongs to one reply, even when a newly delivered image moves the gallery above the text. */
internal class ReplyImageGalleryState {
    var chosenSource by mutableStateOf<String?>(null)
    private var allowedSources by mutableStateOf(emptySet<String>())
    private val retries = mutableStateMapOf<String, Int>()
    private val shapes = mutableStateMapOf<String, Float>()

    // A tool result can move the gallery to the earlier media slot in the same reply.
    val content = movableContentOf { images: List<ReplyMedia> -> ReplyImageGallery(images, this) }

    @Composable
    fun reveal(hasImages: Boolean, atEnd: Boolean, onFrame: () -> Unit): Modifier? {
        // Rows opening from history start at full height. Only a new gallery fades in.
        var shown by remember(this) { mutableStateOf(hasImages) }
        if (!hasImages) {
            SideEffect { shown = false }
            return null
        }
        val height = remember(this) { Animatable(if (shown) -1f else 0f) }
        var entering by remember(this) { mutableStateOf(!shown) }
        val fromTop = remember(this) { atEnd }
        val anchor by rememberUpdatedState(onFrame)
        val scope = rememberCoroutineScope()
        if (!shown) {
            // Anchor before inserting the gallery, including the space between reply elements.
            LaunchedEffect(this) {
                anchor()
                shown = true
            }
            return null
        }
        return Modifier.clipToBounds().layout { measurable, constraints ->
            val child = measurable.measure(constraints)
            val visible = if (height.value < 0f) child.height else height.value.toInt()
            layout(child.width, visible) {
                child.placeRelativeWithLayer(0, if (fromTop) 0 else visible - child.height) {
                    if (entering && child.height > 0) alpha = (height.value / child.height).coerceIn(0f, 1f)
                }
            }
        }.onSizeChanged { size ->
            // The decoded photo's proportions and the thumbnail strip can arrive separately.
            scope.launch {
                val target = size.height.toFloat()
                if (height.targetValue == target) return@launch
                if (height.value < 0f) height.snapTo(target)
                else height.animateTo(target, tween(if (entering) 440 else 220)) { anchor() }
                entering = false
            }
        }
    }

    fun loadAttempt(source: String): Int = retries[source] ?: 0

    fun retry(source: String) {
        retries[source] = loadAttempt(source) + 1
    }

    fun isAllowed(source: String): Boolean = source in allowedSources

    fun allow(source: String) {
        allowedSources = allowedSources + source
    }

    /** A picture's width over its height, once it has been decoded; a photo's usual shape until then. */
    fun shapeOf(source: String): Float = shapes[source] ?: UNSEEN_SHAPE

    fun noteShape(source: String, shape: Float) {
        shapes[source] = shape
    }
}

internal class ViewerGallery(images: List<ReplyMedia>, private val state: ReplyImageGalleryState) {
    var images by mutableStateOf(images)
        private set

    var mediaScope by mutableStateOf<String?>(null)
        private set

    fun updateImages(images: List<ReplyMedia>) {
        this.images = images
    }

    fun updateMediaScope(scope: String?) {
        mediaScope = scope
    }

    val selected: ReplyMedia
        get() = images.firstOrNull { it.source == state.chosenSource } ?: images.first()

    fun select(item: ReplyMedia) {
        state.chosenSource = item.source
    }

    fun move(direction: Int) {
        select(images[(images.indexOf(selected) + direction).coerceIn(images.indices)])
    }

    fun loadAttempt(item: ReplyMedia): Int = state.loadAttempt(item.source)

    fun retry(item: ReplyMedia) = state.retry(item.source)

    fun canLoad(item: ReplyMedia): Boolean = replyImageWebHost(item) == null || state.isAllowed(item.source)

    fun allow(item: ReplyMedia) = state.allow(item.source)

    fun shapeOf(item: ReplyMedia): Float = state.shapeOf(item.source)

    fun noteShape(item: ReplyMedia, shape: Float) = state.noteShape(item.source, shape)
}

/** Leave vertical drags to chat and multi-touch gestures to the viewer. */
@Composable
internal fun Modifier.gallerySwipe(
    gallery: ViewerGallery?,
    consumeMoves: Boolean = true,
    enabled: () -> Boolean = { true },
): Modifier {
    if (isDesktop || gallery == null || gallery.images.size < 2) return this
    val canSwipe by rememberUpdatedState(enabled)
    val leftSwipeStep = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    return pointerInput(gallery, leftSwipeStep, consumeMoves) {
        val swipeDistance = 48.dp.toPx()
        val flickDistance = 24.dp.toPx()
        val flickSpeed = 800.dp.toPx() // dp per second
        // The viewer leaves moves available for a second finger. Claim its release before child click handlers.
        val pass = if (consumeMoves) PointerEventPass.Main else PointerEventPass.Initial
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
            if (!canSwipe() || down.type != PointerType.Touch) return@awaitEachGesture
            val velocityTracker = VelocityTracker()
            velocityTracker.addPosition(down.uptimeMillis, down.position)
            var horizontal = false
            while (true) {
                val change = awaitPointerEvent(pass).changes.singleOrNull() ?: break
                if (change.id != down.id || change.isConsumed || !canSwipe()) break
                val distance = change.position - down.position
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                if (!change.pressed) {
                    if (horizontal) {
                        change.consume()
                        val speed = velocityTracker.calculateVelocity()
                        val isFlick = abs(distance.x) >= flickDistance &&
                            abs(speed.x) >= flickSpeed && abs(speed.x) > abs(speed.y) && speed.x * distance.x > 0f
                        if (abs(distance.x) >= swipeDistance || isFlick) {
                            gallery.move(if (distance.x < 0f) leftSwipeStep else -leftSwipeStep)
                        }
                    }
                    break
                }
                if (!horizontal && distance.getDistance() >= viewConfiguration.touchSlop) {
                    if (abs(distance.x) <= abs(distance.y)) break
                    horizontal = true
                }
                if (horizontal && consumeMoves) change.consume()
            }
        }
    }
}

@Composable
private fun ReplyImageGallery(images: List<ReplyMedia>, state: ReplyImageGalleryState) {
    val gallery = remember(state) { ViewerGallery(images, state) }
    val mediaScope = LocalMediaScope.current
    SideEffect {
        gallery.updateImages(images)
        gallery.updateMediaScope(mediaScope)
    }
    val selected = gallery.selected
    if (state.chosenSource == null) SideEffect { gallery.select(selected) }
    val hasThumbnails = gallery.images.size > 1
    val load = rememberGalleryLoader(timeout = INLINE_IMAGE_LOAD_TIMEOUT)

    CompositionLocalProvider(LocalMediaLoader provides load) {
        ReplyImage(
            selected,
            webImageAllowed = gallery.canLoad(selected),
            onAllowWebImage = { gallery.allow(selected) },
            viewerGallery = gallery,
            stablePreview = true,
            onRetry = { gallery.retry(selected) },
            thumbnails = if (hasThumbnails) ({ GalleryThumbnails(gallery, Modifier.fillMaxWidth(), joined = true) }) else null,
        )
    }
}

/** The small pictures' own height, and under it the lit line that marks the chosen one. */
private val ThumbnailPicture = 58.dp
private val ThumbnailMark = 3.dp

/** What a row of a reply's pictures takes up: the pictures, a breath and the line under the chosen one. */
internal val GalleryThumbnailHeight = ThumbnailPicture + ThumbnailMark * 2

/** Between the pictures of one reply, across and down: thin enough to hold them together as one block. */
internal val GalleryGap = 4.dp

/** A picture's shape before it has been seen: four to three, as a photo usually is. */
internal const val UNSEEN_SHAPE = 4f / 3f

/** The widest a small picture gets on its own account, in heights of the row. */
private const val WIDEST_SHAPE = 2.2f

/**
 * How wide each picture of a row [height] tall stands, in pixels, from their [shapes] (width over height) and with [gap]
 * between them: as wide as its own shape asks, but never narrower than [least], which is what a finger needs. When they
 * can together be drawn out or drawn in to exactly [room] they are, all by the same part, so the row ends level with the
 * picture above it. Otherwise they keep their widths and the row scrolls. [room] null never draws them out.
 */
internal fun mosaicWidths(shapes: List<Float>, height: Int, room: Int?, gap: Int, least: Int): List<Int> {
    if (shapes.isEmpty()) return emptyList()
    val own = shapes.map { (height * it).coerceIn(least.toFloat(), maxOf(least.toFloat(), height * WIDEST_SHAPE)) }
    val part = room?.let { (it - gap * (shapes.size - 1)) / own.sum() }?.takeIf { own.min() * it >= least } ?: 1f
    return own.map { (it * part).toInt() }
}

/**
 * All of a reply's pictures in one row, each in its own shape, the chosen one marked by a lit line under it. [joined], the
 * row is the lower part of the block the chosen picture heads: it fills that block's width and has its corners.
 */
@Composable
internal fun GalleryThumbnails(gallery: ViewerGallery, modifier: Modifier = Modifier, joined: Boolean = false) {
    val selected = gallery.selected
    val list = rememberLazyListState()
    val index = gallery.images.indexOf(selected)
    LaunchedEffect(selected.source, index) {
        val layout = list.layoutInfo
        if (layout.visibleItemsInfo.none { it.index == index && it.offset >= layout.viewportStartOffset &&
                it.offset + it.size <= layout.viewportEndOffset }) {
            list.scrollToItem(index)
        }
    }
    val inner = Theme[radii][radiusXSmall]
    val outer = if (joined) Theme[radii][radiusLarge] else inner
    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        val density = LocalDensity.current
        val images = gallery.images
        val shapes = images.map(gallery::shapeOf)
        val room = constraints.maxWidth.takeIf { joined }
        val widths = remember(shapes, room, density) {
            with(density) {
                mosaicWidths(shapes, ThumbnailPicture.roundToPx(), room, GalleryGap.roundToPx(), least = 48.dp.roundToPx()).map { it.toDp() }
            }
        }
        LazyRow(
            (if (joined) Modifier.fillMaxWidth() else Modifier).selectableGroup(),
            state = list,
            horizontalArrangement = Arrangement.spacedBy(GalleryGap),
        ) {
            itemsIndexed(images, key = { _, item -> item.source }, contentType = { _, _ -> "image" }) { at, item ->
                GalleryThumbnail(
                    item,
                    selected = item.source == selected.source,
                    canLoad = gallery.canLoad(item),
                    attempt = gallery.loadAttempt(item),
                    width = widths[at],
                    shape = RoundedCornerShape(
                        topStart = inner, topEnd = inner,
                        bottomStart = if (at == 0) outer else inner,
                        bottomEnd = if (at == images.lastIndex) outer else inner,
                    ),
                    onShape = { gallery.noteShape(item, it) },
                    onSelect = { gallery.select(item) },
                )
            }
        }
    }
}

internal const val INLINE_IMAGE_LOAD_TIMEOUT = 20_000L

/** The preview and its thumbnail may request the same bytes before the chat's cache has them. */
@Composable
internal fun rememberGalleryLoader(timeout: Long? = null): suspend (String) -> ByteArray? {
    val load = LocalMediaLoader.current
    val scope = rememberCoroutineScope()
    return remember(load, scope, timeout) {
        val inFlight = mutableMapOf<String, Deferred<ByteArray?>>()
        val sharedLoad: suspend (String) -> ByteArray? = { source ->
            inFlight.getOrPut(source) {
                scope.async(start = CoroutineStart.LAZY) {
                    try {
                        if (timeout == null) load(source) else withTimeoutOrNull(timeout) { load(source) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // A failed picture should not cancel loads for the rest of the reply.
                        null
                    } finally {
                        inFlight.remove(source)
                    }
                }
            }.await()
        }
        sharedLoad
    }
}

@Composable
private fun GalleryThumbnail(
    item: ReplyMedia,
    selected: Boolean,
    canLoad: Boolean,
    attempt: Int,
    width: Dp,
    shape: Shape,
    onShape: (Float) -> Unit,
    onSelect: () -> Unit,
) {
    val load = LocalMediaLoader.current
    val cache = LocalCachedMedia.current
    val mediaScope = effectiveMediaScope(item.source, LocalMediaScope.current, item.generated)
    val cached = remember(cache, item.source, canLoad, mediaScope) { if (canLoad) cache(item.source) else null }
    // Asked again with a new loader as well: laid out inside a measured row, this hears of its reply's new scope a step
    // before it gets that scope's loader and cache.
    val bytes by produceState<ByteArray?>(cached, item.source, canLoad, attempt, mediaScope, load) {
        if (!canLoad) {
            value = null
        } else if (cached != null) {
            value = cached
        } else if (value == null || mediaScope != null) {
            val loaded = withTimeoutOrNull(INLINE_IMAGE_LOAD_TIMEOUT) { load(item.source) }
            if (loaded != null || value == null) value = loaded
        }
    }
    val bitmap = bytes?.let { rememberDecodedImage(it, maxEdge = 240).bitmap }
    if (bitmap != null) {
        val drawn = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
        LaunchedEffect(drawn) { onShape(drawn) }
    }
    val presses = remember { MutableInteractionSource() }
    Column(
        Modifier.size(width, GalleryThumbnailHeight)
            .handCursor()
            .selectable(selected = selected, interactionSource = presses, indication = null, role = Role.RadioButton, onClick = onSelect)
            .semantics { contentDescription = item.name },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            Modifier.fillMaxWidth().height(ThumbnailPicture).clip(shape).background(Theme[colors][surface2]).indication(presses, LocalIndication.current),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                UnstyledIcon(Glyphs.Image.duotone(), contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(20.dp))
            }
        }
        // Clear of the picture, so it shows as well under a bright one as under a dark one.
        if (selected) Box(Modifier.size(20.dp, ThumbnailMark).background(Theme[colors][accent], CircleShape))
    }
}
