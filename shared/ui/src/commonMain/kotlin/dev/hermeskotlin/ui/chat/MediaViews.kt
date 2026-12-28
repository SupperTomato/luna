package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.core.media.GatewayFileKind
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Image
import dev.hermeskotlin.designsystem.icons.ImageOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.ui.shareIcon
import dev.hermeskotlin.designsystem.icons.X
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ReplyMedia
import dev.hermeskotlin.core.media.MediaType
import dev.hermeskotlin.designsystem.LocalDesignWords
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.Toast
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusXSmall
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.settings.rememberLunaPress
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Loads a picture or file the chat shows by source (see `ChatViewModel.loadMedia`); null when unavailable. */
internal val LocalMediaLoader = staticCompositionLocalOf<suspend (String) -> ByteArray?> { { null } }

internal val LocalGalleryViewport = compositionLocalOf { 0.dp }

internal val LocalCachedMedia = staticCompositionLocalOf<(String) -> ByteArray?> { { null } }

/** Only Android chat attachments offer an interactive preview. */
internal val LocalOpenHtml = staticCompositionLocalOf<((String) -> Unit)?> { null }

/**
 * Scope-aware media cache and fresh file downloader provided by the live chat screen. Each message
 * and tool-completion revision supplies a scope so an overwritten same-path file never reads stale
 * cached bytes, while scrolling and recomposition within the same message still hit the cache.
 */
internal interface MediaCache {
    fun cached(source: String, scope: String?): ByteArray?
    suspend fun load(source: String, scope: String?): ByteArray?
    suspend fun download(source: String): ByteArray?
}

internal val LocalMediaCache = staticCompositionLocalOf<MediaCache?> { null }

internal fun ChatActions.asMediaCache() = object : MediaCache {
    override fun cached(source: String, scope: String?) = cachedMedia(source, scope)
    override suspend fun load(source: String, scope: String?) = loadMedia(source, scope)
    override suspend fun download(source: String) = downloadMedia(source)
}

/** The viewer lives outside the transcript, but uses the same scoped cache as the tapped row. */
@Composable
internal fun ChatImageViewer(actions: ChatActions, image: ViewerImage, onDismiss: () -> Unit) {
    CompositionLocalProvider(LocalMediaCache provides remember(actions) { actions.asMediaCache() }) {
        ImageViewer(image, onDismiss)
    }
}

/** The cache scope of the enclosing message or revision; null in isolated previews and tests. */
internal val LocalMediaScope = compositionLocalOf<String?> { null }

/**
 * Keep immutable inline bytes and web images shared: mentioning a URL again isn't a reason to
 * contact a third party again. Only gateway pictures can have in-place tool revisions.
 */
internal fun effectiveMediaScope(source: String, scope: String?, generated: Boolean = false): String? = when {
    source.startsWith("data:") || source.startsWith("http://") || source.startsWith("https://") -> null
    generated -> scope?.substringBeforeLast('#')?.ifEmpty { null }
    else -> scope?.ifEmpty { null }
}

/** The reply's Copy menu and Compare dialog are outside its gallery. Use the same snapshot there. */
@Composable
internal fun rememberReplyLoader(mediaScope: String?, images: List<ReplyMedia>): suspend (String) -> ByteArray? {
    val fallback = LocalMediaLoader.current
    val cache = LocalMediaCache.current ?: return fallback
    return remember<suspend (String) -> ByteArray?>(cache, mediaScope, images) {
        { source ->
            val generated = images.any { it.source == source && it.generated }
            cache.load(source, effectiveMediaScope(source, mediaScope, generated))
        }
    }
}

/** Opens the full-screen viewer for a picture. */
internal val LocalOpenImage = staticCompositionLocalOf<(ViewerImage) -> Unit> { {} }

/**
 * What the viewer shows: bytes already at hand, a source to load them from, or its own [fetch] (a picture a
 * reply linked to, read through the chat's profile).
 */
internal class ViewerImage(
    val name: String,
    val source: String? = null,
    val bytes: ByteArray? = null,
    val fetch: (suspend () -> FileDownload)? = null,
    val gallery: ViewerGallery? = null,
    /** A photo still in the composer: Mark up and Remove in the toolbar (chatfinish5/DraftViewer5.kt). */
    val draft: ViewerDraftActions? = null,
    val mediaScope: String? = null,
) {
    // A one-frame head start for the viewer, not a second gallery cache. The inline image owns
    // this reference and releases it on selection change, revision or disposal.
    var previewBytes: ByteArray? = null
}

/** What the viewer offers for a draft photo, by the shown picture's source. */
internal class ViewerDraftActions(val markUp: (source: String) -> Unit, val remove: (source: String) -> Unit)

private val ViewerImage.frameKey: Any get() = source?.let { it to mediaScope } ?: this

