package dev.hermeskotlin.ui.bots

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.BotDetails
import dev.hermeskotlin.core.bots.BotDraft
import dev.hermeskotlin.core.bots.BotMeta
import dev.hermeskotlin.core.bots.botIdentity
import dev.hermeskotlin.core.bots.botLook
import dev.hermeskotlin.core.bots.cssHex
import dev.hermeskotlin.core.bots.displayNameFor
import dev.hermeskotlin.core.chat.ChatLinks
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.core.models.displayProviderName
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.HorizonBarVeil
import dev.hermeskotlin.designsystem.components.HorizonRise
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.VerticalScrollbar
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.horizon
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.skyBackground
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Blocks
import dev.hermeskotlin.designsystem.icons.BookOpen
import dev.hermeskotlin.designsystem.icons.CalendarClock
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.Shortcut
import dev.hermeskotlin.ui.ShortcutHandler
import dev.hermeskotlin.ui.admin.LunaHermesDivider
import dev.hermeskotlin.ui.admin.LunaHermesFittedRow
import dev.hermeskotlin.ui.appearance3.Appearance3BotPictureButton
import dev.hermeskotlin.ui.appearance3.rememberAppearance3UploadConfirm
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.coverPointer
import dev.hermeskotlin.ui.inbox.Words
import dev.hermeskotlin.ui.inbox.text
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.keysLabel
import dev.hermeskotlin.ui.memorybots.BotExportRow
import dev.hermeskotlin.ui.memorybots.BotImportEntry
import dev.hermeskotlin.ui.memorybots.BotMemorySection
import dev.hermeskotlin.ui.memorybots.PersonaTools
import dev.hermeskotlin.ui.memorybots.SoulReviewDialog
import dev.hermeskotlin.ui.memorybots.rememberSoulReview
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaLinkRow
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.LunaStack
import dev.hermeskotlin.ui.settings.LunaValueRow
import kotlin.time.Clock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * A bot's own page, over the app: its world and its name with Talk ([BotHero]), then who it is, what it may do, how it works
 * and sounds, and what it remembers. A bot is made on the same page, name first; what has a good default is folded away and
 * says it in words.
 *
 * A new bot's name becomes its profile id. An edit sends only what changed, so a change made on Desktop meanwhile isn't
 * undone; Save comes up at the foot once there is something to save. The model, the skills, the voices and the memory are
 * each saved by themselves, at once.
 */
