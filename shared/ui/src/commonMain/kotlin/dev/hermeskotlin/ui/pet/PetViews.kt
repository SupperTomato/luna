package dev.hermeskotlin.ui.pet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.TurnOutcome
import dev.hermeskotlin.core.pet.PetChoice
import dev.hermeskotlin.core.pet.PetSprite
import dev.hermeskotlin.core.pet.PetState
import dev.hermeskotlin.core.pet.petStateOf
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.EyeOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.PawPrint
import dev.hermeskotlin.designsystem.icons.Sparkles
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.rememberImageBitmap
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The pose for [chat], Desktop's way: a brief wave when a turn finishes (a slump when it fails), then
 * waiting on an answer, running a tool, thinking, or working.
 */
@Composable
fun rememberPetState(chat: ChatState): PetState {
    var flash by remember { mutableStateOf<PetState?>(null) }
    var wasRunning by remember { mutableStateOf(chat.running) }
    LaunchedEffect(chat.running) {
        val finished = wasRunning && !chat.running
        wasRunning = chat.running
        if (!finished) {
            flash = null
            return@LaunchedEffect
        }
        val last = chat.messages.lastOrNull { it is ChatMessage.Assistant } as? ChatMessage.Assistant
        flash = when (last?.outcome) {
            TurnOutcome.Error -> PetState.Failed
            TurnOutcome.Interrupted -> null
            else -> PetState.Wave
        }
        delay(FLASH_MS)
        flash = null
    }
    val reply = chat.messages.lastOrNull { it is ChatMessage.Assistant } as? ChatMessage.Assistant
    return petStateOf(
        failed = flash == PetState.Failed,
        justFinished = flash == PetState.Wave,
        awaitingInput = chat.inputRequests.isNotEmpty(),
        toolRunning = reply?.tools?.any { it.running } == true,
        reasoning = reply?.streaming == true && reply.text.isEmpty() && reply.reasoning.isNotEmpty(),
        busy = chat.running,
    )
}

/**
 * The pet over the composer, a small world with the pet's light on its night side ([PetWorld]), stepping through its
 * spritesheet row for [state]. Where motion is off it holds each pose still. A tap opens the gallery.
 */
@Composable
fun PetView(sprite: PetSprite, state: PetState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // Decoded whole: the frame grid is in sheet pixels.
    val sheet = rememberImageBitmap(sprite.sheet, maxEdge = 8192) ?: return
    val (wantedRow, count) = sprite.rowFor(state)
    // A sheet shorter than its row list draws the first row rather than nothing.
    val row = if ((wantedRow + 1) * sprite.frameH <= sheet.height) wantedRow else 0
    val columns = (sheet.width / sprite.frameW).coerceAtLeast(1)
    val frames = count.coerceIn(1, columns)
    var frame by remember(sprite, row, frames) { mutableIntStateOf(0) }
    // A desktop window in the background (or in the tray) holds the pet still: each frame would repaint the
    // whole window, keeping the CPU and GPU awake for nobody.
    val still = !lunaMotionAllowed() || isDesktop && !LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(sprite, row, frames, still) {
        if (still) return@LaunchedEffect
        val step = (sprite.loopMs / frames).coerceAtLeast(MIN_STEP_MS).toLong()
        while (true) {
            delay(step)
            frame = (frame + 1) % frames
        }
    }
    val gallery = stringResource(Res.string.pet_title)
    PetWorld(
        sprite.slug,
        // As tall as Desktop draws the pet (frame × scale), kept within what a phone's composer can carry.
        size = (sprite.frameH * sprite.scale).coerceIn(48.0, 84.0).dp,
        modifier = modifier
            .handCursor()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = gallery, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = sprite.displayName },
        mark = petMark(state),
    ) { light -> drawPet(sheet, light, from = IntOffset(frame * sprite.frameW, row * sprite.frameH), part = IntSize(sprite.frameW, sprite.frameH)) }
}