/** The pictures and files a reply delivered, under its text. */
@Composable
internal fun ReplyMediaList(
    media: List<ReplyMedia>,
    gallery: List<ReplyMedia> = remember(media) { replyGalleryImages(media) },
    showGallery: Boolean = true,
    imageState: ReplyImageGalleryState = remember { ReplyImageGalleryState() },
    messageKey: String = "",
    mediaScope: String = messageKey,
    reveal: Modifier? = Modifier,
    modifier: Modifier = Modifier,
) {
    val gallerySources = remember(gallery) { gallery.map { it.source }.toSet() }
    val files = LocalWidgetFiles.current
    val hasContent = media.any { item ->
        (widgetFile(item) != null && files != null) ||
            !item.isImage ||
            item.source !in gallerySources ||
            (showGallery && reveal != null && item.source == gallery.firstOrNull()?.source)
    }
    if (!hasContent) return
    val cache = LocalMediaCache.current
    val fallbackLoad = LocalMediaLoader.current
    val fallbackCached = LocalCachedMedia.current
    val scopeKey = mediaScope.ifEmpty { null }
    val generatedSources = remember(gallery, media) {
        (gallery + media).filter { it.generated }.mapTo(hashSetOf()) { it.source }
    }
    val scopedLoad = remember<suspend (String) -> ByteArray?>(cache, fallbackLoad, scopeKey, generatedSources) {
        if (cache != null) ({ source ->
            cache.load(source, effectiveMediaScope(source, scopeKey, source in generatedSources))
        }) else fallbackLoad
    }
    val scopedCached = remember<(String) -> ByteArray?>(cache, fallbackCached, scopeKey, generatedSources) {
        if (cache != null) ({ source ->
            cache.cached(source, effectiveMediaScope(source, scopeKey, source in generatedSources))
        }) else fallbackCached
    }
    CompositionLocalProvider(
        LocalMediaLoader provides scopedLoad,
        LocalCachedMedia provides scopedCached,
        LocalMediaScope provides scopeKey,
    ) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Keyed, so a picture's loaded bytes never show under another one when the list changes.
            media.forEach { item -> key(item.source) {
                val file = widgetFile(item)
                val type = item.mediaType
                val playable = type != null && LocalChatMediaPlayer.current.available && LocalMediaSources.current != null
                when {
                    file != null && files != null -> InlineWidget(item.copy(name = file.name), file, files, messageKey)
                    item.isSvgDrawing() -> ReplySvg(item)
                    item.isImage && item.source in gallerySources -> {
                        if (showGallery && reveal != null && item.source == gallery.first().source) {
                            Box(reveal.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                imageState.content(gallery)
                            }
                        }
                    }
                    item.isImage -> ReplyImage(
                        item,
                        webImageAllowed = imageState.isAllowed(item.source),
                        onAllowWebImage = { imageState.allow(item.source) },
                    )
                    playable -> ReplyClip(item, type)
                    else -> ReplyFile(item)
                }
            } }
        }
    }
}

