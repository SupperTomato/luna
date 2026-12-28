package dev.hermeskotlin.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.media.DelimitedTable
import dev.hermeskotlin.core.media.FileText
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.core.media.GatewayFileKind
import dev.hermeskotlin.core.media.parseDelimited
import dev.hermeskotlin.core.media.prettyJson
import dev.hermeskotlin.designsystem.LocalDesignWords
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.CodeView
import dev.hermeskotlin.designsystem.components.HorizontalScrollbar
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LocalFileLinks
import dev.hermeskotlin.designsystem.components.LocalMarkdownPictures
import dev.hermeskotlin.designsystem.components.MarkdownPicture
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.SegmentedControl
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.VerticalScrollbar
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.horizon
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.BookOpen
import dev.hermeskotlin.designsystem.icons.Braces
import dev.hermeskotlin.designsystem.icons.Check
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.File
import dev.hermeskotlin.designsystem.icons.FileAudio
import dev.hermeskotlin.designsystem.icons.FileCode
import dev.hermeskotlin.designsystem.icons.FileImage
import dev.hermeskotlin.designsystem.icons.FileSpreadsheet
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.FileVideo
import dev.hermeskotlin.designsystem.icons.FileWarning
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.WrapText
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.tintAmber
import dev.hermeskotlin.designsystem.tintLilac
import dev.hermeskotlin.designsystem.tintMint
import dev.hermeskotlin.designsystem.tintPeriwinkle
import dev.hermeskotlin.designsystem.tintRose
import dev.hermeskotlin.designsystem.tintSilver
import dev.hermeskotlin.designsystem.tintSky
import dev.hermeskotlin.designsystem.title
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.clearOfWindowControls
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.PageBack
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.PageTitle
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.shareIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Where a file preview stands: loading, its text, or why it can't be shown. */
sealed interface FileLoad {
    data object Loading : FileLoad

    data class Ready(val text: FileText) : FileLoad

    data class Failed(val problem: FileProblem) : FileLoad {
        /** Words already written elsewhere, shown as they are. */
        constructor(message: String) : this(FileProblem.Said(message))
    }

    /** A PDF fetched whole and opened: its pages, drawn as they scroll near. */
    class Pdf internal constructor(internal val pages: PdfPages) : FileLoad
}

/** A linked file's whole bytes for Save and Share, or why the gateway wouldn't hand them over. */
sealed interface FileDownload {
    class Ready(val bytes: ByteArray) : FileDownload

    data class Failed(val problem: FileProblem) : FileDownload {
        /** Words already written elsewhere, shown as they are. */
        constructor(message: String) : this(FileProblem.Said(message))
    }
}

/** Why a file or widget can't be shown; [fileProblemText] puts it into words. */
sealed interface FileProblem {
    /** Words from elsewhere (the gateway's own reason, another screen's), shown as they are. */
    data class Said(val text: String) : FileProblem

    /** The gateway refused for a [reason] it gave. */
    data class Refused(val reason: String) : FileProblem

    data object NotConnected : FileProblem
    data object Missing : FileProblem
    data object Private : FileProblem
    data object TooLargeToPreview : FileProblem
    data object TooLargeToHandOver : FileProblem
    data object SignInAgain : FileProblem
    data object Busy : FileProblem
    data object Unreachable : FileProblem
    data object CouldNotOpen : FileProblem
    data object PdfLocked : FileProblem
    data object PdfBroken : FileProblem
    data object PdfNoRoom : FileProblem
    data object PdfDesktopLimit : FileProblem
    data object HtmlEncoding : FileProblem
    data object WidgetNotHtml : FileProblem
    data object WidgetTooBig : FileProblem
    data object WidgetEmpty : FileProblem
    data object WidgetSlow : FileProblem
    data object WidgetUnreadable : FileProblem
    data object WidgetNotLoaded : FileProblem
    data object WidgetNotFetched : FileProblem
}

private fun FileProblem.resource(): Pair<StringResource, String?>? = when (this) {
    is FileProblem.Said -> null
    is FileProblem.Refused -> Res.string.chat_file_refused to reason.trimEnd('.')
    FileProblem.NotConnected -> Res.string.chat_file_not_connected to null
    FileProblem.Missing -> Res.string.chat_file_missing to null
    FileProblem.Private -> Res.string.chat_file_private to null
    FileProblem.TooLargeToPreview -> Res.string.chat_file_too_large_preview to null
    FileProblem.TooLargeToHandOver -> Res.string.chat_file_too_large_whole to null
    FileProblem.SignInAgain -> Res.string.chat_file_sign_in to null
    FileProblem.Busy -> Res.string.chat_file_busy to null
    FileProblem.Unreachable -> Res.string.chat_file_unreachable to null
    FileProblem.CouldNotOpen -> Res.string.chat_file_could_not_open to null
    FileProblem.PdfLocked -> Res.string.chat_pdf_locked to null
    FileProblem.PdfBroken -> Res.string.chat_pdf_broken to null
    FileProblem.PdfNoRoom -> Res.string.chat_pdf_no_room to null
    FileProblem.PdfDesktopLimit -> Res.string.chat_pdf_desktop_limit to null
    FileProblem.HtmlEncoding -> Res.string.chat_html_encoding to null
    FileProblem.WidgetNotHtml -> Res.string.chat_widget_not_html to null
    FileProblem.WidgetTooBig -> Res.string.chat_widget_too_big to null
    FileProblem.WidgetEmpty -> Res.string.chat_widget_empty to null
    FileProblem.WidgetSlow -> Res.string.chat_widget_slow to null
    FileProblem.WidgetUnreadable -> Res.string.chat_widget_unreadable to null
    FileProblem.WidgetNotLoaded -> Res.string.chat_widget_not_loaded to null
    FileProblem.WidgetNotFetched -> Res.string.chat_widget_not_fetched to null
}

