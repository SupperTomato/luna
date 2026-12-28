package dev.hermeskotlin.ui.connect

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaDivider
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import org.jetbrains.compose.resources.stringResource

/*
 * What the entry pages are made of: the moon of the first run, rows and their groups, and the lines that say what
 * happened. The API server's section and the terminal's start page use the rows too.
 */

/** The steps of the first run: finding Hermes, signing in, trying it. */
internal const val FIRST_RUN_STEPS = 3

/** The moon of each step of the first run: a young crescent to connect, a half moon to sign in, full once the user is in. */
internal fun firstRunMoon(step: Int): MoonPhase = when (step) {
    1 -> MoonPhase.CalmCrescent
    2 -> MoonPhase.ofAge(MoonPhase.SYNODIC_DAYS / 4)
    else -> MoonPhase.Full
}

/**
 * How far the first run has come, as a small moon that fills: it takes up where the step before left it and waxes to
 * this one's ([firstRunMoon]). A screen reader hears the step and its name.
 */
@Composable
internal fun FirstRunMoon(step: Int) {
    val moves = lunaMotionAllowed()
    val full = firstRunMoon(step).litFraction.toFloat()
    val lit = remember(step) { Animatable(if (!moves) full else if (step > 1) firstRunMoon(step - 1).litFraction.toFloat() else 0f) }
    LaunchedEffect(lit) { if (moves) lit.animateTo(full, tween(WAX_MILLIS, delayMillis = WAX_AFTER_MILLIS, easing = FastOutSlowInEasing)) }
    val name = stringResource(
        when (step) {
            1 -> Res.string.luna_onb_step_connect
            2 -> Res.string.luna_onb_step_signin
            else -> Res.string.luna_onb_step_try
        },
    )
    PhaseMark(lit.value, size = 18.dp, contentDescription = stringResource(Res.string.moon_entry_step, step, FIRST_RUN_STEPS, name))
}

private const val WAX_MILLIS = 900
private const val WAX_AFTER_MILLIS = 250

/** A group of a page's rows under its name in the serif. They stand on the page itself, told apart by their marks alone. */
@Composable
internal fun LunaOnboardingGroup(labelText: String?, content: @Composable ColumnScope.() -> Unit) {
    LunaGroup(labelText, flat = true, content = content)
}

/** An [EntryRow] whose mark is a glyph in [tint]. [detailMono]: its quiet line is an address, set in code type. */
@Composable
internal fun LunaOnboardingRow(
    icon: ImageVector,
    tint: Color,
    titleText: String,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
    expanded: Boolean? = null,
    detailMono: Boolean = false,
    toggled: Boolean? = null,
    onToggle: (Boolean) -> Unit = {},
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    EntryRow(
        title = titleText,
        detail = detail?.let { if (detailMono) AnnotatedString(it, Theme[typography][code].toSpanStyle()) else AnnotatedString(it) },
        onClick = onClick,
        enabled = enabled,
        expanded = expanded,
        toggled = toggled,
        onToggle = onToggle,
        trailing = trailing,
    ) { EntryMark(icon, tint) }
}

/**
 * One row of a page: its [mark], a title and a quiet line under it, whole however long they are. A row that opens
 * something under itself ([expanded]) has a small arrow right after its title and says so to a screen reader; one that
 * leads elsewhere needs no sign of it. With [enabled] false it keeps its place, its words faint.
 */