@Composable
internal fun ReplyImage(
    item: ReplyMedia,
    webImageAllowed: Boolean,
    onAllowWebImage: () -> Unit,
    viewerGallery: ViewerGallery? = null,
    stablePreview: Boolean = false,
    onRetry: () -> Unit = {},
    thumbnails: (@Composable () -> Unit)? = null,
) {
    val open = LocalOpenImage.current
    val mediaScope = effectiveMediaScope(item.source, LocalMediaScope.current, item.generated)
    // The row of small pictures carries on the block below, and has its lower corners.
    val corner = Theme[radii][radiusLarge]
    val foot = if (thumbnails == null) corner else Theme[radii][radiusXSmall]
    val shape = RoundedCornerShape(topStart = corner, topEnd = corner, bottomStart = foot, bottomEnd = foot)
    val request = remember(item, viewerGallery, mediaScope) {
        ViewerImage(item.name, source = item.source, gallery = viewerGallery, mediaScope = mediaScope)
    }
    // An external image waits for consent even if it is a thumbnail selection.
    val consentHost = replyImageWebHost(item).takeUnless { webImageAllowed }
    val (selected, shown) = rememberPictureTransition(
        request, INLINE_EDGE, canLoad = consentHost == null, retainPrevious = stablePreview,
    )
    var galleryRatio by remember { mutableStateOf<Float?>(null) }
    val pictureRatio = shown?.painter?.let { painter ->
        val size = painter.intrinsicSize
        if (size.isSpecified && size.width > 0f && size.height > 0f) size.width / size.height else 1f
    }
    if (stablePreview && galleryRatio == null && pictureRatio != null) {
        SideEffect { galleryRatio = pictureRatio }
    }
    val ratio = if (stablePreview) galleryRatio ?: pictureRatio else null
    val gallerySize = ratio?.let { aspect ->
        val showStatus = consentHost != null || (selected?.loading == false && shown?.painter == null)
        // Budget the whole gallery, keeping a usable picture even in a short landscape window.
        val viewport = LocalGalleryViewport.current
        val controls = MinTouchTarget + if (thumbnails == null) 0.dp else GalleryThumbnailHeight + GalleryGap
        val limit = if (viewport > 0.dp) viewport * 0.6f - controls else 480.dp
        Modifier.heightIn(min = 160.dp, max = 480.dp).layout { measurable, constraints ->
            val height = constraints.constrainHeight(minOf((constraints.maxWidth / aspect).roundToInt(), limit.roundToPx()))
            val frame = measurable.measure(
                constraints.copy(minHeight = height, maxHeight = if (showStatus) constraints.maxHeight else height),
            )
            layout(frame.width, frame.height) { frame.placeRelative(0, 0) }
        }
    } ?: Modifier
    val previewWidth = Modifier.widthIn(max = if (stablePreview) MediaRowWidth else 420.dp).fillMaxWidth()
    if (consentHost != null && ratio == null) {
        Column(previewWidth, verticalArrangement = Arrangement.spacedBy(GalleryGap)) {
            WebImageConsent(
                consentHost,
                Modifier.fillMaxWidth().glass(shape).handCursor().gallerySwipe(viewerGallery).clickable(onClick = onAllowWebImage),
            )
            thumbnails?.invoke()
        }
        return
    }
    val canAllowWeb = consentHost != null
    // A previous revision may still be visible during loading. Never export it as the new one.
    val canOpen = !canAllowWeb && selected?.painter != null
    val canRetry = !canAllowWeb && selected?.loadFailed == true
    val readyImageBytes = selected?.takeUnless { it.loading }?.data?.bytes
    if (canOpen && readyImageBytes != null) {
        DisposableEffect(request, readyImageBytes) {
            request.previewBytes = readyImageBytes
            onDispose { request.previewBytes = null }
        }
    }
    // A long press on a shown picture offers to copy it.
    val copy = rememberPictureCopy(request, readyImageBytes?.takeIf { canOpen }, LocalNotice.current)
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    // A picture stands on the page by itself, and so does the place kept for one; words there need a pane.
    val wordless = shown?.painter != null || (consentHost == null && selected?.loading != false)
    val loading = LocalDesignWords.current.loading
    Column(
        previewWidth
            .then(if (isDesktop) Modifier.hoverable(hover).onFocusChanged { focused = it.hasFocus }.focusGroup() else Modifier),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .then(gallerySize)
                .then(if (wordless) Modifier.clip(shape) else Modifier.glass(shape))
                .handCursor(canAllowWeb || canOpen || canRetry)
                .gallerySwipe(viewerGallery)
                // A file that cannot be displayed can still be saved from the keyboard.
                .then(if (isDesktop && !canOpen && readyImageBytes != null) Modifier.focusable() else Modifier)
                .pictureClick(copy, enabled = canAllowWeb || canOpen || canRetry) {
                    when {
                        canAllowWeb -> onAllowWebImage()
                        canOpen -> {
                            viewerGallery?.select(item)
                            open(request)
                        }
                        else -> {
                            selected?.retry?.invoke()
                            onRetry()
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val painter = shown?.painter
            when {
                consentHost != null -> WebImageConsent(consentHost, Modifier.fillMaxWidth())
                // As large as the frame lets its own shape be, so a portrait has its own corners and not the frame's.
                painter != null -> Image(
                    painter = painter,
                    contentDescription = shown.image.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.heightIn(max = 480.dp)
                        .aspectRatio((pictureRatio ?: 1f).coerceIn(1f / THINNEST_PICTURE, THINNEST_PICTURE))
                        .clip(shape),
                )
                selected?.loading == false -> PictureWords(
                    Glyphs.ImageOff,
                    stringResource(Res.string.chat_load_failed_named, item.name),
                    if (canRetry) stringResource(if (isDesktop) Res.string.chat_retry_click else Res.string.chat_retry_tap) else null,
                    Modifier.fillMaxWidth(),
                )
                else -> Skeleton(
                    (if (ratio != null) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(200.dp))
                        .semantics { contentDescription = loading },
                    shape,
                )
            }
        }
        copy?.Menu()
        if (thumbnails != null) {
            Spacer(Modifier.height(GalleryGap))
            thumbnails()
        }
        if (!canAllowWeb) {
            ReplyFile(
                item,
                insidePreview = true,
                imageBytes = readyImageBytes,
                visible = !isDesktop || hovered || focused,
            )
        } else {
            Spacer(Modifier.height(MinTouchTarget))
        }
    }
}

/** Where a picture on the open web would come from, and that it takes a tap: it isn't fetched before one. */
@Composable
private fun WebImageConsent(remoteHost: String, modifier: Modifier = Modifier) = PictureWords(
    Glyphs.Image,
    if (remoteHost.isEmpty()) stringResource(Res.string.chat_picture_from_web) else stringResource(Res.string.chat_picture_from, remoteHost),
    stringResource(if (isDesktop) Res.string.chat_picture_load_click else Res.string.chat_picture_load_tap),
    modifier,
)

/** What stands in a picture's place while there is none: a mark, what there is to say and, under it, what a tap does. */
@Composable
private fun PictureWords(icon: ImageVector, words: String, hint: String?, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIcon(icon, Theme[colors][textTertiary], size = TintedIconSize.Medium)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(words, style = lunaRowWords, color = Theme[colors][textColor])
            if (hint != null) Text(hint, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
    }
}

internal fun replyImageWebHost(item: ReplyMedia): String? = webHost(item.source).takeUnless { item.generated }

/**
 * The site an `http(s)://` picture would be fetched from, empty when the link names none; null for the gateway's
 * own files and inline data.
 */
internal fun webHost(source: String): String? {
    if (!source.startsWith("http://") && !source.startsWith("https://")) return null
    return source.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
}

/** A file drawn in the chat itself: the page or drawing on one pane, and under it, as a figure's caption, its name and keys. */
@Composable
internal fun InlineFilePreviewFrame(
    item: ReplyMedia,
    maxWidth: Dp,
    download: (suspend () -> FileDownload)?,
    content: @Composable () -> Unit,
) {
    Column(Modifier.widthIn(max = maxWidth).fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(Theme[radii][radiusLarge]))) { content() }
        ReplyFile(item, download = download, insidePreview = true)
    }
}

