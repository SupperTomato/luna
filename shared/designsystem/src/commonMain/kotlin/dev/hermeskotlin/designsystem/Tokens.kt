package dev.hermeskotlin.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import com.composeunstyled.theme.ThemeProperty
import com.composeunstyled.theme.ThemeToken

/*
 * Design tokens. Components read these through `Theme[colors][...]` — never raw literals.
 * Values are tuned in HermesTheme.kt. The default look is Luna's own (MoonlightColors.kt): a true black sky lit by the
 * real Moon (Night), or silver paper and ink (Day), with one light, the Moon's. Pages open in Newsreader and are read in
 * Hanken Grotesk; what comes up from the bottom of the screen has the Moon's horizon for an edge. The older styles
 * (graphite and the editor schemes, ThemeColors.kt and DarkStyles.kt) fill the same tokens.
 */

val colors = ThemeProperty<Color>("colors")

/** App backdrop. */
val background = ThemeToken<Color>("background")

/** Default panel/card surface, one step above [background]. */
val surface = ThemeToken<Color>("surface")

/** One step above [surface]: rows and controls inside a card, the pressed state of a surface. */
val surface2 = ThemeToken<Color>("surface_2")

/** Two steps above [surface]: selected rows, the pressed state of [surface2]. */
val surface3 = ThemeToken<Color>("surface_3")

/** A recessed fill for code, commands and terminal output. */
val well = ThemeToken<Color>("well")

/** The raised pick in a segmented control's [well] track. */
val thumb = ThemeToken<Color>("thumb")

/** Floating panels: sheets, dialogs, menus. */
val surfaceElevated = ThemeToken<Color>("surface_elevated")

/** Text inputs. */
val input = ThemeToken<Color>("input")

/** The sessions drawer. */
val sidebar = ThemeToken<Color>("sidebar")

/** The fill and outline of the user's own messages, and the text on them. */
val userBubble = ThemeToken<Color>("user_bubble")
val userBubbleStroke = ThemeToken<Color>("user_bubble_stroke")
val onUserBubble = ThemeToken<Color>("on_user_bubble")

val text = ThemeToken<Color>("text")
val textSecondary = ThemeToken<Color>("text_secondary")
val textTertiary = ThemeToken<Color>("text_tertiary")

/** Below [textTertiary]: placeholders, disabled labels, the quietest metadata. */
val textMuted = ThemeToken<Color>("text_muted")

/** The accent as a fill: primary buttons, toggles, progress, the user's bubble. Text on it is [onAccent]. */
val accent = ThemeToken<Color>("accent")
val onAccent = ThemeToken<Color>("on_accent")

/** The accent as text or an icon on the background: links, selected labels, checkmarks. */
val accentText = ThemeToken<Color>("accent_text")

/** Tinted fill for selected rows, secondary buttons and accent icon circles. */
val accentSoft = ThemeToken<Color>("accent_soft")

/** The words' own colour as a fill, for a strong action that isn't the page's first ("Run now"). */
val inverse = ThemeToken<Color>("inverse")
val onInverse = ThemeToken<Color>("on_inverse")

/** The one hairline used to separate or outline. */
val stroke = ThemeToken<Color>("stroke")

/** Stronger hairline for focused inputs and outlined controls. */
val strokeStrong = ThemeToken<Color>("stroke_strong")

val danger = ThemeToken<Color>("danger")
val success = ThemeToken<Color>("success")
val warning = ThemeToken<Color>("warning")

/** Tints behind a status glyph: the 20–36dp circle or square around it, never a large fill. */
val dangerSoft = ThemeToken<Color>("danger_soft")
val successSoft = ThemeToken<Color>("success_soft")
val warningSoft = ThemeToken<Color>("warning_soft")

// --- Luna (Moonlight). Every scheme fills these too: the older styles from their own colours (ThemeColors.kt). ---

/** The highlight and the shadow of an accent fill: a primary button and the Talk moon run accentHigh → accent → accentLow. */
val accentHigh = ThemeToken<Color>("accent_high")
val accentLow = ThemeToken<Color>("accent_low")

/** The accent as a hairline: a selected chip's edge, a suggestion's outline, a focused field's edge. */
val accentStroke = ThemeToken<Color>("accent_stroke")

/** The accent's soft light: the glow under a primary button, the moon and the Talk button. */
val accentGlow = ThemeToken<Color>("accent_glow")

/** Floating chrome over the screen (the dock, the composer): a glass that lets the sky show through. */
val navGlass = ThemeToken<Color>("nav_glass")

/** What dims the screen behind a sheet or dialog: nearly black at Night, a grey shade by Day. */
val scrim = ThemeToken<Color>("scrim")

/** The dark side of a small drawn moon, a step off the ground so the whole disc shows (PhaseMark). */
val moonDark = ThemeToken<Color>("moon_dark")

/** The line of light along the top of a pane, bright a quarter of the way in (transparent where a scheme has none). */
val highlight = ThemeToken<Color>("highlight")

/** The light that falls on a pane from above, laid over its own fill and gone two thirds of the way down. */
val sheen = ThemeToken<Color>("sheen")

