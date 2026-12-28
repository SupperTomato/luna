package dev.hermeskotlin.ui.connect

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.LunarLimb
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.skyBackground
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.prompt
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.wordmark
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.home.lunaNight
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.rememberLunaPress
import dev.hermeskotlin.ui.windowControlsHeight
import org.jetbrains.compose.resources.stringResource

/*
 * The first run's own two pages, its beginning and its end: few words, the keys, and the Moon between them. The steps in
 * between are Connect and the sign-in, which a gateway added later uses too.
 */

/**
 * The welcome: Luna's name in the largest serif, a line under it, and the Moon's own horizon from low orbit, from edge to
 * edge of the page and dark again where the keys stand. One key connects; the other scans a pairing code ([onScan]),
 * where the app can, or else brings back a backup ([onRestore]), which the next page offers as well. A small line
 * explains Hermes to someone who has none yet.
 */
@Composable
internal fun LunaWelcomeView(onStart: () -> Unit, onRestore: (() -> Unit)?, onScan: (() -> Unit)? = null) {
    var explained by rememberSaveable { mutableStateOf(false) }
    MoonPage(
        // By day a moon in porcelain, wider than a phone, so that its edge is a horizon too.
        disc = if (lunaNight()) null else 1.3f,
        words = { fit, height ->
            Column(
                Modifier.padding(start = PageGutter, end = PageGutter, top = windowControlsHeight() + (height * 0.065f).coerceIn(12.dp, 58.dp)),
                verticalArrangement = Arrangement.spacedBy(if (fit.short) 8.dp else 14.dp),
            ) {
                Text(
                    stringResource(Res.string.luna_shell_wordmark),
                    style = Theme[typography][wordmark]
                        .copy(fontSize = 92.sp, lineHeight = 88.sp, letterSpacing = (-0.045).em, lineHeightStyle = CloseLine)
                        .atMost((height * 0.11f).coerceIn(56.dp, 92.dp)),
                    color = Theme[colors][textColor],
                    singleLine = true,
                    modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(Res.string.moon_entry_welcome_line), style = Theme[typography][prompt], color = Theme[colors][textSecondary])
            }
        },
        keys = { fit ->
            Column(
                keyColumn(fit),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = if (fit.sideBySide) Alignment.Start else Alignment.CenterHorizontally,
            ) {
                val size = keySize(fit)
                EntryKeys(beside = fit.sideBySide) {
                    Button(stringResource(Res.string.moon_entry_welcome_connect), onStart, size = size)
                    if (onScan != null) {
                        Button(stringResource(Res.string.moon_entry_welcome_scan), onScan, variant = ButtonVariant.Secondary, size = size)
                    } else if (onRestore != null) {
                        Button(stringResource(Res.string.luna_onb_welcome_restore), onRestore, variant = ButtonVariant.Secondary, size = size)
                    }
                }
                Box(
                    Modifier
                        .heightIn(min = MinTouchTarget)
                        .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                        .handCursor()
                        .clickable(role = Role.Button) { explained = true }
                        // On the line of the page's words where the keys stand at the start.
                        .padding(horizontal = if (fit.sideBySide) PageGutter - PageCardSide - EntryFieldInset else 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(Res.string.moon_entry_welcome_how),
                        style = Theme[typography][bodySmall],
                        color = Theme[colors][textSecondary],
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
    )
    HowItWorksSheet(explained, onDismiss = { explained = false }, onStart = onStart)
}

/** One line of large type stands as close as its leading says, without the room its font would like over and under it. */
private val CloseLine = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** Where the keys of a [MoonPage] stand. In a wide window that is under the words, no wider than they need to be. */
private fun keyColumn(fit: EntryFit): Modifier =
    Modifier.padding(horizontal = PageCardSide + EntryFieldInset).then(if (fit.sideBySide) Modifier.widthIn(max = 500.dp) else Modifier)

private fun keySize(fit: EntryFit): ButtonSize = if (fit.short) ButtonSize.Medium else ButtonSize.Large

/**
 * What Hermes is and how Luna gets to it: three steps, each a moon fuller than the one before, as the moon beside Back
 * will be, and the key that starts.
 */
@Composable
private fun HowItWorksSheet(visible: Boolean, onDismiss: () -> Unit, onStart: () -> Unit) {
    BottomSheet(visible, onDismiss) {
        SheetHeader(stringResource(Res.string.moon_entry_how_title))
        Column(
            Modifier.weight(1f, fill = false).verticalScrollWithBar().padding(horizontal = SheetGutter, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            HowStep(1, stringResource(Res.string.moon_entry_how_home_title), stringResource(Res.string.moon_entry_how_home))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HowStep(2, stringResource(Res.string.moon_entry_how_start_title), stringResource(Res.string.moon_entry_how_start))
                EntryCommand(DASHBOARD_COMMAND)
            }
            HowStep(3, stringResource(Res.string.moon_entry_how_connect_title), stringResource(Res.string.moon_entry_how_connect))
        }
        Button(
            stringResource(Res.string.moon_entry_welcome_connect),
            onClick = {
                onDismiss()
                onStart()
            },
            size = ButtonSize.Large,
            modifier = Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 12.dp),
        )
    }
}

@Composable
private fun HowStep(step: Int, title: String, words: String) = EntryNews(title, words, Modifier, lit = firstRunMoon(step).litFraction.toFloat())

/**
 * The first run's last step, once signed in to [host]: the moon is full. What to start with is a real question: a tap on
 * one opens the chats and asks it there ([onAsk]). Try Talk starts a voice chat instead, and Go to my chats (or Back)
 * opens them with neither. The chats take a moment to open: until they do, what was tapped shows that it's under way, and
 * another tap does nothing, since it would ask something else or open them twice.
 */
@Composable
internal fun LunaTryView(host: String, onTalk: () -> Unit, onChats: () -> Unit, onAsk: (String) -> Unit = {}) {
    val questions = listOf(
        stringResource(Res.string.moon_entry_ask_help),
        stringResource(Res.string.moon_entry_ask_know),
        stringResource(Res.string.moon_entry_ask_computer),
    )
    val talk = stringResource(Res.string.luna_onb_try_talk)
    val chats = stringResource(Res.string.luna_onb_try_chats)
    var picked by remember { mutableStateOf<String?>(null) }
    fun pick(words: String, go: () -> Unit) {
        if (picked != null) return
        picked = words
        go()
    }
    PlatformBackHandler(enabled = true) { pick(chats, onChats) }
    MoonPage(
        disc = 0.9f,
        words = { fit, _ ->
            Column(if (fit.sideBySide) Modifier.widthIn(max = 500.dp) else Modifier) {
                EntryTop(onBack = null, step = FIRST_RUN_STEPS)
                Column(Modifier.padding(start = PageCardSide, end = PageCardSide, top = 2.dp)) {
                    EntryQuestion(stringResource(Res.string.moon_entry_try_title), stringResource(Res.string.moon_entry_try_detail, host), fit.short)
                    Column(Modifier.padding(top = if (fit.short) 6.dp else 16.dp)) {
                        for (question in questions) FirstQuestion(question, asked = picked == question) { pick(question) { onAsk(question) } }
                    }
                }
            }
        },
        keys = { fit ->
            EntryKeys(beside = fit.sideBySide, keyColumn(fit)) {
                Button(talk, { pick(talk, onTalk) }, size = keySize(fit), loading = picked == talk)
                Button(chats, { pick(chats, onChats) }, variant = ButtonVariant.Secondary, size = keySize(fit), loading = picked == chats)
            }
        },
    )
}

/**
 * A question to start with, in the serif the user's own words have in a chat, by the small world of the chat it opens.
 * Once [asked], the world has a half moon until that chat is there, and a screen reader hears that it's opening.
 */
@Composable
private fun FirstQuestion(words: String, asked: Boolean, onAsk: () -> Unit) {
    val state = if (asked) stringResource(Res.string.chat_screen_opening) else null
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(role = Role.Button, onClick = onAsk)
            .then(if (state != null) Modifier.semantics { stateDescription = state } else Modifier)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(words, size = LunaMarkColumn, mark = if (asked) WorldMark(0.5f, PhaseTone.Working) else null)
        Text(words, style = Theme[typography][headingStyle], color = Theme[colors][textColor], modifier = Modifier.weight(1f))
        // As on the composer's key: a tap sends it.
        UnstyledIcon(Glyphs.ArrowUp, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(18.dp))
    }
}

/** The parts of a [MoonPage], in the order they're measured: the Moon has what the others leave. */
private enum class MoonPart { Keys, Words, Moon }

/**
 * The frame of the first run's first and last page: [words] at the top, [keys] at the foot, and the Moon in what is left
 * between them, under the page's stars: its horizon, or the full moon [disc] as wide as that share of the room. The words
 * scroll where they must and the keys never do; the Moon is what gives way ([moonPlace]).
 */
@Composable
private fun MoonPage(disc: Float?, words: @Composable (EntryFit, Dp) -> Unit, keys: @Composable (EntryFit) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().skyBackground(stars = true)) {
        val fit = entryFit(maxWidth, maxHeight, LocalDensity.current.fontScale)
        val height = maxHeight
        val column = Modifier.widthIn(max = if (fit.sideBySide) EntryTwoWide else EntryOneWide).fillMaxWidth()
        val scroll = rememberScrollState()
        val up = rememberMoonrise()
        CompositionLocalProvider(LocalIndication provides rememberLunaPress()) {
            SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
                val across = constraints.maxWidth
                val down = constraints.maxHeight
                val foot = subcompose(MoonPart.Keys) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.TopCenter,
                    ) { Box(column) { keys(fit) } }
                }.single().measure(Constraints(maxWidth = across, maxHeight = down))
                val head = subcompose(MoonPart.Words) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fadeWhereMore(scroll)
                            .verticalScroll(scroll)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)),
                        contentAlignment = Alignment.TopCenter,
                    ) { Box(column) { words(fit, height) } }
                }.single().measure(Constraints(maxWidth = across, maxHeight = (down - foot.height).coerceAtLeast(0)))
                val place = moonPlace(across.toDp(), words = head.height.toDp(), keys = (down - foot.height).toDp(), disc = disc)
                val moon = place?.let {
                    subcompose(MoonPart.Moon) { MoonBetween(it, whole = disc != null, up) }.single()
                        .measure(Constraints.fixed(it.width.roundToPx(), it.height.roundToPx()))
                }
                layout(across, down) {
                    if (place != null) moon?.placeRelative(place.left.roundToPx(), place.top.roundToPx())
                    head.placeRelative(0, 0)
                    foot.placeRelative(0, down - foot.height)
                }
            }
        }
    }
}

