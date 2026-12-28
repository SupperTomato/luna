package dev.hermeskotlin.ui.appearance3

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.appearance3.Appearance3Generation
import dev.hermeskotlin.core.pet.PetChoice
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.heading as headingType
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Egg
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ImagePlus
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.backup.FootKey
import dev.hermeskotlin.ui.bots.rememberBotPhotoPicker
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.rememberImageBitmap
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.pet.PetController
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaDangerWords
import dev.hermeskotlin.ui.settings.rememberLunaPress
import dev.hermeskotlin.ui.update.DoneLine
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * `/pet` › Generate a new pet, a step at a time: describe it, with a photo it is to take after if there is one; see four
 * drafts come in; pick one and name it; have it hatched into the animated pet; then adopt it or not. What a paid step costs
 * and where it goes stands right over the key that starts it.
 */
@Composable
fun Appearance3PetGenerateSheet(visible: Boolean, controller: PetController, onDismiss: () -> Unit, onAdopted: (String) -> Unit) {
    val generation = remember { KoinPlatform.getKoinOrNull()?.getOrNull<Appearance3Generation>() } ?: return
    val scope = rememberCoroutineScope()
    val maker = remember(controller) {
        Appearance3PetMaker(Appearance3GatewayPets(generation), scope, adopt = { slug ->
            controller.adopt(PetChoice(slug, slug, installed = true, spritesheetUrl = "", generated = true)).also(onAdopted)
        })
    }
    LaunchedEffect(visible) { if (visible) maker.check() }
    DisposableEffect(maker) { onDispose { maker.close() } }
    val state = maker.state.collectAsStateWithLifecycle().value
    val model = state.status?.providers?.firstOrNull { it.name == state.provider }?.label
        ?: state.status?.defaultProvider?.label ?: stringResource(Res.string.a3_pet_provider_default)
    // The pet as it hatched, for the last word on it: once adopted, only its name is known.
    var hatched by remember(maker) { mutableStateOf<ByteArray?>(null) }
    val close = {
        maker.close()
        onDismiss()
    }
    BottomSheet(visible = visible, onDismiss = close) {
        SheetHeader(stringResource(Res.string.a3_pet_title))
        when (val step = state.step) {
            Appearance3PetStep.Checking -> {
                SheetNote(stringResource(Res.string.a3_pet_detail))
                LunaSheetSkeleton(rows = 3)
            }
            Appearance3PetStep.Unavailable -> Unavailable(state.error, onCheck = maker::check)
            Appearance3PetStep.Describe -> Describe(maker, state, model)
            is Appearance3PetStep.Drafting -> Step(
                said = stringResource(Res.string.a3_pet_drafting, model),
                problem = state.error,
                keys = { FootKey(stringResource(Res.string.a3_pet_stop), onClick = maker::stop, variant = ButtonVariant.Secondary) },
            ) { Drafts((0 until Appearance3Generation.PET_DRAFTS).toList(), step.drafts) }
            is Appearance3PetStep.Picking -> Picking(maker, step, state.error, model)
            is Appearance3PetStep.Hatching -> {
                val progress = step.progress
                val row = progress?.state
                Step(
                    said = if (progress != null && row != null) stringResource(Res.string.a3_pet_hatching_row, row, progress.done, progress.total)
                    else stringResource(Res.string.a3_pet_hatching, model),
                    problem = state.error,
                    keys = { FootKey(stringResource(Res.string.a3_pet_stop), onClick = maker::stop, variant = ButtonVariant.Secondary) },
                ) {
                    Box(Modifier.padding(horizontal = SheetGutter)) {
                        DoneLine(if (progress != null && progress.total > 0) progress.done * 100 / progress.total else 0)
                    }
                    Portrait(step.draft)
                }
            }
            is Appearance3PetStep.Hatched -> {
                hatched = step.draft
                Step(
                    said = null,
                    problem = state.error,
                    keys = { FootKey(stringResource(Res.string.a3_pet_adopt), onClick = maker::adoptHatched) },
                ) {
                    Portrait(step.draft)
                    Outcome(stringResource(Res.string.moon_settings_pet_hatched, step.pet.displayName))
                    for (warning in step.pet.warnings) SheetNote(warning)
                    LunaDangerWords(stringResource(Res.string.a3_pet_discard), onClick = maker::discard, modifier = Modifier.padding(start = PageCardSide))
                }
            }
            is Appearance3PetStep.Adopted -> Step(
                said = null,
                problem = state.error,
                keys = {
                    FootKey(stringResource(Res.string.a3_pet_done), onClick = close)
                    FootKey(stringResource(Res.string.a3_pet_another), onClick = maker::restart, variant = ButtonVariant.Ghost)
                },
            ) {
                Portrait(hatched)
                Outcome(stringResource(Res.string.a3_pet_adopted, step.name))
            }
        }
    }
}