/** `/pet`: the Petdex gallery, a sky of small worlds. Tapping one adopts its pet for the profile, as Desktop's picker does. */
@Composable
fun PetSheet(visible: Boolean, controller: PetController, onDismiss: () -> Unit, onAdopted: (String) -> Unit) {
    val state = controller.gallery.collectAsStateWithLifecycle().value
    val scope = rememberCoroutineScope()
    LaunchedEffect(visible) { if (visible) controller.loadGallery() }
    val search = rememberPetGallerySearch(visible)
    var generating by remember { mutableStateOf(false) }
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        SheetHeader(stringResource(Res.string.pet_title), stringResource(Res.string.pet_detail))
        PetGalleryView(state, search.text.toString().trim(), controller::thumbnail, onRetry = controller::loadGallery, search = { PetGallerySearchField(search) }) { pet ->
            scope.launch { runCatching { controller.adopt(pet) }.onSuccess(onAdopted) }
        }
        // Desktop's pet generator (appearance3/Appearance3PetSheet.kt), in a sheet of its own.
        SheetAction(stringResource(Res.string.a3_pet_open), Glyphs.Sparkles, onClick = { generating = true; onDismiss() })
        if (state.gallery?.enabled == true) {
            SheetAction(stringResource(Res.string.pet_hide), Glyphs.EyeOff, onClick = { scope.launch { runCatching { controller.hide() } } })
        }
    }
    dev.hermeskotlin.ui.appearance3.Appearance3PetGenerateSheet(generating, controller, onDismiss = { generating = false }, onAdopted = onAdopted)
}

/**
 * The gallery between the sheet's title and its actions: the pets [query] finds, on their way, none, or why they didn't
 * come. [search] is the field over them, shown once there is something to look through.
 */
@Composable
internal fun ColumnScope.PetGalleryView(
    state: PetGalleryState,
    query: String,
    thumbnail: suspend (PetChoice) -> ByteArray?,
    onRetry: () -> Unit,
    search: @Composable () -> Unit,
    onAdopt: (PetChoice) -> Unit,
) {
    val gallery = state.gallery
    if (gallery == null) {
        if (state.loading) return PetSkeleton()
        val why = state.error ?: return
        val failed = stringResource(Res.string.pet_error_load)
        return LunaSheetEmpty(
            Glyphs.PawPrint, failed, why.takeIf { it != failed }, error = true,
            action = { Button(stringResource(Res.string.app_try_again), onClick = onRetry, variant = ButtonVariant.Secondary) },
        )
    }
    if (gallery.pets.isEmpty()) return LunaSheetEmpty(Glyphs.PawPrint, stringResource(Res.string.pet_empty))
    val matches = remember(gallery.pets, query) { gallery.pets.petGalleryMatching(query) }
    search()
    if (matches.isEmpty()) {
        Note(stringResource(Res.string.port_pet_no_matches, query))
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 92.dp),
            // Weighted, so that the actions under it stay in view however many pets there are.
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 440.dp),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(matches, key = { it.slug }) { pet ->
                PetCell(pet, thumbnail, active = gallery.enabled && pet.slug == gallery.active, adopting = state.adopting == pet.slug, onClick = { onAdopt(pet) })
            }
        }
    }
    state.error?.let { Note(it, error = true) }
}

/** One pet of the gallery on its world, over its name; the adopted one stands on a pane, as a picked thing does elsewhere. */
@Composable
private fun PetCell(pet: PetChoice, thumbnail: suspend (PetChoice) -> ByteArray?, active: Boolean, adopting: Boolean, onClick: () -> Unit) {
    val bytes by produceState<ByteArray?>(null, pet.slug) { value = thumbnail(pet) }
    val picture = bytes?.let { rememberImageBitmap(it, maxEdge = 256) }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pressFill(press, rest = if (active) Theme[colors][surface2] else Color.Transparent))
            .handCursor(!adopting)
            .clickable(press, rememberHoverIndication(Theme[colors][textColor], shape), enabled = !adopting, role = Role.Button, onClick = onClick)
            .semantics { selected = active }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            PetWorld(pet.slug, GalleryWorld) { light -> if (picture != null && !adopting) drawPet(picture, light) }
            if (adopting) Spinner(Modifier.size(22.dp))
        }
        Text(
            pet.displayName,
            style = Theme[typography][caption],
            color = Theme[colors][if (active) textColor else textSecondary],
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** The gallery on its way: worlds without a face yet. */
@Composable
private fun PetSkeleton() {
    val loading = stringResource(Res.string.app_loading)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp).semantics(mergeDescendants = true) { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        repeat(2) {
            Row(Modifier.fillMaxWidth()) {
                repeat(3) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Skeleton(Modifier.size(GalleryWorld), CircleShape)
                        Skeleton(Modifier.width(52.dp).height(10.dp), CircleShape)
                    }
                }
            }
        }
    }
}

@Composable
private fun Note(text: String, error: Boolean = false) {
    Text(
        text,
        style = Theme[typography][bodySmall],
        color = Theme[colors][if (error) danger else textTertiary],
        modifier = Modifier.padding(horizontal = SheetGutter, vertical = 12.dp),
    )
}

private val GalleryWorld = 64.dp

/** How long the wave (or slump) after a turn lasts, Desktop's beat. */
private const val FLASH_MS = 1_600L

private const val MIN_STEP_MS = 40