@Composable
fun BotEditor(
    /** The bot to change, or null to make a new one. */
    bot: Bot?,
    /** Profile ids already in use. */
    taken: Set<String>,
    busy: Words?,
    loadDetails: suspend () -> BotDetails?,
    onBack: () -> Unit,
    onCreate: (BotDraft) -> Unit,
    /** [photo] is the picture to keep, [PhotoEdit.Unchanged] when it wasn't touched. */
    onSave: (description: String?, soul: String?, look: Map<String, JsonElement?>, photo: PhotoEdit) -> Unit,
    /** The bot as the roster has it now, for what's saved apart from the form (its model). */
    live: Bot? = bot,
    saveError: Words? = null,
    /** Picks the model the bot runs; saved on its own, at once. */
    onPickModel: () -> Unit = {},
    /** Opens the bot's skills, tools and connectors. */
    onCapabilities: () -> Unit = {},
    /** Opens the bot's own Hermes settings. */
    onConfig: () -> Unit = {},
    /** The bot's picture now, as the roster shows it; null when it wears its shape. */
    picture: ByteArray? = null,
    /** Whether desktop keyboard shortcuts (Ctrl+S) are active; disable while an overlay covers the editor. */
    keysEnabled: Boolean = true,
    /** A bot was made from an archive instead (memorybots/BotTransfer.kt); its name. */
    onImported: (String) -> Unit = {},
    /** Opens the bot's routines; null where they can't be reached from this page. */
    onRoutines: (() -> Unit)? = null,
    /** Deletes the bot for good, once the user has said yes here; null where it can't be deleted from this page. */
    onDelete: (() -> Unit)? = null,
) {
    PlatformBackHandler(enabled = busy == null, onBack = onBack)
    val meta = bot?.meta ?: BotMeta()
    val name = rememberTextFieldState()
    val title = rememberTextFieldState(meta.title.orEmpty())
    val description = rememberTextFieldState()
    val soul = rememberTextFieldState()
    var details by remember { mutableStateOf<BotDetails?>(null) }
    var reading by remember { mutableStateOf(bot != null) }
    var readings by remember { mutableIntStateOf(0) }
    val soulReview = rememberSoulReview(bot, loadDetails)
    // The look it was given, so picking what it already wears changes nothing; null while it is the world of its name.
    val given = remember(bot) { bot?.takeIf { it.meta.custom }?.let(::botLook) }
    var shape by remember { mutableStateOf(given?.shape) }
    var color by remember { mutableStateOf(given?.color) }
    // A picture picked here, or taken away, kept apart from the shape until Save.
    var photo by remember { mutableStateOf<PhotoEdit>(PhotoEdit.Unchanged) }
    var photoProblem by remember { mutableStateOf<String?>(null) }
    val shownPicture = when (val edit = photo) {
        PhotoEdit.Unchanged -> picture
        PhotoEdit.Removed -> null
        is PhotoEdit.Picked -> edit.png
    }
    val pickPhoto = rememberBotPhotoPicker(
        onPicked = { photo = PhotoEdit.Picked(it); photoProblem = null },
        onError = { photoProblem = it },
    )
    var typedName by remember { mutableStateOf("") }
    var typedTitle by remember { mutableStateOf(meta.title.orEmpty()) }
    LaunchedEffect(name) { snapshotFlow { name.text.toString() }.collect { typedName = it } }
    LaunchedEffect(title) { snapshotFlow { title.text.toString() }.collect { typedTitle = it } }
    LaunchedEffect(bot, readings) {
        if (bot == null) return@LaunchedEffect
        reading = true
        loadDetails()?.let { loaded ->
            details = loaded
            description.setTextAndPlaceCursorAtEnd(loaded.description)
            soul.setTextAndPlaceCursorAtEnd(loaded.soul)
        }
        reading = false
    }
    val (slug, autoTitle) = remember(typedName) { botIdentity(typedName, "") }
    val profile = bot?.name ?: slug
    val problem = if (bot == null && typedName.isNotBlank()) BotDraft(slug).problem(taken) else null
    val worn = remember(bot, profile, shape, color, photo) {
        // Taking a picture away leaves the shape it covered, which is then the bot's own.
        botWearing(bot ?: Bot(profile.ifEmpty { "agent" }), shape, color, own = shape != null || color != null || photo == PhotoEdit.Removed)
    }

    fun changes(): BotChanges {
        val newTitle = title.text.toString().trim()
        val turned = shape != given?.shape || color != given?.color
        val loaded = details
        return BotChanges(
            description = description.text.toString().trim().takeIf { loaded != null && it != loaded.description.trim() },
            soul = soul.text.toString().trim().takeIf { loaded != null && it.isNotEmpty() && it != loaded.soul.trim() },
            look = buildMap {
                if (newTitle != meta.title.orEmpty()) put("title", JsonPrimitive(newTitle))
                if (shape != given?.shape) shape?.let { put("shape", JsonPrimitive(it.name.lowercase())) }
                if (color != given?.color) color?.let { put("color", JsonPrimitive(cssHex(it))) }
                // Desktop reads imageKind to know whether to draw the picture or the shape.
                val kind = when {
                    photo is PhotoEdit.Picked -> "photo"
                    photo == PhotoEdit.Removed || turned -> "shape"
                    else -> null
                }
                kind?.let {
                    put("custom", JsonPrimitive(true))
                    put("imageKind", JsonPrimitive(it))
                }
            },
            photo = photo,
        )
    }

    val changed by remember(bot) { derivedStateOf { bot != null && !changes().none } }
    var choosingTemplate by remember { mutableStateOf(false) }
    val canSubmit = if (bot == null) !choosingTemplate && busy == null && typedName.isNotBlank() && problem == null else busy == null
    // A new picture goes to the gateway only once the user agrees (appearance3/Appearance3BotPicture.kt).
    val askUpload = rememberAppearance3UploadConfirm()
    val submit: () -> Unit = {
        if (bot == null) {
            onCreate(
                BotDraft(
                    profile = slug,
                    title = title.text.toString().trim().ifEmpty { autoTitle },
                    description = description.text.toString().trim(),
                    shape = shape,
                    color = color?.let(::cssHex),
                    soul = soul.text.toString().trim(),
                ),
            )
        } else {
            val sent = changes()
            val loaded = details
            val save = { onSave(sent.description, sent.soul, sent.look, sent.photo) }
            // A changed SOUL goes after a review of its diff, refused when it changed meanwhile (memorybots/PersonaTools.kt).
            val go = { if (sent.soul == null || loaded == null || !soulReview.review(loaded.soul, sent.soul, save)) save() }
            if (sent.photo is PhotoEdit.Picked) askUpload(go) else go()
        }
    }
    ShortcutHandler(enabled = keysEnabled && canSubmit) { (it == Shortcut.Save).also { save -> if (save) submit() } }

    // The world of its name, as long as neither a look nor a picture has taken its place for good.
    val hasWorld = given == null && picture == null
    // Takes the picture off, back to what it covers.
    val uncover: () -> Unit = { if (shownPicture != null) photo = if (picture == null) PhotoEdit.Unchanged else PhotoEdit.Removed }
    val links = remember { KoinPlatform.getKoinOrNull()?.getOrNull<ChatLinks>() }
    // Save has nothing to do until something changed, and leaves the light to Talk.
    val saves = bot == null || changed || busy != null || saveError != null || links == null
    val status = busy?.text() ?: saveError?.text() ?: if (bot != null && details == null && reading) stringResource(Res.string.bots_reading_details, bot.label) else null
    val leave = { if (busy == null) onBack() }
    var opened by remember { mutableStateOf(emptySet<FormPart>()) }
    var deleting by remember { mutableStateOf(false) }

    EditorSurface {
        val pageWidth = maxWidth
        // A window as low as a phone's on its side with the keyboard up keeps its height for the form: Save ends it then.
        val pinned = maxHeight >= 340.dp
        val scroll = rememberScrollState()
        var typing by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier.fillMaxSize().onFocusChanged { typing = it.hasFocus }.fadeWhereMore(scroll).verticalScroll(scroll),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (bot == null) {
                        LunaPageHead(
                            botPreviewTitle(null, slug, autoTitle, typedTitle, emptyFallback = stringResource(Res.string.bots_new_bot)),
                            onBack = leave,
                            Modifier.widthIn(max = BotPageWidth),
                            subtitle = if (slug.isEmpty()) stringResource(Res.string.moon_people_new_intro) else "@$slug",
                        )
                    } else {
                        val listed = live ?: bot
                        BotHero(
                            now = remember(listed, shownPicture) { BotNow(listed, shownPicture, working = listed.isWorking(Clock.System.now().toEpochMilliseconds() / 1000.0)) },
                            worn = worn,
                            picture = shownPicture,
                            name = botPreviewTitle(bot, slug, autoTitle, typedTitle, emptyFallback = ""),
                            pageWidth = pageWidth,
                            onBack = leave,
                            onTalk = if (links == null) null else ({
                                links.openBot(bot.name, bot.label, listed.canonicalSession?.openId)
                                onBack()
                            }),
                            talkReady = busy == null && !changed,
                        )
                    }
                    LunaStack(Modifier.widthIn(max = BotPageWidth).fillMaxWidth().padding(start = PageCardSide, end = PageCardSide, top = if (bot == null) 8.dp else 28.dp)) {
                        LunaGroup(if (bot == null) null else stringResource(Res.string.moon_people_who)) {
                            // What can't be read can't be changed either: the description and the persona wait for their text.
                            val known = bot == null || details != null
                            val onTheWay = !known && reading
                            val inset = Modifier.padding(horizontal = LunaRowInset)
                            val faceLabel = stringResource(if (shownPicture != null) Res.string.bots_photo_change else Res.string.moon_people_look_another)
                            val turn: () -> Unit = {
                                if (shownPicture != null) pickPhoto() else {
                                    shape = nextShape(shape, hasWorld)
                                    if (shape == null) color = null
                                }
                            }
                            if (bot == null) {
                                NameRow(
                                    name,
                                    label = stringResource(Res.string.bots_name),
                                    placeholder = stringResource(Res.string.bots_name_example),
                                    worn, shownPicture, faceLabel, turn,
                                    note = if (typedName.isBlank()) stringResource(Res.string.bots_name_detail) else stringResource(Res.string.bots_profile_named, slug),
                                    error = problem,
                                    // With a keyboard, a new bot's page opens ready for its name to be typed.
                                    autofocus = isDesktop,
                                )
                            } else {
                                NameRow(
                                    title,
                                    label = stringResource(Res.string.bots_title),
                                    placeholder = botPreviewTitle(bot, slug, autoTitle, typedTitle = "", emptyFallback = ""),
                                    worn, shownPicture, faceLabel, turn,
                                )
                            }
                            LunaHermesDivider()
                            PlainField(
                                description,
                                stringResource(Res.string.bots_description),
                                inset,
                                placeholder = if (known) stringResource(Res.string.bots_description_placeholder) else null,
                                maxLines = 5,
                                enabled = known,
                                reading = onTheWay,
                            )
                            if (!known && !reading) {
                                LunaHermesDivider()
                                LunaHermesFittedRow(inset.padding(vertical = 10.dp), controls = {
                                    Button(stringResource(Res.string.app_try_again), onClick = { readings++ }, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
                                }) {
                                    Text(stringResource(Res.string.moon_people_unread), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                                }
                            }
                            if (bot == null) {
                                LunaHermesDivider()
                                if (FormPart.Title in opened) {
                                    PlainField(
                                        title,
                                        stringResource(Res.string.bots_title),
                                        inset,
                                        placeholder = autoTitle.ifEmpty { stringResource(Res.string.bots_title_example) },
                                        singleLine = true,
                                        autofocus = true,
                                    )
                                } else {
                                    FoldedRow(stringResource(Res.string.bots_title), typedTitle.trim().ifEmpty { stringResource(Res.string.moon_people_title_default) }) { opened += FormPart.Title }
                                }
                            }
                            LunaHermesDivider()
                            if (FormPart.Persona in opened) {
                                PlainField(
                                    soul,
                                    stringResource(Res.string.bots_persona),
                                    inset,
                                    placeholder = if (bot == null) stringResource(Res.string.bots_persona_placeholder) else null,
                                    note = stringResource(Res.string.bots_persona_detail),
                                    maxLines = 12,
                                    enabled = known,
                                    reading = onTheWay,
                                )
                            } else {
                                val gist = personaGist(soul.text.toString())
                                FoldedRow(
                                    stringResource(Res.string.bots_persona),
                                    when {
                                        gist.isNotEmpty() -> gist
                                        bot == null -> stringResource(Res.string.moon_people_persona_default)
                                        known -> stringResource(Res.string.moon_people_persona_none)
                                        reading -> stringResource(Res.string.bots_reading_details, bot.label)
                                        else -> stringResource(Res.string.journey_unreadable)
                                    },
                                ) { opened += FormPart.Persona }
                            }
                            // Its earlier versions, presets, the catalog and the unsaved draft, which opens the persona to be offered.
                            if (bot != null) PersonaTools(bot, soul, details?.soul, shown = FormPart.Persona in opened, onDraft = { opened += FormPart.Persona })
                            LunaHermesDivider()
                            if (FormPart.Look in opened) {
                                Column(inset.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    FieldName(stringResource(Res.string.moon_people_look), lit = false)
                                    LookPicker(
                                        worn, shape, color, hasWorld, covered = shownPicture != null,
                                        onShape = { shape = it; if (it == null) color = null; uncover() },
                                        onColor = { color = it; uncover() },
                                    )
                                    if (bot == null) {
                                        FieldNote(stringResource(Res.string.moon_people_photo_later), wrong = false)
                                    } else {
                                        PhotoKeys(hasPhoto = shownPicture != null, enabled = busy == null, onPick = pickPhoto, onRemove = uncover, onDrawn = { photo = PhotoEdit.Picked(it); photoProblem = null })
                                        photoProblem?.let { FieldNote(it, wrong = true) }
                                    }
                                }
                            } else {
                                val look = when {
                                    shownPicture != null -> Res.string.moon_people_look_photo
                                    !wearsWorld(worn, picture = null) -> Res.string.moon_people_look_own
                                    worn.isHermes -> Res.string.moon_people_look_moon
                                    else -> Res.string.moon_people_look_world
                                }
                                FoldedRow(stringResource(Res.string.moon_people_look), stringResource(look)) { opened += FormPart.Look }
                                photoProblem?.let { FieldNote(it, wrong = true, inset) }
                            }
                        }
                        if (bot == null) {
                            LunaGroup(stringResource(Res.string.moon_people_start_from), flat = true) {
                                LunaLinkRow(
                                    stringResource(Res.string.mbots_persona_catalog),
                                    stringResource(Res.string.moon_people_catalog_detail),
                                    Glyphs.BookOpen,
                                    onClick = { if (busy == null) choosingTemplate = true },
                                )
                                // Or a bot from a file exported here or by Desktop (memorybots/BotTransfer.kt).
                                BotImportEntry(taken, onImported)
                            }
                        } else {
                            LunaGroup(stringResource(Res.string.moon_people_may), flat = true) {
                                LunaLinkRow(
                                    stringResource(Res.string.bots_capabilities),
                                    stringResource(Res.string.bots_capabilities_detail, bot.label),
                                    Glyphs.Blocks,
                                    onClick = onCapabilities,
                                )
                                if (onRoutines != null) {
                                    LunaLinkRow(stringResource(Res.string.bots_routines), stringResource(Res.string.moon_people_routines_detail), Glyphs.CalendarClock, onClick = onRoutines)
                                }
                                LunaLinkRow(
                                    stringResource(Res.string.bots_config),
                                    stringResource(Res.string.bots_config_detail, bot.label),
                                    Glyphs.SlidersHorizontal,
                                    onClick = onConfig,
                                )
                            }
                            LunaGroup(stringResource(Res.string.bots_how_it_works)) {
                                val listed = live ?: bot
                                val model = listed.model?.takeIf { it.isNotBlank() }
                                LunaValueRow(
                                    stringResource(Res.string.bots_model),
                                    detail = listed.provider?.takeIf { model != null && it.isNotBlank() }?.let { displayProviderName(it) },
                                    value = model?.let { displayModelName(it) } ?: stringResource(Res.string.bots_model_default),
                                    onClick = onPickModel,
                                )
                                // One real turn to test the model with, after a yes (BotModelCheck.kt).
                                BotModelCheckRow(bot.name, listed.model, listed.provider)
                            }
                            // Hermes's voices, with samples, and the phone's (VoiceOutput3BotVoices.kt).
                            LunaGroup(stringResource(Res.string.moon_people_sound)) { VoiceOutput3BotVoiceRows(bot.name, bot.label) }
                            BotMemorySection(bot)
                            LunaGroup(title = null, flat = true) {
                                // To a file, for another Hermes (memorybots/BotTransfer.kt).
                                BotExportRow(bot)
                                // The gateway keeps its primary profile.
                                if (onDelete != null && bot.name != Bot.DEFAULT) DeleteRow(stringResource(Res.string.bots_delete)) { deleting = true }
                            }
                        }
                    }
                    if (saves && !pinned) {
                        EditorFoot(
                            bot == null, status, wrong = busy == null && saveError != null, canSubmit, busy != null, onBack, submit,
                            Modifier.widthIn(max = BotPageWidth).padding(start = PageGutter, end = PageGutter, top = 24.dp),
                        )
                    }
                    Spacer(Modifier.height(28.dp))
                    // The foot keeps clear of the system's bar itself.
                    if (!saves || !pinned) Spacer(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)))
                }
                // The desktop's scrollbar, at the window's edge and bounded to the scrollable form.
                VerticalScrollbar(scroll, Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(vertical = 2.dp, horizontal = 1.dp))
            }
            val motion = lunaMotionAllowed()
            AnimatedVisibility(
                visible = saves && pinned,
                enter = if (motion) slideInVertically { it } else EnterTransition.None,
                exit = if (motion) slideOutVertically { it } else ExitTransition.None,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        // While one types, the line at the page's end is the one being written: it isn't veiled.
                        .horizon(veil = if (typing) 0.dp else HorizonBarVeil)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    EditorFoot(
                        bot == null, status, wrong = busy == null && saveError != null, canSubmit, busy != null, onBack, submit,
                        Modifier.widthIn(max = BotPageWidth).padding(start = PageGutter, end = PageGutter, top = HorizonRise + 14.dp, bottom = 14.dp),
                    )
                }
            }
        }
    }
    if (choosingTemplate) BotTemplatePicker(soul, description, onDismiss = { choosingTemplate = false })
    SoulReviewDialog(soulReview)
    if (bot != null && onDelete != null) DeleteBotDialog(bot.takeIf { deleting }, onDismiss = { deleting = false }, onConfirm = { onDelete() })
}