/** [problem] in the words the viewer shows. */
@Composable
internal fun fileProblemText(problem: FileProblem): String {
    val (res, arg) = problem.resource() ?: return (problem as FileProblem.Said).text
    return if (arg != null) stringResource(res, arg) else stringResource(res)
}

/** The same, for a notice set from a coroutine. */
internal suspend fun fileProblemWords(problem: FileProblem): String {
    val (res, arg) = problem.resource() ?: return (problem as FileProblem.Said).text
    return if (arg != null) getString(res, arg) else getString(res)
}

/**
 * A file on the gateway that a reply linked to, opened full screen over the chat: Markdown rendered, JSON
 * indented, CSV and TSV as a table, code and text with line numbers, scrolled both ways, a PDF's pages.
 * Save and Share fetch the whole file; a text preview only reads the start the gateway hands out, while
 * a PDF is fetched whole once and kept for them. A file with nothing to show (an archive, a file the
 * gateway calls binary) gets Save and Share buttons. A link in a Markdown file to another file opens it
 * here, relative ones against the file's folder; Back goes back to the file before, and closes the viewer
 * from the first one.
 */
@Composable
internal fun FileViewer(
    file: GatewayFile?,
    onDismiss: () -> Unit,
    load: suspend (GatewayFile) -> FileLoad,
    download: suspend (GatewayFile) -> FileDownload,
    /** Drawn in place, in the desktop's rail beside the chat, rather than over it. */
    docked: Boolean = false,
    /** Given, a text file gets Edit and Save, written back to the gateway. */
    saver: FileSaver? = null,
) {
    if (file == null) return
    // The files opened from links, the one from the reply first.
    var stack by rememberSaveable(file, stateSaver = StackSaver) { mutableStateOf(listOf(file)) }
    var picture by remember(file) { mutableStateOf<ViewerImage?>(null) }
    // Each page's scroll position, kept while a file it linked to is open on top of it.
    val pages = rememberSaveableStateHolder()
    // What the files below the top one showed, so Back finds a page as tall as it was and its scroll fits.
    val loaded = remember(file) { mutableMapOf<GatewayFile, FileLoad>() }
    val scope = rememberCoroutineScope()
    val pictures = remember(file) { LinkedPictures(scope) }
    fun pageKey(index: Int) = "$index|${stack[index].path}"
    fun back() {
        if (stack.size > 1) {
            pages.removeState(pageKey(stack.lastIndex))
            stack = stack.dropLast(1)
        } else {
            onDismiss()
        }
    }
    val page = @Composable {
        val top = stack.last()
        pages.SaveableStateProvider(pageKey(stack.lastIndex)) {
            FileViewerPage(
                top,
                onDismiss = { back() },
                load = { linked -> load(linked).also { if (it is FileLoad.Ready) loaded[linked] = it } },
                download = download,
                preset = loaded[top],
                onSaved = { loaded[top] = FileLoad.Ready(it) },
                canGoBack = stack.size > 1,
                onOpenFile = { linked ->
                    when {
                        // A link to a line of this same file: rendered Markdown has no lines to go to.
                        linked.path == top.path -> Unit
                        // A picture opens in the picture viewer, like one linked from a reply.
                        linked.kind == GatewayFileKind.Image -> picture = ViewerImage(linked.name, fetch = { download(linked) })
                        else -> stack = stack + linked
                    }
                },
                onOpenPicture = { picture = it },
                pictures = pictures,
                saver = saver,
            )
        }
    }
    // Docked, Esc steps back as the dialog's Back does: to the file below, then the rail closes.
    // On the back stack, so a rail opened after a sidebar page closes before it.
    PlatformBackHandler(enabled = docked) { back() }
    if (docked) page() else Dialog(onDismissRequest = { back() }, properties = fullScreenDialogProperties()) { page() }
    picture?.let { ImageViewer(it, onDismiss = { picture = null }) }
}

/** A gateway file a link opened: a picture in the picture viewer, anything else in [FileViewer]. */
@Composable
internal fun GatewayFileViewer(
    file: GatewayFile?,
    onDismiss: () -> Unit,
    load: suspend (GatewayFile) -> FileLoad,
    download: suspend (GatewayFile) -> FileDownload,
    /** Given, a text file gets Edit and Save, written back to the gateway. */
    saver: FileSaver? = null,
) {
    if (file?.kind == GatewayFileKind.Image) {
        val image = remember(file) { ViewerImage(file.name, fetch = { download(file) }) }
        ImageViewer(image, onDismiss)
    } else {
        FileViewer(file, onDismiss, load, download, saver = saver)
    }
}

