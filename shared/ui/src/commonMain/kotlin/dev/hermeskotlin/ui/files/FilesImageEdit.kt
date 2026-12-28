package dev.hermeskotlin.ui.files

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog as WindowDialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.chat.ReplyMedia
import dev.hermeskotlin.core.chat.asMedia
import dev.hermeskotlin.core.chat.extractReplyMedia
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.core.models.displayProviderName
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.WandSparkles
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.LocalNotice
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetGroup
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.MediaStage
import dev.hermeskotlin.ui.chat.ModelPickerState
import dev.hermeskotlin.ui.chat.decodeImageBitmap
import dev.hermeskotlin.ui.chat.rememberReplyLoader
import dev.hermeskotlin.ui.chat.viewerGround
import dev.hermeskotlin.ui.chat.viewerShade
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The edits the sheet suggests: each fills the field, to be sent as it is or written on. */
private val FILES_EDIT_SUGGESTIONS: List<StringResource> = listOf(
    Res.string.files3_edit_s_background,
    Res.string.files3_edit_s_comic,
    Res.string.files3_edit_s_brighter,
    Res.string.files3_edit_s_text,
    Res.string.files3_edit_s_watercolour,
    Res.string.files3_edit_s_extend,
)

/**
 * Pictures sent to be edited, waiting for the reply that brings the edited one back, and the replies matched to them,
 * so a reply's menu can put the result against the original. Kept in memory for the app's run only.
 */
object FilesImageEdits {
    private class Pending(val original: ByteArray, val sentAt: Double)

    private var pending: Pending? = null
    private val matched = LinkedHashMap<String, ByteArray>()

    /** An edit of [original] was sent at [sentAtSeconds] (epoch seconds). */
    fun started(original: ByteArray, sentAtSeconds: Double) {
        pending = Pending(original, sentAtSeconds)
    }

    /**
     * The original of the edit [replyKey] answered, when it brought a picture ([hasPicture]) and finished at
     * [finishedAt] after the edit was sent: the first such reply is matched to the edit waiting, once.
     */
    fun originalFor(replyKey: String, hasPicture: Boolean, finishedAt: Double?): ByteArray? {
        matched[replyKey]?.let { return it }
        val waiting = pending ?: return null
        if (!hasPicture || finishedAt == null || finishedAt + 5 < waiting.sentAt) return null
        pending = null
        matched[replyKey] = waiting.original
        while (matched.size > 20) matched.remove(matched.keys.first())
        return waiting.original
    }

    internal fun clear() {
        pending = null
        matched.clear()
    }
}

/** The pictures a reply brought, generated ones first. */
internal fun filesReplyPictures(message: ChatMessage.Assistant): List<ReplyMedia> {
    val generated = message.tools.mapNotNull { it.generatedImage }
    return (generated.map { it.asMedia() } + extractReplyMedia(message.text, generated).second).filter { it.isImage }.distinctBy { it.source }
}

/** The request sent with the picture: what [ask] says, in words that ask for a picture back. */
@Composable
private fun filesEditPrompt(ask: String): String = stringResource(Res.string.files3_edit_prompt, ask.trim())

/**
 * The picture viewer's Edit key, in a chat. The viewer opens [FilesImageEditSheet] with it, outside its keys: they fade
 * away after a moment, and what they hold goes with them.
 */
@Composable
internal fun FilesImageEditButton(enabled: Boolean, onClick: () -> Unit) {
    if (LocalFilesChat.current == null) return
    IconButton(
        Glyphs.WandSparkles,
        contentDescription = stringResource(Res.string.files3_edit_button),
        onClick = onClick,
        enabled = enabled,
        tint = Theme[colors][textColor],
    )
}

/**
 * Asks the model to edit the picture [bytes], with a few suggested changes or words of one's own, naming the model it
 * goes to and what that costs. A paid turn, started only by Send.
 */