/** What is folded away on the page until it is wanted. */
private enum class FormPart { Title, Persona, Look }

/** What Save would send of a bot's page: null, or nothing in it, for what is as it was. */
private class BotChanges(val description: String?, val soul: String?, val look: Map<String, JsonElement?>, val photo: PhotoEdit) {
    val none: Boolean get() = description == null && soul == null && look.isEmpty() && photo == PhotoEdit.Unchanged
}

/** The page's ground. The bottom of the window is left to what stands there: the foot, or the end of the page. */
@Composable
private fun EditorSurface(content: @Composable BoxWithConstraintsScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Theme[colors][background]).skyBackground()) {
        // Block taps through empty space without consuming gestures on the editor's own controls.
        Box(Modifier.matchParentSize().coverPointer())
        BoxWithConstraints(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).imePadding(),
            content = content,
        )
    }
}

/** The bot's name at the head of its page as it is typed: a new bot's name, or its title edited. */
internal fun botPreviewTitle(
    bot: Bot?,
    slug: String,
    autoTitle: String,
    typedTitle: String,
    emptyFallback: String,
): String = typedTitle.trim().ifEmpty {
    autoTitle.ifEmpty {
        when {
            bot != null -> bot.displayName?.trim()?.takeIf { it.isNotEmpty() }
                ?: if (bot.name.equals(Bot.DEFAULT, ignoreCase = true)) "Hermes" else displayNameFor(bot.name, "")
            slug.isNotEmpty() -> displayNameFor(slug, "")
            else -> emptyFallback
        }
    }
}