/**
 * The viewer's page, apart from its window, so previews can draw it; [preset] skips loading for screenshots.
 * [onOpenFile] gets a gateway file a link in the text points at; [onOpenPicture] a picture shown in it.
 */
@Composable
internal fun FileViewerPage(
    file: GatewayFile,
    onDismiss: () -> Unit,
    load: suspend (GatewayFile) -> FileLoad,
    download: suspend (GatewayFile) -> FileDownload,
    preset: FileLoad? = null,
    onSaved: (FileText) -> Unit = {},
    canGoBack: Boolean = false,
    onOpenFile: (GatewayFile) -> Unit = {},
    onOpenPicture: (ViewerImage) -> Unit = {},
    pictures: LinkedPictures? = null,
    openPdf: suspend (ByteArray) -> PdfOpen = rememberPdfOpener(),
    /** Words for the line under the name, where a gateway path would be wrong: a copy on this phone. */
    subtitle: String? = null,
    /** Given, the page hands the file to another app instead of offering Save again: it is saved already. */
    onOpenExternal: (() -> Unit)? = null,
    /** Given, a text file gets Edit and Save, written back to the gateway. */
    saver: FileSaver? = null,
    /**
     * Given, a delivered .html file runs as a page in the isolated widget WebView (upstream #751): the whole file,
     * fetched by this, up to [HTML_PREVIEW_BYTES] of strict UTF-8; Source, Save and Share stay.
     */
    htmlPreview: (suspend (GatewayFile) -> FileDownload)? = null,
) {
    val kind = file.kind
    // A PDF's or a running page's whole bytes once fetched, so Save and Share don't fetch them again.
    val whole = kind == GatewayFileKind.Pdf || htmlPreview != null
    var fetched by remember(file) { mutableStateOf<ByteArray?>(null) }
    val result by produceState(preset ?: if (kind.previewable || htmlPreview != null) FileLoad.Loading else null, file, preset) {
        if (preset != null || !kind.previewable && htmlPreview == null) return@produceState
        if (!whole) {
            value = load(file)
            return@produceState
        }
        val got = (htmlPreview ?: download)(file)
        if (got is FileDownload.Failed) {
            value = FileLoad.Failed(got.problem)
            return@produceState
        }
        fetched = (got as FileDownload.Ready).bytes
        if (htmlPreview != null) {
            value = withContext(Dispatchers.Default) { attachmentHtml(got.bytes) }
            return@produceState
        }
        // Platform openers own cancellation cleanup; an opened document closes with this page.
        when (val opened = openPdf(got.bytes)) {
            is PdfOpen.Failed -> value = FileLoad.Failed(opened.problem)
            is PdfOpen.Ready -> {
                if (!isActive) {
                    opened.pages.close()
                    return@produceState
                }
                value = FileLoad.Pdf(opened.pages)
                awaitDispose { opened.pages.close() }
            }
        }
    }
    val pdf = result as? FileLoad.Pdf
    // Save and Share wait for the PDF or page the preview is already fetching, rather than fetch it a second time.
    val fetching = whole && result == FileLoad.Loading
    var wrap by remember(file) { mutableStateOf(false) }
    // A running page keeps Source or Preview across a rotation: rebuilding it would run its script again.
    var raw by if (htmlPreview != null) rememberSaveable(file) { mutableStateOf(false) } else remember(file) { mutableStateOf(false) }
    // Why the page couldn't run (an old WebView): said above it, and the page is drawn without its script instead.
    var htmlFailure by remember(file) { mutableStateOf<String?>(null) }
    val actions = rememberMediaActions()
    val scope = rememberCoroutineScope()
    var busy by remember(file) { mutableStateOf(false) }
    var notice by remember(file) { mutableStateOf<Notice?>(null) }
    val editor = rememberFileEditor(file, saver) { words, error -> notice = Notice(words, error) }
    // Back from a linked page must show the last successful save, not the original download.
    editor.saved?.let { saved -> androidx.compose.runtime.SideEffect { onSaved(saved) } }
    // After a save, the text as saved: what the gateway's file now holds.
    val ready = editor.saved ?: (result as? FileLoad.Ready)?.text?.takeUnless { it.binary }
    val clipboard = LocalClipboard.current
    var copied by remember(file) { mutableStateOf(false) }
    val html = htmlPreview != null && htmlFailure == null && ready?.truncated == false

    fun withBytes(action: suspend (ByteArray) -> Unit) {
        if (busy || fetching) return
        notice = null
        busy = true
        scope.launch {
            try {
                when (val result = fetched?.let { FileDownload.Ready(it) } ?: download(file)) {
                    is FileDownload.Ready -> action(result.bytes)
                    is FileDownload.Failed -> notice = Notice(getString(Res.string.chat_file_get_failed, file.name, fileProblemWords(result.problem)), error = true)
                }
            } finally {
                busy = false
            }
        }
    }

    fun save() = withBytes { notice = Notice(actions.save(it, file.name)) }

    fun share() = withBytes { bytes ->
        notice = actions.shareFailure(bytes, file.name)?.let { Notice(it, error = true) }
    }

    val drawn = kind == GatewayFileKind.Markdown || kind == GatewayFileKind.Table || kind == GatewayFileKind.Html || kind == GatewayFileKind.Svg
    // A file with two sides to it: drawn (or indented, for JSON) and as written.
    val twoSided = drawn || kind == GatewayFileKind.Json
    val textual = ready != null && !drawn || ready != null && raw

    // The page goes from edge to edge; each part of it keeps its words clear of the window's bars by itself.
    val bars = WindowInsets.safeDrawing
    Column(Modifier.fillMaxSize().background(Theme[colors][background])) {
        Column(Modifier.windowInsetsPadding(bars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(bottom = 8.dp)) {
            Row(
                // Full screen on the desktop it's in the title bar's row: Back and Open in app stay clear of its buttons.
                Modifier.fillMaxWidth().clearOfWindowControls().padding(start = 4.dp, end = 8.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (canGoBack) PageBack { editor.leave(onDismiss) }
                else IconButton(Glyphs.X, contentDescription = stringResource(Res.string.chat_close), onClick = { editor.leave(onDismiss) })
                PageTitle(file.name, Theme[typography][title], maxLines = 2, Modifier.weight(1f).padding(horizontal = 4.dp))
                if (busy || fetching) {
                    // As wide as the two buttons it stands in for, so the name beside it keeps still.
                    Box(Modifier.size(MinTouchTarget * 2, MinTouchTarget), contentAlignment = Alignment.Center) { Spinner(Modifier.size(18.dp)) }
                } else {
                    if (onOpenExternal != null) {
                        IconButton(Glyphs.ExternalLink, contentDescription = stringResource(Res.string.chat_open_in_app), onClick = onOpenExternal)
                    } else {
                        IconButton(Glyphs.Download, contentDescription = stringResource(Res.string.chat_save_named, file.name), onClick = { save() })
                    }
                    IconButton(shareIcon, contentDescription = shareNamed(file.name), onClick = { share() })
                }
            }
            Text(
                subtitle ?: listOfNotNull(
                    fileFacts(file.name, ready?.byteSize ?: fetched?.size?.toLong()),
                    pdf?.pages?.aspects?.size?.let { pluralStringResource(Res.plurals.chat_pdf_pages, it, it) },
                    file.line?.let { stringResource(Res.string.chat_file_line, it) },
                    file.folder.ifEmpty { "/" },
                ).joinToString(", "),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = PageGutter, end = PageGutter, top = 2.dp),
            )
            htmlFailure?.let { NoticeLine(Notice(it, error = true)) }
            notice?.let { NoticeLine(it) }
            if (ready?.truncated == true) {
                val shownBytes = remember(ready) { ready.text.encodeToByteArray().size.toLong() }
                NoticeLine(Notice(stringResource(Res.string.chat_file_showing_first, formatBytes(shownBytes), formatBytes(ready.byteSize))))
            }
        }

        // The foot takes the window's lower bar with it; without one the page itself keeps clear of that bar.
        val sides = if (ready != null) WindowInsetsSides.Horizontal else WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
        Box(Modifier.fillMaxWidth().weight(1f).windowInsetsPadding(bars.only(sides))) {
            AnimatedContent(result, transitionSpec = { fadeIn() togetherWith fadeOut() }, contentKey = { it?.let { r -> r::class } }) { state ->
                when {
                    state == FileLoad.Loading -> LinesSkeleton()
                    state is FileLoad.Pdf -> PdfDocumentView(state.pages, Modifier.fillMaxSize())
                    // A PDF that came but won't open (a password, damage) can still go to an app that reads it.
                    state is FileLoad.Failed -> {
                        // Over the page's own 2 MiB cap the file is still whole on the gateway: Save and Share fetch it.
                        val overLimit = htmlPreview != null && state.problem == FileProblem.TooLargeToPreview
                        Unavailable(
                            file,
                            kind,
                            if (overLimit) stringResource(Res.string.chat_html_limit) else fileProblemText(state.problem),
                            onSave = { save() },
                            onShare = ({ share() }).takeIf { fetched != null || overLimit },
                        )
                    }
                    ready == null -> Unavailable(file, kind, null, onSave = { save() }, onShare = { share() })
                    html && !raw && !editor.editing -> WidgetWebView(
                        ready.text, rememberWidgetTheme(), file.name, Modifier.fillMaxSize(),
                        onReport = {}, onFailure = { htmlFailure = it },
                    )
                    else -> {
                        val shown = rememberLinkedPictures(file, pictures, download, onOpenPicture)
                        val onLink by rememberUpdatedState(onOpenFile)
                        val links = remember(file) { { link: String -> file.resolve(link)?.let { onLink(it) }; Unit } }
                        CompositionLocalProvider(
                            LocalFileLinks provides links,
                            LocalMarkdownPictures provides shown,
                        ) {
                            if (editor.editing) FileEditorField(editor, file.name) else FileBody(file, kind, ready, raw = raw, wrap = wrap)
                        }
                    }
                }
            }
        }

        // What the text can do stands at the foot, in reach of a thumb: seen as drawn or as written, wrapped, copied, edited.
        if (ready != null) Row(
            Modifier.fillMaxWidth().horizon(rise = FootRise)
                .windowInsetsPadding(bars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(start = PageCardSide, end = if (editor.editing) PageCardSide else 8.dp, top = FootRise + 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (editor.editing) {
                FileEditToolbar(editor)
            } else {
                // The switch takes the room the buttons leave: it fills its width and would push them off screen.
                if (twoSided) {
                    val source = stringResource(Res.string.chat_file_source)
                    // One word for the drawn side of every file that has this switch, against Source.
                    val shown = stringResource(Res.string.chat_file_preview)
                    SegmentedControl(
                        options = listOf(false, true),
                        selected = raw,
                        onSelect = { raw = it },
                        optionLabel = { if (it) source else shown },
                        modifier = Modifier.weight(1f).padding(end = 4.dp),
                    )
                } else {
                    // With no switch there's room to say it in words.
                    Chip(stringResource(Res.string.chat_file_wrap), selected = wrap, onClick = { wrap = !wrap }, neutral = true)
                    Spacer(Modifier.weight(1f))
                }
                if (textual && twoSided) {
                    IconButton(
                        Glyphs.WrapText,
                        contentDescription = stringResource(if (wrap) Res.string.chat_file_no_wrap else Res.string.chat_file_wrap),
                        onClick = { wrap = !wrap },
                        tint = Theme[colors][if (wrap) textColor else textSecondary],
                        containerColor = if (wrap) Theme[colors][surface3] else Color.Transparent,
                    )
                }
                IconButton(
                    if (copied) Glyphs.Check else Glyphs.Copy,
                    contentDescription = stringResource(Res.string.chat_file_copy_text),
                    onClick = {
                        scope.launch {
                            val clip = clipFor(ready)
                            // A clip is sent whole through the system; a failed one mustn't take the app down.
                            try {
                                clipboard.setClipEntry(plainTextClipEntry(clip.text))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                notice = Notice(getString(Res.string.chat_file_copy_failed), error = true)
                                return@launch
                            }
                            clip.note?.let { notice = Notice(clipNoteWords(it)) }
                            copied = true
                            kotlinx.coroutines.delay(1_500)
                            copied = false
                        }
                    },
                    tint = Theme[colors][if (copied) textColor else textSecondary],
                )
                FileEditButton(editor, ready)
            }
        }
    }
    FileEditDialogs(editor, file.name)
}

/** The horizon over a row of tools is flatter than a sheet's: the row is low, and the page above it needs the room. */
internal val FootRise = 10.dp

/** A page of text on its way: a few lines of uneven length, fainter as they go. */
@Composable
internal fun LinesSkeleton() {
    val loading = LocalDesignWords.current.loading
    Column(
        Modifier.fillMaxSize().clipToBounds().padding(horizontal = PageGutter, vertical = 14.dp).semantics(mergeDescendants = true) { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LINES_ON_THEIR_WAY.forEachIndexed { at, length ->
            Skeleton(Modifier.fillMaxWidth(length).height(11.dp).alpha(1f - at * 0.08f), CircleShape)
        }
    }
}

private val LINES_ON_THEIR_WAY = listOf(0.62f, 0.94f, 0.88f, 0.97f, 0.41f, 0.9f, 0.83f, 0.95f, 0.56f)

/**
 * The pictures a viewer's Markdown files show, fetched and decoded once while it's open: the library asks for
 * a picture from more than one place (in the line, then as a block of its own once it's taller than one), and
 * Back to a file shouldn't fetch its pictures again.
 */
internal class LinkedPictures(private val scope: CoroutineScope) {
    sealed interface Entry {
        data object Loading : Entry

        class Ready(val bitmap: ImageBitmap, val bytes: ByteArray) : Entry

        data object Failed : Entry
    }

    private val entries = mutableStateMapOf<GatewayFile, Entry>()

    operator fun get(file: GatewayFile): Entry? = entries[file]

    /** Starts fetching [file] unless it's already fetched or on its way. */
    fun request(file: GatewayFile, download: suspend (GatewayFile) -> FileDownload) {
        if (file in entries) return
        entries[file] = Entry.Loading
        scope.launch {
            entries[file] = when (val result = download(file)) {
                is FileDownload.Ready -> withContext(Dispatchers.Default) { decodeImageBitmap(result.bytes, PICTURE_EDGE) }
                    ?.let { Entry.Ready(it, result.bytes) } ?: Entry.Failed
                is FileDownload.Failed -> Entry.Failed
            }
        }
    }
}

/** Shows the pictures a Markdown file links to (`![chart](chart.png)`, relative to its folder) from [cache]. */
@Composable
private fun rememberLinkedPictures(
    file: GatewayFile,
    cache: LinkedPictures?,
    download: suspend (GatewayFile) -> FileDownload,
    onOpen: (ViewerImage) -> Unit,
): @Composable (String) -> MarkdownPicture? {
    val scope = rememberCoroutineScope()
    val pictures = cache ?: remember { LinkedPictures(scope) }
    val fetch by rememberUpdatedState(download)
    val open by rememberUpdatedState(onOpen)
    return remember(file, pictures) {
        { link ->
            val target = remember(link) { file.resolve(link)?.takeIf { it.kind == GatewayFileKind.Image } }
            if (target == null) {
                null
            } else {
                LaunchedEffect(target) { pictures.request(target) { fetch(it) } }
                when (val entry = pictures[target]) {
                    null, LinkedPictures.Entry.Loading -> MarkdownPicture.Loading
                    LinkedPictures.Entry.Failed -> MarkdownPicture.Failed
                    is LinkedPictures.Entry.Ready -> remember(entry) {
                        MarkdownPicture.Ready(entry.bitmap) { open(ViewerImage(target.name, bytes = entry.bytes)) }
                    }
                }
            }
        }
    }
}

/** The viewer's files as paths and lines, so the stack outlives a recreated activity. */
private val StackSaver = listSaver<List<GatewayFile>, Any>(
    save = { stack -> stack.flatMap { listOf(it.path, it.line ?: 0) } },
    restore = { saved -> saved.chunked(2).map { (path, line) -> GatewayFile(path as String, (line as Int).takeIf { it > 0 }) } },
)

/** A picture in a Markdown file is decoded at most this many pixels on a side: wider than the screen, never a whole photo. */
private const val PICTURE_EDGE = 1600

@Composable
private fun FileBody(file: GatewayFile, kind: GatewayFileKind, text: FileText, raw: Boolean, wrap: Boolean) {
    // A drawing is drawn as an image on white, in the same script-less, offline browser as a page.
    if (kind == GatewayFileKind.Svg && !raw) {
        val drawing = remember(text.text) { svgDocument(text.text) }
        if (HtmlBody(drawing, rememberWidgetTheme(), Modifier.fillMaxSize().background(Color.White))) return
    }
    // An HTML file is a page. Where the platform has no browser to draw it with, it keeps its source.
    if (kind == GatewayFileKind.Html && !raw) {
        if (HtmlBody(text.text, rememberWidgetTheme(), Modifier.fillMaxSize())) return
    }
    when {
        // Rendered Markdown reads as a page of a book: on the page's margins, its lines no longer than a reply's.
        kind == GatewayFileKind.Markdown && !raw ->
            Column(Modifier.fillMaxSize().verticalScrollWithBar(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.widthIn(max = READING_WIDTH).fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 6.dp, bottom = 28.dp)) {
                    SelectionContainer { MarkdownText(text.text) }
                }
            }
        kind == GatewayFileKind.Table && !raw -> {
            val delimiter = if (file.extension == "tsv") '\t' else ','
            val table = remember(text) { parseDelimited(text.text, delimiter, truncated = text.truncated) }
            DataTable(table, Modifier.fillMaxSize())
        }
        else -> {
            // Indented off the main thread: parsing the whole 512 KB preview would stall a frame or more.
            val formatting = kind == GatewayFileKind.Json && !text.truncated
            val pretty by produceState<Pair<FileText, String?>?>(null, text, formatting) {
                value = if (formatting) text to withContext(Dispatchers.Default) { prettyJson(text.text) } else null
            }
            val indented = pretty?.takeIf { it.first == text }?.second
            val shown = if (!raw && indented != null) indented else text.text
            CodeView(
                shown,
                language = text.language ?: languageOf(file),
                modifier = Modifier.fillMaxSize(),
                focusLine = file.line.takeIf { shown === text.text },
                wrap = wrap,
            )
        }
    }
}

/**
 * A CSV or TSV file as a book sets a table: the first row's names over a rule, the rows under it with air and no lines, and
 * a column of figures level at its right. Columns are as wide as their cells (within reason); where they don't all fit, the
 * side that has more goes dark.
 */
@Composable
private fun DataTable(table: DelimitedTable, modifier: Modifier) {
    if (table.rows.isEmpty()) {
        Text(
            stringResource(Res.string.chat_file_empty),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textTertiary],
            modifier = modifier.padding(horizontal = PageGutter, vertical = 14.dp),
        )
        return
    }
    val style = Theme[typography][bodySmall].copy(color = Theme[colors][textColor], fontFeatureSettings = "tnum")
    val headerStyle = Theme[typography][label].copy(color = Theme[colors][textSecondary])
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val charWidth = remember(style, density) { with(density) { measurer.measure("Ab0-.Mw1 x", style).size.width.toDp() / 10 } }
    val widths: List<Dp> = remember(table, charWidth) {
        (0 until table.columns).map { column ->
            val longest = table.rows.take(200).maxOf { it.getOrNull(column)?.length ?: 0 }
            charWidth * longest.coerceIn(3, 32) * 1.2f + 24.dp
        }
    }
    val figures = remember(table) { figureColumns(table) }
    val numberWidth = charWidth * table.rows.size.toString().length + 28.dp
    val sideways = rememberScrollState()
    val list = rememberLazyListState()
    Column(modifier) {
        // On the desktop: bars down the right and along the bottom to move about a big file by, and cells to
        // select and copy, the row numbers left out.
        Box(Modifier.weight(1f)) {
            Box(Modifier.fillMaxSize().fadeWhereMore(sideways, sideways = true).horizontalScroll(sideways)) {
                CopyableOnDesktop {
                    // The column names stay above the rows that scroll, and move sideways with them.
                    Column(Modifier.width(numberWidth + widths.fold(0.dp) { sum, w -> sum + w } + PageCardSide)) {
                        DataRow(table.rows.first(), number = "", numberWidth, widths, figures, headerStyle, lines = 2)
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Theme[colors][stroke]))
                        LazyColumn(Modifier.fillMaxWidth(), state = list, contentPadding = PaddingValues(vertical = 4.dp)) {
                            items(table.rows.size - 1) { at ->
                                val index = at + 1
                                DataRow(table.rows[index], number = index.toString(), numberWidth, widths, figures, style, lines = 3)
                            }
                        }
                    }
                }
            }
            if (isDesktop) {
                VerticalScrollbar(list, Modifier.align(Alignment.TopEnd).fillMaxHeight())
                HorizontalScrollbar(sideways, Modifier.align(Alignment.BottomStart).fillMaxWidth())
            }
        }
        Text(
            listOfNotNull(
                pluralStringResource(Res.plurals.chat_table_rows, table.rows.size - 1, table.rows.size - 1),
                pluralStringResource(Res.plurals.chat_table_columns, table.columns, table.columns),
                if (table.more) stringResource(Res.string.chat_table_more) else null,
            ).joinToString(", "),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textTertiary],
            modifier = Modifier.padding(horizontal = PageGutter, vertical = 8.dp),
        )
    }
}