/**
 * One step of the way: what is going on ([said], read out as it changes) and what there is to see or to fill in, which
 * scroll; then what went wrong, and the [cost] over the [keys], which stay in view.
 */
@Composable
private fun ColumnScope.Step(
    said: String?,
    problem: String?,
    cost: String? = null,
    keys: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar().padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (said != null) SheetNote(said, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        content()
    }
    if (problem != null) SheetProblem(problem, Modifier.padding(top = 12.dp))
    Column(
        Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (cost != null) Text(cost, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        keys()
    }
}

/** Why no pet can be made here: the gateway has no model that draws one, or it didn't say ([failed]). */
@Composable
private fun ColumnScope.Unavailable(failed: String?, onCheck: () -> Unit) {
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
        LunaSheetEmpty(
            icon = if (failed != null) Glyphs.CloudOff else Glyphs.Egg,
            title = stringResource(if (failed != null) Res.string.sessions_couldnt_load else Res.string.moon_settings_pet_none),
            body = failed ?: stringResource(Res.string.a3_pet_unavailable),
            error = failed != null,
        ) {
            Button(
                stringResource(if (failed != null) Res.string.app_try_again else Res.string.common_check_again),
                onClick = onCheck,
                modifier = Modifier.heightIn(min = 48.dp),
                variant = ButtonVariant.Secondary,
            )
        }
    }
}

/** What the pet is to be: in words, from a photo, or both, and which image model draws it where there are several. */
@Composable
private fun ColumnScope.Describe(maker: Appearance3PetMaker, state: Appearance3PetMakerState, model: String) {
    val prompt = rememberTextFieldState(state.prompt)
    LaunchedEffect(prompt) { snapshotFlow { prompt.text.toString() }.collect(maker::setPrompt) }
    var photoProblem by remember { mutableStateOf<String?>(null) }
    val pickPhoto = rememberBotPhotoPicker(onPicked = { maker.setReference(it); photoProblem = null }, onError = { photoProblem = it })
    Step(
        said = stringResource(Res.string.a3_pet_detail),
        problem = state.error,
        cost = stringResource(Res.string.a3_pet_cost_drafts, model, Appearance3Generation.PET_DRAFTS),
        keys = {
            FootKey(
                stringResource(Res.string.a3_pet_generate),
                onClick = maker::generate,
                enabled = state.prompt.isNotBlank() || state.reference != null,
            )
        },
    ) {
        TextField(
            state = prompt,
            modifier = Modifier.fillMaxWidth().padding(horizontal = SheetGutter),
            label = stringResource(Res.string.a3_pet_prompt),
            placeholder = stringResource(Res.string.a3_pet_prompt_hint),
            singleLine = false,
            maxLines = 4,
        )
        Reference(state.reference, onPick = pickPhoto, onRemove = { maker.setReference(null) })
        photoProblem?.let { SheetProblem(it) }
        val providers = state.status?.providers.orEmpty()
        if (providers.size > 1) {
            val chosen = state.provider ?: state.status?.defaultProvider?.name
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = SheetGutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (provider in providers) Chip(provider.label, selected = provider.name == chosen, onClick = { maker.setProvider(provider.name) })
            }
        }
    }
}

/** The photo the pet is to take after: one to add, or the one there is, to change or to take away. */
@Composable
private fun Reference(photo: ByteArray?, onPick: () -> Unit, onRemove: () -> Unit) {
    val bitmap = photo?.let { rememberImageBitmap(it, maxEdge = 160) }
    val thumb: @Composable () -> Unit = {
        if (bitmap != null) {
            Image(
                bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(Theme[radii][radiusSmall])),
            )
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = PageCardSide), verticalAlignment = Alignment.CenterVertically) {
        LunaSheetRow(
            stringResource(if (photo == null) Res.string.a3_pet_reference else Res.string.a3_pet_reference_change),
            modifier = Modifier.weight(1f),
            icon = Glyphs.ImagePlus,
            onClick = onPick,
            titleMaxLines = 2,
            leading = if (bitmap != null) thumb else null,
        )
        if (photo != null) IconButton(Glyphs.X, contentDescription = stringResource(Res.string.common_remove), onClick = onRemove)
    }
}