/** What ends the page: Make bot or Save, over the whole width on a phone and with Cancel beside it on a desktop, and [status], what is going on or went [wrong]. */
@Composable
private fun EditorFoot(
    making: Boolean,
    status: String?,
    wrong: Boolean,
    ready: Boolean,
    busy: Boolean,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier,
) {
    val action = stringResource(if (making) Res.string.bots_make else Res.string.bots_save)
    val note: @Composable () -> Unit = {
        if (status != null) CopyableOnDesktop { Text(status, style = Theme[typography][bodySmall], color = Theme[colors][if (wrong) danger else textSecondary]) }
    }
    if (LocalDesktopLayout.current) {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { note() }
            Button(stringResource(Res.string.common_cancel), onClick = onBack, variant = ButtonVariant.Ghost, enabled = !busy)
            Tooltip(keysLabel("Ctrl+S")) { Button(action, onClick = onSubmit, modifier = Modifier.widthIn(min = 120.dp), enabled = ready, loading = busy) }
        }
    } else {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            note()
            Button(action, onClick = onSubmit, modifier = Modifier.fillMaxWidth(), size = ButtonSize.Large, enabled = ready, loading = busy)
        }
    }
}

/** A photo in the look's place: one of the user's own, or one the gateway's image model draws. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoKeys(hasPhoto: Boolean, enabled: Boolean, onPick: () -> Unit, onRemove: () -> Unit, onDrawn: (ByteArray) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            stringResource(if (hasPhoto) Res.string.bots_photo_change else Res.string.bots_photo_choose),
            onClick = onPick,
            variant = ButtonVariant.Secondary,
            size = ButtonSize.Small,
            enabled = enabled,
        )
        if (hasPhoto) Button(stringResource(Res.string.bots_photo_remove), onClick = onRemove, variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = enabled)
        // On a tap, and paid for as any picture is (appearance3/Appearance3BotPicture.kt).
        Appearance3BotPictureButton(enabled, onDrawn)
    }
}

/** What the editor does to a bot's picture on Save. */
sealed interface PhotoEdit {
    /** Left as it is: nothing is sent. */
    data object Unchanged : PhotoEdit

    /** Taken away: the bot wears its shape again. */
    data object Removed : PhotoEdit

    /** A new picture, a square PNG ready for the gateway. */
    class Picked(val png: ByteArray) : PhotoEdit
}
