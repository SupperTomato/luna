package dev.hermeskotlin.ui.appearance3

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.appearance3.Appearance3Generation
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.WandSparkles
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.bots.DialogBody
import dev.hermeskotlin.ui.chat.rememberImageBitmap
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Where a generated bot picture stands in its dialog. */
private sealed interface PictureStep {
    data object Writing : PictureStep
    data object Making : PictureStep
    data class Made(val png: ByteArray) : PictureStep
    data class Failed(val message: String?) : PictureStep
}

/**
 * The bot editor's "Generate a picture": the gateway's `image.generate` draws one square picture from what the user writes,
 * on their tap, once for each; the dialog says first which image model it goes to. The picture is cut to the bot picture's
 * size like a picked photo and handed to [onPicture]; it is uploaded only with the rest of the edit, after the upload is
 * confirmed.
 */
@Composable
fun Appearance3BotPictureButton(enabled: Boolean, onPicture: (ByteArray) -> Unit) {
    val generation = remember { KoinPlatform.getKoinOrNull()?.getOrNull<Appearance3Generation>() } ?: return
    var open by remember { mutableStateOf(false) }
    Button(
        stringResource(Res.string.a3_botpic_generate),
        onClick = { open = true },
        enabled = enabled,
        variant = ButtonVariant.Ghost,
        size = ButtonSize.Small,
        leadingIcon = Glyphs.WandSparkles,
    )
    if (open) PictureDialog(generation, onDismiss = { open = false }, onUse = { open = false; onPicture(it) })
}

/** What the picture is to show, the picture once it's made, and what one costs right over the key that asks for it. */
@Composable
private fun PictureDialog(generation: Appearance3Generation, onDismiss: () -> Unit, onUse: (ByteArray) -> Unit) {
    val prompt = rememberTextFieldState()
    val typed = prompt.text.toString().trim()
    var step by remember { mutableStateOf<PictureStep>(PictureStep.Writing) }
    // Free to ask: the config's image model and whether there's a backend at all; nothing is drawn.
    var model by remember { mutableStateOf<String?>(null) }
    var available by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(generation) {
        available = runCatching { generation.imageAvailable() }.getOrDefault(false)
        model = runCatching { generation.imageModel() }.getOrNull()
    }
    val scope = rememberCoroutineScope()
    fun make() {
        step = PictureStep.Making
        scope.launch {
            step = try {
                val image = generation.generateImage(typed)
                withContext(Dispatchers.Default) { appearance3SquarePicture(image) }?.let { PictureStep.Made(it) } ?: PictureStep.Failed(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PictureStep.Failed(e.message)
            }
        }
    }
    val made = (step as? PictureStep.Made)?.png
    Dialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.a3_botpic_title),
        actions = {
            LunaHermesActions(alignment = Alignment.End) {
                Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
                Button(
                    stringResource(Res.string.a3_botpic_make),
                    onClick = { make() },
                    variant = if (made != null) ButtonVariant.Secondary else ButtonVariant.Primary,
                    enabled = available == true && typed.isNotEmpty(),
                    loading = step == PictureStep.Making,
                )
                if (made != null) Button(stringResource(Res.string.a3_botpic_use), onClick = { onUse(made) })
            }
        },
    ) {
        DialogBody {
            TextField(
                state = prompt,
                label = stringResource(Res.string.a3_botpic_prompt),
                placeholder = stringResource(Res.string.a3_botpic_prompt_hint),
                singleLine = false,
                maxLines = 3,
                autofocus = true,
            )
            when (val now = step) {
                PictureStep.Writing -> Unit
                PictureStep.Making -> {
                    val loading = stringResource(Res.string.app_loading)
                    Framed(Modifier.semantics { contentDescription = loading }) { Skeleton(Modifier.fillMaxSize(), PictureFrame) }
                }
                is PictureStep.Made -> rememberImageBitmap(now.png, maxEdge = 512)?.let {
                    Framed { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
                is PictureStep.Failed -> Text(
                    now.message ?: stringResource(Res.string.a3_botpic_failed),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][danger],
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Text(
                if (available == false) stringResource(Res.string.a3_botpic_unavailable)
                else stringResource(Res.string.a3_botpic_cost, model ?: stringResource(Res.string.a3_botpic_model_default)),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
            )
        }
    }
}

/** The picture's place in the dialog, in the corners a bot's picture has everywhere. */
@Composable
private fun Framed(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(180.dp).clip(PictureFrame)) { content() }
    }
}

private val PictureFrame = RoundedCornerShape(percent = 30)

/**
 * Asks before a new bot picture goes to the gateway: it becomes the bot's face on every client, Desktop's included. The
 * picture is a plain PNG made here, without the photo's location or any other metadata. Call the returned function
 * with what to do once the user agrees.
 */
@Composable
fun rememberAppearance3UploadConfirm(): ((() -> Unit) -> Unit) {
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    Dialog(
        visible = pending != null,
        onDismissRequest = { pending = null },
        title = stringResource(Res.string.a3_upload_title),
        message = stringResource(Res.string.a3_upload_detail),
        actions = {
            LunaHermesActions(alignment = Alignment.End) {
                Button(stringResource(Res.string.common_cancel), onClick = { pending = null }, variant = ButtonVariant.Ghost)
                Button(
                    stringResource(Res.string.a3_upload_go),
                    onClick = {
                        val go = pending
                        pending = null
                        go?.invoke()
                    },
                )
            }
        },
    )
    return remember { { go: () -> Unit -> pending = go } }
}

/**
 * [image] cut to the square at its middle, at the bot picture's size, as a new PNG (no metadata of the original goes
 * with it); null when it can't be read.
 */
internal expect fun appearance3SquarePicture(image: ByteArray): ByteArray?