@Composable
internal fun FilesImageEditSheet(bytes: ByteArray, name: String, onDismiss: () -> Unit, onSent: () -> Unit) {
    val chat = LocalFilesChat.current?.chat ?: return
    val state by chat.state.collectAsStateWithLifecycle()
    val picker by chat.picker.collectAsStateWithLifecycle()
    val ask = rememberTextFieldState()
    var choosing by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val notice = LocalNotice.current
    val inDraft = stringResource(Res.string.files3_edit_in_draft)
    val prompt = filesEditPrompt(ask.text.toString())
    val model = state.model?.let(::displayModelName) ?: stringResource(Res.string.files3_edit_model_default)
    BottomSheet(visible = true, onDismiss = onDismiss) {
        val scroll = rememberScrollState()
        Column(Modifier.weight(1f, fill = false).fadeWhereMore(scroll).verticalScroll(scroll)) {
            SheetHeader(stringResource(Res.string.files3_edit_title))
            // Not the header's own quiet line, which is cut when it is long: this one says that it costs.
            Text(
                stringResource(Res.string.files3_edit_detail, model),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                modifier = Modifier.padding(horizontal = LunaSheetEdge),
            )
            FlowRow(
                Modifier.padding(horizontal = LunaSheetEdge, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FILES_EDIT_SUGGESTIONS.forEach { suggestion ->
                    val words = stringResource(suggestion)
                    Chip(words, selected = ask.text.toString() == words, onClick = { ask.setTextAndPlaceCursorAtEnd(words) })
                }
            }
            TextField(
                ask,
                Modifier.fillMaxWidth().padding(horizontal = LunaSheetEdge),
                placeholder = stringResource(Res.string.files3_edit_placeholder),
                singleLine = false,
                maxLines = 4,
            )
            Beside(
                start = {
                    Text(stringResource(Res.string.files3_edit_model, model), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                },
                end = {
                    Button(
                        stringResource(Res.string.common_change),
                        onClick = {
                            choosing = !choosing
                            if (choosing && picker.catalog == null) chat.loadModels()
                        },
                        variant = ButtonVariant.Ghost,
                        size = ButtonSize.Small,
                    )
                },
                modifier = Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetCardEdge, top = 10.dp, bottom = 4.dp),
            )
            if (choosing) FilesEditModels(
                picker,
                isCurrent = { it.id == state.model && (state.provider == null || it.provider == state.provider) },
                onPick = {
                    chat.selectModel(it)
                    choosing = false
                },
                onRetry = { chat.loadModels() },
            )
        }
        Button(
            stringResource(Res.string.files3_edit_send),
            onClick = {
                if (sending) return@Button
                sending = true
                scope.launch {
                    val picture = withContext(Dispatchers.Default) { filesEditUpload(bytes, name) }
                    if (picture != null) {
                        if (filesStartTurn(chat, prompt, listOf(picture)) == FilesTurn.InDraft) notice(inDraft)
                        FilesImageEdits.started(bytes, filesNowSeconds())
                        onSent()
                    }
                    sending = false
                }
            },
            modifier = Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 12.dp).fillMaxWidth(),
            enabled = ask.text.isNotBlank() && !sending,
            loading = sending,
        )
    }
}

/** The gateway's models to pick another from, under their providers; while they load, and why they didn't. */
@Composable
private fun FilesEditModels(picker: ModelPickerState, isCurrent: (ModelOption) -> Boolean, onPick: (ModelOption) -> Unit, onRetry: () -> Unit) {
    val catalog = picker.catalog
    if (catalog != null) {
        Text(
            stringResource(Res.string.files3_edit_model_note),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textTertiary],
            modifier = Modifier.padding(horizontal = LunaSheetEdge),
        )
        catalog.providers.forEach { provider ->
            val models = remember(provider) { provider.models.distinctBy { it.id } }
            if (models.isNotEmpty()) LunaSheetGroup(displayProviderName(provider.slug, provider.name)) {
                models.forEach { LunaSheetRow(displayModelName(it.id), selected = isCurrent(it), onClick = { onPick(it) }) }
            }
        }
    } else if (picker.loading || picker.error == null) {
        LunaSheetSkeleton()
    } else {
        LunaSheetEmpty(
            Glyphs.CloudOff,
            picker.error.ifEmpty { null } ?: stringResource(Res.string.chat_model_load_failed),
            error = true,
            action = { Button(stringResource(Res.string.chat_try_again), onClick = onRetry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw) },
        )
    }
}

/** [bytes] as the picture to send: upright, at most 2048 px, JPEG, with a thumbnail; null when it can't be read. */
private fun filesEditUpload(bytes: ByteArray, name: String): OutgoingAttachment? {
    val image = decodeImageBitmap(bytes, 2048) ?: return null
    val upload = filesEncodeJpeg(image, 90)
    val thumb = decodeImageBitmap(upload, 320)?.let { filesEncodeJpeg(it, 80) }
    return OutgoingAttachment("att-${Random.nextLong().toULong().toString(16)}", name.substringBeforeLast('.').ifBlank { "picture" } + ".jpg", "image/jpeg", upload, thumb)
}

internal fun filesNowSeconds(): Double = kotlin.time.Clock.System.now().toEpochMilliseconds() / 1000.0