/** One line of the table: its [number], out of a selection's way, then its cells at their columns' [widths]. */
@Composable
private fun DataRow(cells: List<String>, number: String, numberWidth: Dp, widths: List<Dp>, figures: Set<Int>, style: TextStyle, lines: Int) {
    // Names of one line and of two stand on the rule under them alike.
    Row(Modifier.fillMaxWidth(), verticalAlignment = if (number.isEmpty()) Alignment.Bottom else Alignment.Top) {
        DisableSelection {
            Text(
                number,
                style = Theme[typography][caption].copy(textAlign = TextAlign.End),
                color = Theme[colors][textMuted],
                modifier = Modifier.width(numberWidth).padding(start = 12.dp, end = 8.dp, top = 9.dp, bottom = 8.dp),
            )
        }
        widths.forEachIndexed { column, width ->
            Text(
                cells.getOrNull(column).orEmpty(),
                style = if (column in figures) style.copy(textAlign = TextAlign.End) else style,
                maxLines = lines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(width).padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
    }
}

/** The columns of [table] that hold nothing but figures under their name, by their place: they are set level at the right. */
internal fun figureColumns(table: DelimitedTable): Set<Int> = (0 until table.columns).filterTo(mutableSetOf()) { column ->
    val cells = table.rows.drop(1).take(200).mapNotNull { row -> row.getOrNull(column)?.trim()?.takeIf { it.isNotEmpty() } }
    cells.isNotEmpty() && cells.all(FIGURE::matches)
}

/** A number as people write them: a sign, a currency before it or a unit of up to three letters after, any grouping. */
private val FIGURE = Regex("""[-+−]?\s?[€£¥$]?\s?[-+−]?\d[\d\s.,'’]*([%‰°€£¥$]|[A-Za-z]{1,3})?""")

/** No preview: why, and Save / Share so the file can still be had. It scrolls where a short window can't hold it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Unavailable(file: GatewayFile, kind: GatewayFileKind, error: String?, onSave: () -> Unit, onShare: (() -> Unit)? = null) {
    val actions: (@Composable () -> Unit)? = onShare?.let { share ->
        @Composable {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(stringResource(Res.string.chat_save), onClick = onSave, leadingIcon = Glyphs.Download)
                Button(shareText(), onClick = share, leadingIcon = shareIcon, variant = ButtonVariant.Secondary)
            }
        }
    }
    EmptyState(
        icon = if (error != null) Glyphs.FileWarning else kindIcon(kind),
        title = when {
            error != null -> stringResource(Res.string.chat_file_open_failed, file.name)
            file.extension.isEmpty() -> stringResource(Res.string.chat_file_no_preview)
            else -> stringResource(Res.string.chat_file_no_preview_type, file.extension.uppercase())
        },
        body = error ?: stringResource(if (isDesktop) Res.string.chat_file_save_hint_desktop else Res.string.chat_file_save_hint),
        error = error != null,
        action = actions,
    )
}

private class Notice(val text: String, val error: Boolean = false)

/** What came of the last thing done with the file, or what isn't shown of it: a line of words under what the file is. */
@Composable
private fun NoticeLine(notice: Notice) = Text(
    notice.text,
    style = Theme[typography][bodySmall],
    color = Theme[colors][if (notice.error) danger else textColor],
    modifier = Modifier.padding(start = PageGutter, end = PageGutter, top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
)

/** A kind of file's category tint, for its icon: text periwinkle, code mint, tables sky, PDFs rose and so on. */
@Composable
internal fun kindTint(kind: GatewayFileKind): Color = Theme[colors][
    when (kind) {
        GatewayFileKind.Markdown, GatewayFileKind.Text -> tintPeriwinkle
        GatewayFileKind.Json, GatewayFileKind.Code -> tintMint
        GatewayFileKind.Table -> tintSky
        GatewayFileKind.Html, GatewayFileKind.Svg, GatewayFileKind.Image -> tintLilac
        GatewayFileKind.Pdf, GatewayFileKind.Video -> tintRose
        GatewayFileKind.Audio -> tintAmber
        GatewayFileKind.Other -> tintSilver
    },
]

internal fun kindIcon(kind: GatewayFileKind): ImageVector = when (kind) {
    GatewayFileKind.Markdown, GatewayFileKind.Text -> Glyphs.FileText
    GatewayFileKind.Json -> Glyphs.Braces
    GatewayFileKind.Table -> Glyphs.FileSpreadsheet
    GatewayFileKind.Code -> Glyphs.FileCode
    GatewayFileKind.Html -> Glyphs.Globe
    GatewayFileKind.Svg -> Glyphs.FileImage
    GatewayFileKind.Image -> Glyphs.FileImage
    GatewayFileKind.Pdf -> Glyphs.BookOpen
    GatewayFileKind.Audio -> Glyphs.FileAudio
    GatewayFileKind.Video -> Glyphs.FileVideo
    GatewayFileKind.Other -> Glyphs.File
}

/** The highlighter's name for a file the gateway gave no language for. */
private fun languageOf(file: GatewayFile): String? = when (file.kind) {
    GatewayFileKind.Json -> "json"
    GatewayFileKind.Html -> "html"
    GatewayFileKind.Svg -> "xml"
    GatewayFileKind.Code -> file.extension.ifEmpty { file.name.lowercase() }
    else -> null
}

/** What Copy puts on the clipboard, and what to tell when that isn't the whole file. */
internal class Clip(val text: String, val note: ClipNote?)

/** Why Copy didn't take the whole file: only the part shown came, or the first [chars] characters. */
internal sealed interface ClipNote {
    data object PartShown : ClipNote

    data class FirstChars(val chars: Int) : ClipNote
}

private suspend fun clipNoteWords(note: ClipNote): String = when (note) {
    ClipNote.PartShown -> getString(Res.string.chat_file_copied_part)
    is ClipNote.FirstChars -> getString(Res.string.chat_file_copied_first, groupThousands(note.chars))
}

/** Share on the phone, Open in app on the desktop. */
@Composable
internal fun shareText(): String = stringResource(if (isDesktop) Res.string.chat_open_in_app else Res.string.chat_share)

/** [shareText] for one file, as a button's description. */
@Composable
internal fun shareNamed(name: String): String =
    stringResource(if (isDesktop) Res.string.chat_open_in_app_named else Res.string.chat_share_named, name)

/** A file kind's name. */
@Composable
internal fun kindLabel(kind: GatewayFileKind): String = stringResource(
    when (kind) {
        GatewayFileKind.Markdown -> Res.string.chat_kind_markdown
        GatewayFileKind.Json -> Res.string.chat_kind_json
        GatewayFileKind.Table -> Res.string.chat_kind_table
        GatewayFileKind.Code -> Res.string.chat_kind_code
        GatewayFileKind.Html -> Res.string.portmedia_kind_html
        GatewayFileKind.Svg -> Res.string.portmedia_kind_svg
        GatewayFileKind.Text -> Res.string.chat_kind_text
        GatewayFileKind.Image -> Res.string.chat_kind_picture
        GatewayFileKind.Pdf -> Res.string.chat_kind_pdf
        GatewayFileKind.Audio -> Res.string.portmedia_kind_audio
        GatewayFileKind.Video -> Res.string.portmedia_kind_video
        GatewayFileKind.Other -> Res.string.chat_kind_file
    },
)

/**
 * What the file called [name] is, in a word, and, when [bytes] says so, how big: the quiet line under its name. A file of
 * no kind the app knows goes by its own ending ("DOCX").
 */
@Composable
internal fun fileFacts(name: String, bytes: Long? = null): String {
    val kind = GatewayFileKind.of(name)
    val ending = name.substringAfterLast('.', "")
    val what = if (kind == GatewayFileKind.Other && ending.length in 1..5) ending.uppercase() else kindLabel(kind)
    return listOfNotNull(what, bytes?.let(::formatBytes)).joinToString(", ")
}

/**
 * The preview's text for the clipboard, cut to [max] characters: Android hands a clip to the system in
 * one Binder call, and the 512 KB preview as UTF-16 is past its 1 MB limit. A cut never splits a
 * surrogate pair.
 */
internal fun clipFor(file: FileText, max: Int = MAX_CLIP_CHARS): Clip {
    if (file.text.length <= max) {
        return Clip(file.text, if (file.truncated) ClipNote.PartShown else null)
    }
    val end = if (file.text[max - 1].isHighSurrogate()) max - 1 else max
    return Clip(file.text.substring(0, end), ClipNote.FirstChars(end))
}

/** 100000 as 100,000. */
private fun groupThousands(n: Int): String = n.toString().reversed().chunked(3).joinToString(",").reversed()

/** About 200 KB as UTF-16 in a Binder parcel: well inside its limit. */
private const val MAX_CLIP_CHARS = 100_000

/** 1.4 KB, 12 MB: one decimal under ten, none above. */
internal fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB")
    var value = bytes / 1024.0
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    val shown = if (value < 10) ((value * 10).toLong() / 10.0).toString().removeSuffix(".0") else value.toLong().toString()
    return "$shown ${units[unit]}"
}