/** The drafts that came, one of them to pick, and the name the pet goes by. */
@Composable
private fun ColumnScope.Picking(maker: Appearance3PetMaker, step: Appearance3PetStep.Picking, problem: String?, model: String) {
    val name = rememberTextFieldState()
    val typed = name.text.toString()
    Step(
        said = stringResource(Res.string.a3_pet_pick),
        problem = problem,
        cost = stringResource(Res.string.a3_pet_cost_hatch, model, Appearance3Generation.HATCH_ROWS, Appearance3Generation.HATCH_MAX_IMAGES),
        keys = {
            FootKey(stringResource(Res.string.a3_pet_hatch), onClick = { maker.hatch(typed) }, enabled = step.picked != null && typed.isNotBlank())
            FootKey(stringResource(Res.string.a3_pet_start_over), onClick = maker::restart, variant = ButtonVariant.Ghost)
        },
    ) {
        Drafts(step.drafts.keys.sorted(), step.drafts, step.picked, onPick = maker::pick)
        TextField(state = name, modifier = Modifier.fillMaxWidth().padding(horizontal = SheetGutter), label = stringResource(Res.string.a3_pet_name))
    }
}

/** The [drafts] in their [places], a place shimmering until its picture is in. With [onPick] one of them is taken, and has a ring round it. */
@Composable
private fun Drafts(places: List<Int>, drafts: Map<Int, ByteArray>, picked: Int? = null, onPick: ((Int) -> Unit)? = null) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = SheetGutter)) {
        val across = if (maxWidth >= FOUR_ABREAST) 4 else 2
        Column(if (onPick != null) Modifier.selectableGroup() else Modifier, verticalArrangement = Arrangement.spacedBy(DRAFT_GAP)) {
            for (row in places.chunked(across)) {
                Row(horizontalArrangement = Arrangement.spacedBy(DRAFT_GAP)) {
                    for (place in row) Draft(place, drafts[place], picked == place, onPick, Modifier.weight(1f).aspectRatio(1f))
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Draft(place: Int, picture: ByteArray?, picked: Boolean, onPick: ((Int) -> Unit)?, modifier: Modifier) {
    val corner = Theme[radii][radiusMedium]
    val shape = RoundedCornerShape(corner)
    if (picture == null) {
        Skeleton(modifier, shape)
        return
    }
    val name = stringResource(Res.string.moon_settings_pet_draft, place + 1)
    val pick = if (onPick == null) {
        Modifier
    } else {
        Modifier
            .handCursor()
            .selectable(selected = picked, interactionSource = null, indication = rememberLunaPress(), role = Role.RadioButton, onClick = { onPick(place) })
    }
    Box(
        modifier
            .pickedRing(picked, corner)
            .clip(shape)
            .background(Theme[colors][surface2])
            .then(pick)
            .semantics { contentDescription = name },
    ) {
        rememberImageBitmap(picture, maxEdge = 384)?.let {
            Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    }
}

/** The pet by itself, on a phone as wide as the sheet's words. */
@Composable
private fun Portrait(picture: ByteArray?) {
    val bitmap = picture?.let { rememberImageBitmap(it, maxEdge = 640) } ?: return
    Image(
        bitmap,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .padding(horizontal = SheetGutter)
            .widthIn(max = PORTRAIT)
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(Theme[radii][radiusLarge]))
            .background(Theme[colors][surface2]),
    )
}

/** What came of it all, in the serif. */
@Composable
private fun Outcome(words: String) {
    Text(
        words,
        style = Theme[typography][headingType],
        color = Theme[colors][textColor],
        modifier = Modifier.padding(horizontal = SheetGutter).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** From this width on the four drafts stand side by side; under it they go two and two. */
private val FOUR_ABREAST = 440.dp

private val DRAFT_GAP = 10.dp

/** The widest a pet is shown by itself. */
private val PORTRAIT = 320.dp