/** A reply's "Compare with original", once it brought back the edit of a picture sent from here. */
@Composable
internal fun filesCompareItems(message: ChatMessage.Assistant, mediaScope: String = message.key): List<RowMenuItem> {
    if (message.streaming) return emptyList()
    val pictures = remember(message.text, message.tools) { filesReplyPictures(message) }
    val original = remember(message.key, pictures.isNotEmpty(), message.timestamp) {
        FilesImageEdits.originalFor(message.key, pictures.isNotEmpty(), message.timestamp)
    } ?: return emptyList()
    var comparing by remember { mutableStateOf(false) }
    if (comparing) FilesBeforeAfter(original, pictures.first(), mediaScope, onDismiss = { comparing = false })
    return listOf(RowMenuItem(stringResource(Res.string.files3_edit_compare), Glyphs.WandSparkles) { comparing = true })
}

/** One of two pictures being compared, once it has been read: [bitmap] is null when it couldn't be. */
private class FilesCompared(val bitmap: ImageBitmap?)

/**
 * The original and the edited picture over each other, parted by a line where a tap or a drag puts it. The original is
 * there first and whole, until the edited one has come.
 */
@Composable
internal fun FilesBeforeAfter(original: ByteArray, edited: ReplyMedia, mediaScope: String? = null, onDismiss: () -> Unit) {
    val load = rememberReplyLoader(mediaScope, listOf(edited))
    val before by produceState<FilesCompared?>(null, original) {
        value = FilesCompared(withContext(Dispatchers.Default) { decodeImageBitmap(original, 2048) })
    }
    val after by produceState<FilesCompared?>(null, edited.source, mediaScope) {
        val bytes = runCatching { load(edited.source) }.getOrNull()
        value = FilesCompared(bytes?.let { withContext(Dispatchers.Default) { decodeImageBitmap(it, 2048) } })
    }
    var split by remember { mutableFloatStateOf(0.5f) }
    val compare = stringResource(Res.string.files3_edit_compare)
    val nameBefore = stringResource(Res.string.files3_edit_before)
    val nameAfter = stringResource(Res.string.files3_edit_after)
    WindowDialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) {
        PlatformBackHandler(enabled = true, onBack = onDismiss)
        val ground = viewerGround()
        Box(Modifier.fillMaxSize().background(ground)) {
            before?.bitmap?.let { Image(it, contentDescription = nameBefore, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
            after?.bitmap?.let { picture ->
                Image(
                    picture,
                    contentDescription = nameAfter,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                        .semantics {
                            progressBarRangeInfo = ProgressBarRangeInfo(split, 0f..1f)
                            setProgress { split = it.coerceIn(0f, 1f); true }
                        }
                        .pointerInput(Unit) { detectTapGestures { at -> split = (at.x / size.width).coerceIn(0f, 1f) } }
                        .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> split = (change.position.x / size.width).coerceIn(0f, 1f) } }
                        .drawWithContent {
                            val at = size.width * split
                            // Everything under the edited picture's side goes, so that one of another shape leaves no edge of it.
                            drawRect(ground, Offset(at, 0f), Size(size.width - at, size.height))
                            clipRect(left = at) { this@drawWithContent.drawContent() }
                            drawRect(MediaStage.scrim, Offset(at - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height))
                            drawRect(MediaStage.ink, Offset(at - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
                            drawCircle(MediaStage.scrim, 12.dp.toPx(), Offset(at, size.height / 2))
                            drawCircle(MediaStage.ink, 11.dp.toPx(), Offset(at, size.height / 2))
                        },
                )
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().viewerShade(ground)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(top = 40.dp, bottom = 6.dp),
            ) {
                // The two sides of the line stay where they are whichever way the language runs, and so do their names.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = PageGutter), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        FilesComparedName(nameBefore, before, Modifier.weight(1f), Alignment.TopStart)
                        FilesComparedName(nameAfter, after, Modifier.weight(1f), Alignment.TopEnd)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(Glyphs.X, contentDescription = stringResource(Res.string.chat_close), onClick = onDismiss, tint = Theme[colors][textColor])
                    Text(
                        compare,
                        style = Theme[typography][section],
                        color = Theme[colors][textColor],
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }
}

/** Under its side of the line, what a picture is; while it is on its way or can't be had, that instead. */
@Composable
private fun FilesComparedName(name: String, picture: FilesCompared?, modifier: Modifier, place: Alignment) {
    Box(modifier, contentAlignment = place) {
        when {
            picture == null -> Spinner(Modifier.size(18.dp))
            picture.bitmap == null -> Text(stringResource(Res.string.chat_picture_load_failed), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            // The picture says its own name to a screen reader.
            else -> Text(name, style = Theme[typography][label], color = Theme[colors][textColor], modifier = Modifier.clearAndSetSemantics { })
        }
    }
}
