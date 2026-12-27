package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.window.Dialog
import dev.hermeskotlin.core.chat.ReplyMedia
import dev.hermeskotlin.core.media.FileText
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.ui.fullScreenDialogProperties

internal const val HTML_PREVIEW_BYTES = 2L * 1024 * 1024

/** A raw delivery path is literal. Only a file URI has an authority and percent escapes. */
internal fun htmlAttachment(item: ReplyMedia): GatewayFile? {
    if (item.preview || item.isImage || !item.onGateway) return null
    val parsed = GatewayFile.fromLink(item.source) ?: return null
    val file = if (item.source.startsWith("file://")) parsed else GatewayFile(item.gatewayPath)
    return file.takeIf { it.extension == "html" || it.extension == "htm" }
}

/** Never run a lossy decoding or a prefix of an oversized page. */
internal fun attachmentHtml(bytes: ByteArray): FileLoad {
    if (bytes.size > HTML_PREVIEW_BYTES) return FileLoad.Failed(FileProblem.TooLargeToPreview)
    if (0.toByte() in bytes) return FileLoad.Failed(FileProblem.WidgetNotHtml)
    val html = try {
        bytes.decodeToString(throwOnInvalidSequence = true)
    } catch (_: CharacterCodingException) {
        return FileLoad.Failed(FileProblem.HtmlEncoding)
    }
    if (html.isBlank()) return FileLoad.Failed(FileProblem.WidgetNotHtml)
    return FileLoad.Ready(FileText(html, bytes.size.toLong(), truncated = false, binary = false, language = "html"))
}

/**
 * A delivered .html file the user tapped, running full screen in the file viewer (upstream #751). [path] is null
 * when none is open. Downloaded only now, through the chat's managed download route; Save and Share fetch the
 * file whole, without the preview's cap.
 */
@Composable
internal fun ChatHtmlFileDialog(
    path: String?,
    onDismiss: () -> Unit,
    preview: suspend (GatewayFile) -> FileLoad,
    download: suspend (GatewayFile, preview: Boolean) -> FileDownload,
) {
    if (path == null) return
    key(path) {
        Dialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) {
            FileViewerPage(
                file = GatewayFile(path),
                onDismiss = onDismiss,
                load = preview,
                download = { download(it, false) },
                htmlPreview = { download(it, true) },
            )
        }
    }
}