@Composable
internal fun EntryRow(
    title: String,
    detail: AnnotatedString? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    expanded: Boolean? = null,
    /** A switch's row: the switch at its end, and the whole row turns it. */
    toggled: Boolean? = null,
    onToggle: (Boolean) -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
    mark: @Composable () -> Unit,
) {
    val state = expanded?.let { stringResource(if (it) Res.string.app_expanded else Res.string.app_collapsed) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (LocalDesktopLayout.current) 48.dp else if (detail == null) 54.dp else 62.dp)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .then(
                when {
                    toggled != null -> Modifier.handCursor(enabled).toggleable(toggled, enabled = enabled, role = Role.Switch, onValueChange = onToggle)
                    onClick != null -> Modifier.handCursor(enabled).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                    else -> Modifier
                },
            )
            .then(if (state != null) Modifier.semantics { stateDescription = state } else Modifier)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(LunaMarkColumn), contentAlignment = Alignment.Center) { mark() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = lunaRowWords, color = Theme[colors][if (enabled) textColor else textMuted], modifier = Modifier.weight(1f, fill = false))
                if (expanded != null) {
                    UnstyledIcon(
                        if (expanded) Glyphs.ChevronUp else Glyphs.ChevronDown,
                        contentDescription = null,
                        tint = Theme[colors][textTertiary],
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            if (detail != null) Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][if (enabled) textTertiary else textMuted])
        }
        if (toggled != null) Switch(toggled) else trailing?.invoke()
    }
}

/** A row's mark: a glyph in two tones, with nothing round it. */
@Composable
internal fun EntryMark(icon: ImageVector, tint: Color = Theme[colors][accentText]) {
    UnstyledIcon(icon.duotone(), contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
}

/** A hairline between two rows of a pane. Rows that stand on the page itself have none: their group leaves it out. */
@Composable
internal fun LunaOnboardingDivider(inset: Boolean = true) {
    Box(
        Modifier
            .lunaDivider()
            .fillMaxWidth()
            .padding(start = if (inset) LunaRowInset + LunaMarkColumn + LunaMarkGap else LunaRowInset, end = LunaRowInset)
            .height(1.dp)
            .background(Theme[colors][stroke]),
    )
}

/** What a row opens, under it and on the line of the page's words. */
@Composable
internal fun LunaOnboardingOpened(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

/** Something to know before going on, such as an address anyone can listen in on: a mark and plain words, nothing round them. */
@Composable
internal fun LunaOnboardingNotice(icon: ImageVector, tint: Color, message: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = LunaRowInset).semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
    ) {
        Box(Modifier.size(LunaMarkColumn), contentAlignment = Alignment.Center) { EntryMark(icon, tint) }
        // One line sits level with the mark's middle; a longer notice runs down from its top.
        Box(Modifier.weight(1f).heightIn(min = LunaMarkColumn), contentAlignment = Alignment.CenterStart) {
            Text(message, style = Theme[typography][bodySmall], color = Theme[colors][textColor])
        }
    }
}

/**
 * What happened, where it happened: a small moon for its state ([lit] of it, in [tone]), the words for it and a quieter
 * line under them. Nothing to press. [live] has a screen reader say it as it appears.
 */
@Composable
internal fun EntryNews(
    words: String,
    detail: String? = null,
    modifier: Modifier = Modifier.padding(horizontal = LunaRowInset),
    lit: Float = 1f,
    tone: PhaseTone = PhaseTone.Lit,
    live: Boolean = false,
) {
    val style = lunaRowWords
    // Level with the first line, however large the text is.
    val line = with(LocalDensity.current) { style.lineHeight.toDp() }
    Row(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { if (live) liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
    ) {
        Box(Modifier.size(LunaMarkColumn, line), contentAlignment = Alignment.Center) { PhaseMark(lit, size = 15.dp, tone = tone) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // What went wrong, or what to do about it, can be copied on a desktop for a bug report.
            CopyableOnDesktop { Text(words, style = style, color = Theme[colors][textColor]) }
            if (detail != null) CopyableOnDesktop { EntryHint(detail) }
        }
    }
}

/** A quiet line of explanation. */
@Composable
internal fun EntryHint(message: String, modifier: Modifier = Modifier) {
    Text(message, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = modifier)
}

/** What went wrong with what was typed, said once, right over the key to try again with. */
@Composable
internal fun EntryProblem(message: String, modifier: Modifier = Modifier) {
    val ink = Theme[colors][danger]
    val style = Theme[typography][bodySmall]
    val line = with(LocalDensity.current) { style.lineHeight.toDp() }
    Row(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(16.dp, line), contentAlignment = Alignment.Center) {
            UnstyledIcon(Glyphs.CircleAlert, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        }
        Box(Modifier.weight(1f)) { CopyableOnDesktop { Text(message, style = style, color = ink) } }
    }
}

/**
 * A quiet line that opens what stands behind the words over it, such as the technical reason for what went wrong. It
 * starts where they do, after the mark they have.
 */
@Composable
internal fun EntryFold(words: String, open: Boolean, onToggle: () -> Unit) {
    val state = stringResource(if (open) Res.string.app_expanded else Res.string.app_collapsed)
    Row(
        Modifier
            // The light under a finger reaches a little past the words on either side.
            .padding(start = LunaRowInset + LunaMarkColumn + LunaMarkGap - FoldReach)
            .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
            .handCursor()
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state }
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = FoldReach),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(words, style = Theme[typography][label], color = Theme[colors][textSecondary], modifier = Modifier.weight(1f, fill = false))
        UnstyledIcon(
            if (open) Glyphs.ChevronUp else Glyphs.ChevronDown,
            contentDescription = null,
            tint = Theme[colors][textTertiary],
            modifier = Modifier.size(14.dp),
        )
    }
}