/**
 * Where the Moon stands on a [MoonPage]: its picture's corner and size, how far down the picture its ground begins
 * ([horizon]) and is dark again ([dark]), and whether it stands [beside] the words.
 */
@Immutable
internal data class MoonPlace(
    val left: Dp,
    val top: Dp,
    val width: Dp,
    val height: Dp,
    val horizon: Dp,
    val dark: Dp,
    val beside: Boolean = false,
)

/**
 * The Moon's place in a window [width] across whose words end [words] down and whose keys begin [keys] down: the picture
 * of its horizon, or with [disc] the whole Moon as wide as that share of the room. It lies under the words from edge to
 * edge. Where they leave it too little height, it stands beside them in a window that has the width, and is left out of
 * one that doesn't: the words and the keys come first.
 */
internal fun moonPlace(width: Dp, words: Dp, keys: Dp, disc: Float?): MoonPlace? {
    val dark = keys - OverKeys
    val under = words + (keys - words) * 0.2f
    val beside = width >= BesideFrom && dark - under < keys * 0.4f
    val left = if (beside) width * 0.42f else 0.dp
    val ground = if (beside) keys * 0.22f else under
    val shown = dark - ground
    if (shown < LeastMoon) return null
    val room = width - left
    if (disc != null) {
        val across = minOf(room * disc, LargestDisc)
        return MoonPlace(left + (room - across) / 2, ground, across, across, horizon = 0.dp, dark = shown, beside = beside)
    }
    // Never so small that it would end over the keys.
    val across = maxOf(room, LimbWidth, shown / (1f - LIMB_HORIZON) * LIMB_SHAPE)
    val tall = across / LIMB_SHAPE
    val sky = tall * LIMB_HORIZON
    return MoonPlace(left, ground - sky, room, tall, horizon = sky, dark = sky + shown, beside = beside)
}