/**
 * The ground of a horizon (Modifier.horizon), what comes up from the bottom of the screen: [horizonHigh] just under its
 * edge, [horizonMid] a third of the way down and [horizonLow] at the foot. All opaque. [limb] is the light on the edge.
 */
val horizonHigh = ThemeToken<Color>("horizon_high")
val horizonMid = ThemeToken<Color>("horizon_mid")
val horizonLow = ThemeToken<Color>("horizon_low")
val limb = ThemeToken<Color>("limb")

/** Something waits for the user (an approval, a question, a count): the copper of an eclipsed moon. An error in passing is [danger]'s; one that stops a page has the eclipse itself over it. */
val eclipse = ThemeToken<Color>("eclipse")

/** Something is under way: the cool light the Earth throws on the Moon's dark side. */
val earthshine = ThemeToken<Color>("earthshine")

/** A card's soft shadow on the page (the day's paper; transparent at Night, where cards are lit from above). */
val cardShadow = ThemeToken<Color>("card_shadow")

/** The shadow under floating elements: the dock, sheets, menus, toasts. */
val lift = ThemeToken<Color>("lift")

/**
 * The sky behind every screen (SkyBackground): a vertical gradient from [skyTop] through [skyMid] to [skyBottom], flat
 * black at night, and the day's soft light at its top right ([skyGlow]). A scheme without a sky sets the three to its
 * background and the glow to transparent.
 */
val skyTop = ThemeToken<Color>("sky_top")
val skyMid = ThemeToken<Color>("sky_mid")

/** Where the sky's gradient ends at the bottom of the screen: the ground at Night, a shade deeper by Day. */
val skyBottom = ThemeToken<Color>("sky_bottom")
val skyGlow = ThemeToken<Color>("sky_glow")

/** The switch's track when off, and its thumb off and on (the on track is the accent's gradient). */
val switchTrackOff = ThemeToken<Color>("switch_track_off")
val switchThumbOff = ThemeToken<Color>("switch_thumb_off")
val switchThumbOn = ThemeToken<Color>("switch_thumb_on")

/**
 * The category tints, seven mineral colours for telling series apart in a chart or a diagram, in [lunaSeriesTints]'
 * order, and kinds apart in a reply's cards. The app's own symbols don't use them: they are all drawn in moonlight.
 */
val tintPeriwinkle = ThemeToken<Color>("tint_periwinkle")
val tintLilac = ThemeToken<Color>("tint_lilac")
val tintMint = ThemeToken<Color>("tint_mint")
val tintRose = ThemeToken<Color>("tint_rose")
val tintAmber = ThemeToken<Color>("tint_amber")
val tintSky = ThemeToken<Color>("tint_sky")
val tintSilver = ThemeToken<Color>("tint_silver")

/** The chart and diagram palette after the accent, in order: periwinkle, mint, rose, lilac, amber, sky. */
val lunaSeriesTints: List<ThemeToken<Color>> = listOf(tintPeriwinkle, tintMint, tintRose, tintLilac, tintAmber, tintSky)

val radii = ThemeProperty<Dp>("radii")

/** Inline code and tiny marks. */
val radiusXSmall = ThemeToken<Dp>("radius_x_small")

/** Icon buttons and small tiles. */
val radiusSmall = ThemeToken<Dp>("radius_small")

/** Code blocks, buttons and fields. */
val radiusMedium = ThemeToken<Dp>("radius_medium")

/** Cards. */
val radiusLarge = ThemeToken<Dp>("radius_large")

/** Dialogs and other large panels. */
val radiusXLarge = ThemeToken<Dp>("radius_x_large")

/** Bottom sheets on phones. */
val radiusSheet = ThemeToken<Dp>("radius_sheet")

/** Pills: buttons, chips, toggles. */
val radiusFull = ThemeToken<Dp>("radius_full")

val typography = ThemeProperty<TextStyle>("typography")

/** Newsreader: the home greeting, a page that is only itself. */
val display = ThemeToken<TextStyle>("display")

/** Newsreader: a sheet's title, a card's big figure. */
val title = ThemeToken<TextStyle>("title")

/** Newsreader, large: a page's own title ("Settings", "Inbox"). */
val pageTitle = ThemeToken<TextStyle>("page_title")

/** Newsreader: a dialog's title, a card's, Markdown headings. A top bar's title is [body], semibold. */
val heading = ThemeToken<TextStyle>("heading")

/** Newsreader: what the user asked, set over its reply as a headline is. Longer ones step down (promptStyle). */
val prompt = ThemeToken<TextStyle>("prompt")

/** Newsreader, quiet: the name of a part of a page ("Today", "Earlier"). */
val section = ThemeToken<TextStyle>("section")
val body = ThemeToken<TextStyle>("body")
val bodySmall = ThemeToken<TextStyle>("body_small")
val label = ThemeToken<TextStyle>("label")
val caption = ThemeToken<TextStyle>("caption")
val code = ThemeToken<TextStyle>("code")

/** A short line over a page's title, in the secondary text colour ("Home server"). */
val eyebrow = ThemeToken<TextStyle>("eyebrow")

/** Newsreader: the app's name ("Luna"). */
val wordmark = ThemeToken<TextStyle>("wordmark")