private val FoldReach = 10.dp

/**
 * Scrolls what it stands on into view when something turns up in it: [on] is there, or another than before. The page's
 * key is in reach however far one has scrolled, so what pressing it brings may be off the screen. What was there as the
 * page opened is left where it is, unless [atOnce]: for a part of the page that comes back with news.
 */
@Composable
internal fun Modifier.broughtIntoView(on: Any?, atOnce: Boolean = false): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val turned by rememberUpdatedState(on)
    LaunchedEffect(requester) {
        snapshotFlow { turned }.drop(if (atOnce) 0 else 1).filterNotNull().collect {
            // Once it's laid out.
            withFrameNanos {}
            requester.bringIntoView()
        }
    }
    return bringIntoViewRequester(requester)
}

/**
 * Something already kept for this address (a token, a login, a certificate): that it's there, how to keep or change it,
 * and a quiet key to let it go. [refused]: it's kept, but was turned down.
 */
@Composable
internal fun EntrySaved(
    words: String,
    forget: String,
    onForget: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    refused: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(words, style = Theme[typography][body], color = Theme[colors][if (refused) danger else textColor])
        if (hint != null) EntryHint(hint)
        Button(
            text = forget,
            onClick = onForget,
            variant = ButtonVariant.Secondary,
            size = ButtonSize.Small,
            modifier = Modifier.padding(top = 8.dp).heightIn(min = MinTouchTarget),
        )
    }
}

/**
 * A command to run on the computer Hermes lives on. One line that scrolls, so a flag never wraps away from its value,
 * with its edge faded while there's more of it; read left to right whichever way the page goes.
 */
@Composable
internal fun EntryCommand(command: String, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier
                .fillMaxWidth()
                .background(Theme[colors][well], RoundedCornerShape(Theme[radii][radiusSmall]))
                .padding(horizontal = 12.dp, vertical = 14.dp),
        ) {
            CopyableOnDesktop {
                Text(
                    command,
                    style = Theme[typography][code],
                    color = Theme[colors][textColor],
                    singleLine = true,
                    modifier = Modifier.fadeWhereMore(scroll, sideways = true).horizontalScroll(scroll),
                )
            }
        }
    }
}

/** What starts Hermes's dashboard where a phone can reach it, as the welcome, the help and an address that is silent show it. */
internal const val DASHBOARD_COMMAND = "hermes dashboard --host 0.0.0.0 --port 9119 --no-open"

/**
 * The light a row's mark is drawn in, by what the row is about. All of them share the one the app's marks have: a row is
 * told from the next by its glyph and its words.
 */
internal object LunaOnbTint {
    val connect: Color @Composable get() = Theme[colors][accentText]
    val key: Color @Composable get() = Theme[colors][accentText]
    val chat: Color @Composable get() = Theme[colors][accentText]
    val plain: Color @Composable get() = Theme[colors][accentText]
}