/** The Moon is dark this far over the keys. */
private val OverKeys = 12.dp

/** With less of it to see than this, it would only be a stripe between the words and the keys. */
private val LeastMoon = 110.dp

/** As wide as a window has to be for the Moon to stand beside the words. */
private val BesideFrom = 600.dp

/** How wide the picture of the horizon is drawn, a phone showing the middle of it, and how large a whole Moon gets. */
private val LimbWidth = 760.dp
private val LargestDisc = 900.dp

/** The horizon picture's width by its height, and how far down it the horizon is at its highest. */
private const val LIMB_SHAPE = 1648f / 1200f
private const val LIMB_HORIZON = 0.1f

/** The Moon as [place] has it. It's the page's picture, so a screen reader names it. */
@Composable
private fun MoonBetween(place: MoonPlace, whole: Boolean, up: State<Float>) {
    val spoken = stringResource(Res.string.luna_onb_moon)
    Box(Modifier.semantics { contentDescription = spoken }.moonlight(place, whole, up)) {
        if (whole) {
            RealMoon(place.width, phase = MoonPhase.Full)
        } else {
            // Its light falls from the left: beside the words, more of that side is in the frame.
            LunarLimb(Modifier.fillMaxSize(), alignment = BiasAlignment(if (place.beside) -0.5f else 0.32f, -1f))
        }
    }
}