/** Audio or video a reply delivered, played in the chat; Save and Share fetch it as the file card does. */
@Composable
private fun ReplyClip(item: ReplyMedia, type: MediaType) {
    val load = LocalMediaLoader.current
    val message = LocalMessageKey.current.takeIf { type == MediaType.Video }
    // Two replies can deliver the same file; only the tapped message owns its inline picture.
    val media = remember(item.source, type, message) {
        PlayableMedia(key = "reply|${item.source}" + (message?.let { "|$it" } ?: ""), source = item.source, name = item.name, type = type)
    }
    MediaCard(media, save = { load(item.source) }, failure = stringResource(Res.string.portmedia_media_get_failed_gateway, item.name))
}

/**
 * A delivered file as a row of the page: its mark, its name, what it is and, once it has been fetched, how big, with Save
 * and Share at the end. [insidePreview] the file itself is drawn above, and this is its caption: the name in one quiet line.
 */
@Composable
internal fun ReplyFile(
    item: ReplyMedia,
    download: (suspend () -> FileDownload)? = null,
    insidePreview: Boolean = false,
    imageBytes: ByteArray? = null,
    visible: Boolean = true,
) {
    val load = LocalMediaLoader.current
    val cache = LocalMediaCache.current
    val actions = rememberMediaActions()
    val notify = LocalNotice.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var preview by remember(item) { mutableStateOf<ChatPreview?>(null) }
    // A gateway can replace a file in place. A local namesake isn't proof that this version was saved.
    var onPhone by remember(item) { mutableStateOf(false) }
    LaunchedEffect(item) { if (!item.onGateway) onPhone = actions.onPhone(item.name) }
    var size by remember(item) { mutableStateOf<Long?>(null) }
    val imageActions = insidePreview && item.isImage
    val enabled = !imageActions || imageBytes != null
    val openNamed = stringResource(Res.string.portmedia_open_named, item.name)

    fun withBytes(action: suspend (ByteArray, String) -> Unit) {
        if (busy || !enabled) return
        busy = true
        scope.launch {
            try {
                when {
                    imageActions -> imageBytes?.let { action(it, item.name.withImageExtension(it)) }
                    download != null -> when (val result = download()) {
                        is FileDownload.Ready -> action(result.bytes, item.name)
                        is FileDownload.Failed -> notify(fileProblemWords(result.problem))
                    }
                    else -> {
                        val bytes = if (cache != null) cache.download(item.source) else load(item.source)
                        size = bytes?.size?.toLong()
                        if (bytes == null) notify(getString(Res.string.chat_get_failed_named, item.name))
                        else action(bytes, item.name)
                    }
                }
            } finally {
                busy = false
            }
        }
    }

    // Keep an in-flight file action alive when the pointer leaves the image.
    if (!visible) {
        Spacer(Modifier.height(MinTouchTarget))
        return
    }
    // Android chats only: a delivered .html file runs as a page in the isolated widget WebView (HtmlAttachment.kt).
    val openHtml = LocalOpenHtml.current
    val html = if (!insidePreview && openHtml != null) htmlAttachment(item) else null
    // An office document has no preview here: Open hands it straight to the phone's own viewer.
    val otherApp = !insidePreview && GatewayFileKind.opensInOtherApp(item.name)
    // The words stand on the reply's own margin, and the light of a press goes a little past them. A caption's keys end
    // with what is drawn above it; a row's glyphs, inside their larger targets, end on the margin.
    val place = if (insidePreview) Modifier.fillMaxWidth().reach(MediaRowLight, 0.dp)
        else Modifier.widthIn(max = MediaRowWidth).fillMaxWidth().reach(MediaRowLight, MediaRowLight)
    Row(
        place
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor(enabled && !busy)
            .clickable(interactionSource = null, indication = rememberLunaPress(), enabled = enabled && !busy, onClickLabel = openNamed) {
                // A delivered .html file opens as a working page, fetched by the viewer (upstream #751).
                if (html != null && openHtml != null) openHtml(html.path)
                else withBytes { bytes, name -> preview = ChatPreview(name, bytes) }
            }
            .padding(start = MediaRowLight, top = if (insidePreview) 0.dp else 5.dp, bottom = if (insidePreview) 0.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (insidePreview) {
            // Keeps to one line, and to the name's end.
            Text(
                item.name,
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
        } else {
            val kind = GatewayFileKind.of(item.name)
            TintedIcon(kindIcon(kind), kindTint(kind), size = TintedIconSize.Medium)
            Column(Modifier.weight(1f).padding(start = LunaMarkGap, end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.name, style = lunaRowWords, color = Theme[colors][textColor], maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(fileFacts(item.name, size), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (busy) {
            // As wide as the buttons it stands in for, so the name doesn't move while the file is fetched.
            val buttons = 1 + (if (onPhone) 0 else 1) + (if (otherApp) 1 else 0)
            Box(Modifier.size(MinTouchTarget * buttons, MinTouchTarget), contentAlignment = Alignment.Center) { Spinner(Modifier.size(18.dp)) }
        } else {
            if (otherApp) {
                IconButton(
                    Glyphs.ExternalLink, contentDescription = openNamed, enabled = enabled,
                    onClick = { withBytes { bytes, name -> actions.open(bytes, name)?.let(notify) } },
                )
            }
            if (!onPhone) {
                IconButton(
                    Glyphs.Download, contentDescription = stringResource(Res.string.chat_save_named, item.name), enabled = enabled,
                    onClick = {
                        withBytes { bytes, name ->
                            notify(actions.save(bytes, name))
                            if (!item.onGateway) onPhone = actions.onPhone(name)
                        }
                    },
                )
            }
            IconButton(
                shareIcon, contentDescription = shareNamed(item.name), enabled = enabled,
                onClick = { withBytes { bytes, name -> actions.shareFailure(bytes, name)?.let(notify) } },
            )
        }
    }
    preview?.let { ChatFilePreview(it, onDismiss = { preview = null }) }
}

/** Shows a short message over the chat (a save result, a failed download). */
internal val LocalNotice = staticCompositionLocalOf<(String) -> Unit> { {} }

/** How far a file's row and a clip's go past the reply's margin: the light of a press has that much air round the words. */
internal val MediaRowLight = 12.dp

/** The widest a file's row or a clip gets, which is the width of a reply's pictures. */
internal val MediaRowWidth = 560.dp

/** A picture's shape past which it is drawn in a frame of this shape: one a single pixel high would have no place at all. */
private const val THINNEST_PICTURE = 100f

/**
 * Film and the camera are seen on black in both themes, so what sits on them is mixed from white and black rather than
 * taken from the theme, whose ink is dark by day.
 */
internal object MediaStage {
    val backdrop = Color.Black
    val ink = Color.White
    val inkQuiet = Color.White.copy(alpha = 0.72f)

    /** The part of a line that hasn't been played yet. */
    val rim = Color.White.copy(alpha = 0.16f)

    /** Under a white glyph or line that sits on the picture itself. */
    val scrim = Color.Black.copy(alpha = 0.55f)

    /** Over the whole video window while its buttons show. */
    val veil = Color.Black.copy(alpha = 0.35f)
}

/** What a picture is looked at on: black at night, the page's paper by day. The words over it take the theme's own ink. */
@Composable
internal fun viewerGround(): Color = Theme[colors][background].let { if (it.luminance() < 0.5f) MediaStage.backdrop else it }

/**
 * The ground coming in under the words and keys at the foot of a picture, or at its [top], so that they read over a bright
 * one and a dark one.
 */
internal fun Modifier.viewerShade(ground: Color, top: Boolean = false): Modifier = drawWithCache {
    val dense = ground.fade(0.94f)
    val middle = ground.fade(0.72f)
    val clear = ground.fade(0f)
    val shade = if (top) Brush.verticalGradient(0f to dense, 0.6f to middle, 1f to clear)
        else Brush.verticalGradient(0f to clear, 0.4f to middle, 1f to dense)
    onDrawBehind { drawRect(shade) }
}

/** How the words and keys over a picture come and go: a short fade, or at once where motion is off. */
@Composable
internal fun ViewerControls(visible: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val fades = lunaMotionAllowed()
    AnimatedVisibility(
        visible, modifier,
        enter = if (fades) fadeIn(tween(180)) else EnterTransition.None,
        exit = if (fades) fadeOut(tween(180)) else ExitTransition.None,
    ) { content() }
}

/** Which of a reply's pictures the viewer shows ("2 / 5"); null for a picture on its own. */
internal fun galleryPosition(index: Int, count: Int): String? =
    if (count > 1 && index in 0 until count) "${index + 1} / $count" else null

/** Full-screen picture with pinch-zoom (double-tap resets), Save and Share. */
@Composable
internal fun ImageViewer(request: ViewerImage, onDismiss: () -> Unit) = key(request) {
    // A composer draft supplies original bytes through its own in-memory loader, never the gateway.
    val cache = if (request.draft == null) LocalMediaCache.current else null
    val fallbackLoad = LocalMediaLoader.current
    val fallbackCached = LocalCachedMedia.current
    val liveGallery = request.gallery
    val galleryScope = liveGallery?.mediaScope ?: request.mediaScope
    val generatedSources = remember(liveGallery?.images) {
        liveGallery?.images?.filter { it.generated }?.mapTo(hashSetOf()) { it.source }.orEmpty()
    }
    fun resolveScope(source: String): String? {
        val effective = effectiveMediaScope(source, galleryScope, source in generatedSources)
        if (source == request.source && request.mediaScope != null && request.mediaScope != effective &&
            cache?.cached(source, effective) == null && cache?.cached(source, request.mediaScope) != null
        ) {
            return request.mediaScope
        }
        return effective
    }
    val scopedLoad = remember<suspend (String) -> ByteArray?>(cache, fallbackLoad, galleryScope, generatedSources, request) {
        if (cache != null) ({ source -> cache.load(source, resolveScope(source)) }) else fallbackLoad
    }
    val scopedCached = remember<(String) -> ByteArray?>(cache, fallbackCached, galleryScope, generatedSources, request) {
        if (cache != null) ({ source -> cache.cached(source, resolveScope(source)) }) else fallbackCached
    }
    CompositionLocalProvider(
        LocalMediaLoader provides scopedLoad,
        LocalCachedMedia provides scopedCached,
        LocalMediaScope provides galleryScope,
    ) {
        ImageViewerContent(request, { resolveScope(it) }, onDismiss)
    }
}

@Composable
private fun ImageViewerContent(request: ViewerImage, resolveScope: (String) -> String?, onDismiss: () -> Unit) {
    val liveGallery = request.gallery
    val gallery = liveGallery?.takeIf { it.images.size > 1 }
    val selected = liveGallery?.selected
    val resolvedScope = selected?.let { resolveScope(it.source) }
    val image = remember(request, selected, resolvedScope) {
        when {
            selected == null -> request
            request.previewBytes != null && selected.source == request.source &&
                selected.name == request.name && resolvedScope == request.mediaScope -> request
            else -> ViewerImage(selected.name, source = selected.source, mediaScope = resolvedScope)
        }
    }
    val remoteHost = selected?.takeUnless { liveGallery.canLoad(it) }?.let(::replyImageWebHost)
    val load = if (liveGallery != null) rememberGalleryLoader() else LocalMediaLoader.current
    val actions = rememberMediaActions()
    val scope = rememberCoroutineScope()
    val (selectedPicture, shownPicture) = rememberPictureTransition(
        image, VIEWER_EDGE, canLoad = remoteHost == null, retainPrevious = gallery != null, load = load,
    )
    var notice by remember { mutableStateOf<String?>(null) }
    var opening by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(2_500)
            notice = null
        }
    }
    // What can be saved, shared or edited: the picked picture's file, once that is the one on show.
    val ready = selectedPicture?.takeIf { it === shownPicture && (gallery == null || !it.loading) }?.data?.bytes
    val shownImage = shownPicture?.image ?: image
    val canZoom = shownPicture?.painter != null
    val zoomKey = shownImage.source ?: shownImage
    var scale by remember(zoomKey) { mutableFloatStateOf(1f) }
    var offset by remember(zoomKey) { mutableStateOf(Offset.Zero) }
    // The displayed picture can change while the detector is deciding between a tap and a double tap.
    val zoomOnDoubleTap by rememberUpdatedState<() -> Unit> {
        if (canZoom) {
            scale = if (scale > 1f) 1f else 2.5f
            offset = Offset.Zero
        }
    }
    // Treat small residual zoom as fit for gallery navigation.
    val fitZoom = if (!isDesktop && gallery != null) 1.05f else 1f
    val transform = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 6f)
        offset = if (scale <= fitZoom) Offset.Zero else offset + pan
    }

    val chrome = remember { ViewerChrome() }
    val toolbarHover = remember { MutableInteractionSource() }
    val toolbarHovered by toolbarHover.collectIsHoveredAsState()
    val stripHover = remember { MutableInteractionSource() }
    val stripHovered by stripHover.collectIsHoveredAsState()
    LaunchedEffect(gallery == null) { if (gallery == null) chrome.show() }
    AutoHideViewerChrome(chrome, toolbarHovered || stripHovered, enabled = true)

    Dialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) {
        val focus = remember { FocusRequester() }
        fun toggleControls() {
            chrome.toggle()
            if (isDesktop) focus.requestFocus()
        }
        val ground = viewerGround()
        Box(Modifier.fillMaxSize().background(ground).viewerChromeInput(chrome, gallery, autoHide = true, focus = focus)) {
            val toggleLabel = stringResource(if (chrome.visible) Res.string.chat_picture_hide_controls else Res.string.chat_picture_show_controls)
            val toggle = Modifier.semantics { onClick(toggleLabel) { toggleControls(); true } }
            // A long press on the picture offers to copy it; a tap or a zoom puts the offer away.
            val copy = rememberPictureCopy(shownImage, shownPicture?.data?.bytes?.takeIf { remoteHost == null && canZoom }) { notice = it }
            val latestCopy by rememberUpdatedState(copy)
            LaunchedEffect(scale, offset) { copy?.dismiss() }
            var area by remember { mutableStateOf(Rect.Zero) }
            val copySemantics = if (copy != null) Modifier.semantics {
                onLongClick(copy.label) {
                    copy.open(fittedPictureBounds(area, shownPicture?.painter?.intrinsicSize ?: Size.Unspecified, scale, offset))
                    true
                }
            } else Modifier
            val gestures = Modifier.pointerInput(gallery, copy != null) {
                val reach = 24.dp.toPx()
                detectTapGestures(
                    onTap = {
                        latestCopy?.dismiss()
                        toggleControls()
                    },
                    onDoubleTap = { zoomOnDoubleTap() },
                    onLongPress = if (copy != null) ({ at -> latestCopy?.open(Rect(area.topLeft + at, reach)) }) else null,
                )
            }
            copy?.Menu()
            // Words in the picture's place stand on a pane of their own, clear of the keys at the foot.
            val pane = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(start = 16.dp, end = 16.dp, bottom = MinTouchTarget + if (gallery != null) GalleryThumbnailHeight + 8.dp else 0.dp)
                .widthIn(max = 420.dp).fillMaxWidth()
                .glass(RoundedCornerShape(Theme[radii][radiusLarge]))
            // The whole window is the picture's: what comes and goes at the foot lies over it and never refits it.
            Box(
                Modifier.fillMaxSize().clipToBounds().onGloballyPositioned { area = it.boundsInWindow() }
                    .then(toggle).then(copySemantics).then(gestures)
                    .gallerySwipe(gallery, consumeMoves = remoteHost != null) { scale <= fitZoom },
                contentAlignment = Alignment.Center,
            ) {
                val painter = shownPicture?.painter
                when {
                    remoteHost != null && selected != null -> WebImageConsent(
                        remoteHost,
                        pane.handCursor().clickable { liveGallery.allow(selected) },
                    )
                    painter != null -> Image(
                        painter = painter,
                        contentDescription = shownPicture.image.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                            .transformable(transform, canPan = { isDesktop || gallery == null || scale > fitZoom })
                            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
                    )
                    else -> {
                        val error = when {
                            selectedPicture?.loadFailed == true ->
                                selectedPicture.data?.reason ?: stringResource(Res.string.chat_picture_load_failed)
                            selectedPicture?.loading == false -> stringResource(Res.string.chat_picture_show_failed)
                            else -> null
                        }
                        if (error != null) PictureWords(Glyphs.ImageOff, error, null, pane)
                        else PictureOnItsWay(if (liveGallery != null && selected != null) liveGallery.shapeOf(selected) else UNSEEN_SHAPE)
                    }
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                notice?.let {
                    val sides = WindowInsetsSides.Horizontal
                    Toast(
                        it,
                        Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(if (chrome.visible) sides else sides + WindowInsetsSides.Bottom))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
                ViewerControls(chrome.visible) {
                    Column(
                        Modifier.fillMaxWidth().viewerShade(ground)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                            .padding(top = 40.dp, bottom = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (gallery != null) CompositionLocalProvider(LocalMediaLoader provides load) {
                            GalleryThumbnails(
                                gallery,
                                Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp).widthIn(max = 420.dp)
                                    .onFocusChanged { chrome.stripFocused = it.hasFocus }.focusGroup()
                                    .hoverable(stripHover),
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .hoverable(toolbarHover)
                                .onFocusChanged { chrome.toolbarFocused = it.hasFocus }.focusGroup()
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val ink = Theme[colors][textColor]
                            IconButton(Glyphs.X, contentDescription = stringResource(Res.string.chat_close), onClick = onDismiss, tint = ink)
                            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                Text(
                                    image.name,
                                    style = Theme[typography][section],
                                    color = ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.MiddleEllipsis,
                                )
                                gallery?.let { galleryPosition(it.images.indexOf(it.selected), it.images.size) }?.let { position ->
                                    Text(position, style = Theme[typography][caption], color = Theme[colors][textSecondary], maxLines = 1)
                                }
                            }
                            // A draft photo: Mark up and Remove (chatfinish5/DraftViewer5.kt).
                            request.draft?.let { dev.hermeskotlin.ui.chatfinish5.ChatFinish5DraftButtons(it, image.source) }
                            // Saving and sharing are for what was sent; a draft photo is still on this device.
                            if (request.draft == null) {
                                IconButton(
                                    Glyphs.Download,
                                    contentDescription = stringResource(Res.string.chat_save),
                                    onClick = { ready?.let { scope.launch { notice = actions.save(it, image.name.withImageExtension(it)) } } },
                                    enabled = ready != null,
                                    tint = ink,
                                )
                                IconButton(
                                    shareIcon,
                                    contentDescription = shareText(),
                                    onClick = {
                                        if (ready != null && !opening) {
                                            notice = null
                                            opening = true
                                            scope.launch {
                                                try {
                                                    notice = actions.shareFailure(ready, image.name.withImageExtension(ready))
                                                } finally {
                                                    opening = false
                                                }
                                            }
                                        }
                                    },
                                    enabled = ready != null && !opening,
                                    tint = ink,
                                )
                            }
                            // In a chat: ask the model to edit the picture (files/FilesImageEdit.kt).
                            if (request.draft == null) dev.hermeskotlin.ui.files.FilesImageEditButton(enabled = ready != null, onClick = { editing = true })
                        }
                    }
                }
            }
            if (editing && ready != null) dev.hermeskotlin.ui.files.FilesImageEditSheet(ready, image.name, onDismiss = { editing = false }, onSent = onDismiss)
        }
    }
}

/** The place of a picture that is on its way, in the [shape] it will likely have, once that takes long enough to notice. */
@Composable
private fun PictureOnItsWay(shape: Float) {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(200)
        late = true
    }
    if (!late) return
    val loading = LocalDesignWords.current.loading
    Skeleton(
        Modifier.padding(PageGutter).aspectRatio(shape.coerceIn(1f / THINNEST_PICTURE, THINNEST_PICTURE)).semantics { contentDescription = loading },
        RoundedCornerShape(Theme[radii][radiusLarge]),
    )
}

private data class LoadedBytes(val bytes: ByteArray?, val reason: String? = null)

private class PictureFrame(
    val image: ViewerImage,
    val data: LoadedBytes?,
    private val picture: AttachmentPicture?,
    val retry: () -> Unit,
) {
    val painter: Painter? get() = picture?.painter
    val loadFailed: Boolean get() = data != null && data.bytes == null
    val loading: Boolean get() = data == null || picture?.decoding == true
}

@Composable
private fun rememberPictureFrame(image: ViewerImage, maxEdge: Int, load: suspend (String) -> ByteArray?): PictureFrame {
    var attempt by remember { mutableIntStateOf(0) }
    val initial = image.bytes ?: when {
        attempt != 0 -> null
        maxEdge == VIEWER_EDGE -> image.previewBytes
        image.gallery != null && maxEdge == INLINE_EDGE && image.fetch == null -> {
            val cached = LocalCachedMedia.current
            remember(cached, image.source) { image.source?.let(cached) }
        }
        else -> null
    }
    val data by produceState<LoadedBytes?>(initial?.let(::LoadedBytes), attempt) {
        if (initial != null) return@produceState
        value = null
        val fetch = image.fetch
        value = if (fetch != null) {
            when (val result = fetch()) {
                is FileDownload.Ready -> LoadedBytes(result.bytes)
                is FileDownload.Failed -> LoadedBytes(null, fileProblemWords(result.problem))
            }
        } else {
            val bytes = if (maxEdge == INLINE_EDGE) withTimeoutOrNull(INLINE_IMAGE_LOAD_TIMEOUT) { image.source?.let { load(it) } }
                else image.source?.let { load(it) }
            LoadedBytes(bytes)
        }
    }
    val picture = data?.bytes?.let { rememberAttachmentPicture(it, maxEdge) }
    return PictureFrame(image, data, picture) { attempt++ }
}

/** Keep the displayed decoder alive until the next gallery image is ready, including animated images. */
@Composable
private fun rememberPictureTransition(
    image: ViewerImage,
    maxEdge: Int,
    canLoad: Boolean,
    retainPrevious: Boolean,
    load: suspend (String) -> ByteArray? = LocalMediaLoader.current,
): Pair<PictureFrame?, PictureFrame?> {
    var presented by remember { mutableStateOf<ViewerImage?>(null) }
    val sameSourceRefresh = presented != null && presented?.source != null &&
        presented?.source == image.source && presented?.frameKey != image.frameKey
    val keepPrevious = retainPrevious || sameSourceRefresh
    val previous = presented?.takeIf { keepPrevious && canLoad && it.frameKey != image.frameKey }
    var selected: PictureFrame? = null
    var fallback: PictureFrame? = null
    if (canLoad) {
        for (request in listOfNotNull(previous, image)) {
            val frame = key(request.frameKey) { rememberPictureFrame(request, maxEdge, load) }
            if (request === image) selected = frame else fallback = frame
        }
    }
    if (selected?.loading != true) {
        if (selected?.painter != null) {
            if (retainPrevious || image.source != null) SideEffect { presented = image }
        } else if (presented != null) {
            SideEffect { presented = null }
        }
    }
    // A completed error needs its own error/retry UI, even if the previous path was identical.
    val useFallback = fallback?.painter != null && selected?.loading == true
    return selected to if (useFallback) fallback else selected
}

internal class AttachmentPicture(val painter: Painter?, val decoding: Boolean)

@Composable
private fun rememberAttachmentPicture(bytes: ByteArray, maxEdge: Int): AttachmentPicture {
    rememberGifPicture(bytes, maxEdge)?.let { return it }
    val decoded = rememberDecodedImage(bytes, maxEdge)
    val painter = decoded.bitmap?.let { bitmap -> remember(bitmap) { BitmapPainter(bitmap) } }
    return AttachmentPicture(painter, decoded.decoding)
}

@Composable
internal expect fun rememberGifPicture(bytes: ByteArray, maxEdge: Int): AttachmentPicture?

/** History and replies don't always carry an extension ("Image"); sniff one so other apps open the file. */
internal fun String.withImageExtension(bytes: ByteArray): String {
    if ('.' in this) return this
    val ext = when {
        bytes.size > 3 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() -> "png"
        bytes.size > 3 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() -> "gif"
        bytes.size > 11 && bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() -> "webp"
        else -> "jpg"
    }
    return "$this.$ext"
}

/** Long edge of a reply's inline picture: sharp on a phone, light on memory. */
private const val INLINE_EDGE = 1280

/** Long edge in the viewer, enough to zoom into text. */
private const val VIEWER_EDGE = 3072