/**
 * Draws the Moon as light that comes [up] with the page. The horizon's own black sky adds nothing to the page's, so the
 * stars stay in it. It thins out down to where the keys begin, and toward the words where they stand beside it.
 */
private fun Modifier.moonlight(place: MoonPlace, whole: Boolean, up: State<Float>): Modifier = drawWithCache {
    // By day a whole moon lies on a soft shade that reaches past its edge.
    val area = Rect(Offset.Zero, size).inflate(if (whole) size.width * 0.16f else 0f)
    val from = place.horizon.toPx()
    val dark = place.dark.toPx()
    val span = dark - from
    // Masks, not colours: what's under black stays, what's under clear goes.
    val clear = Color.Transparent
    val solid = Color.Black
    val fall = Brush.verticalGradient(
        0f to (if (whole) solid else clear),
        from * 0.5f / dark to solid,
        (from + span * 0.2f) / dark to solid,
        (from + span * 0.48f) / dark to solid.copy(alpha = 0.75f),
        1f to clear,
        startY = 0f,
        endY = dark,
    )
    val turned = layoutDirection == LayoutDirection.Rtl
    val aside = if (!place.beside) null else Brush.horizontalGradient(
        0f to clear,
        1f to solid,
        startX = if (turned) size.width else 0f,
        endX = size.width * if (turned) 0.55f else 0.45f,
    )
    val light = Paint().apply { if (!whole) blendMode = BlendMode.Screen }
    onDrawWithContent {
        light.alpha = up.value
        val canvas = drawContext.canvas
        canvas.save()
        canvas.translate(0f, (1f - up.value) * Rise.toPx())
        canvas.saveLayer(area, light)
        drawContent()
        drawRect(fall, topLeft = area.topLeft, size = area.size, blendMode = BlendMode.DstIn)
        if (aside != null) drawRect(aside, topLeft = area.topLeft, size = area.size, blendMode = BlendMode.DstIn)
        canvas.restore()
        canvas.restore()
    }
}

/** How far the Moon has come up since the page opened, 0 to 1. It's up at once where nothing may move. */
@Composable
private fun rememberMoonrise(): State<Float> {
    val moves = lunaMotionAllowed()
    val up = remember { Animatable(if (moves) 0f else 1f) }
    LaunchedEffect(up) { if (up.value < 1f) up.animateTo(1f, tween(RISE_MILLIS, easing = LinearOutSlowInEasing)) }
    return up.asState()
}

/** How far below its place the Moon starts, and how long it takes to come up. */
private val Rise = 28.dp
private const val RISE_MILLIS = 1400
