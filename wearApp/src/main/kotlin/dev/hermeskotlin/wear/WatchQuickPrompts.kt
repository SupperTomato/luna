package dev.hermeskotlin.wear

import android.content.Context
import android.graphics.Paint
import android.util.TypedValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import dev.hermeskotlin.wearlink.WatchQuickPrompt

/*
 * B1-8: quick prompts on the watch, chosen on the phone (Settings › Voice › Voice chat › Quick prompts on the watch, from
 * the composer's saved prompts; none by default, so the tile looks as it did). The first ones are keys on Luna's tile, all
 * of them on the watch's own Quick prompts page (a row on the home, a key on the talk page at rest). A tap sends the
 * prompt to the chat the watch is on, as the mic button would: the chat picked on the watch is where the person is
 * talking (a new chat when "New chat" is picked). A tile tap carries a token only Luna's own tile knows, so another app
 * can't send a prompt by starting Luna.
 */

/**
 * How many prompts the tile shows: up to [WatchQuickPrompt.TILE], one fewer under the counts' line and one fewer where they
 * stand on [tall] keys, so that it fits a small round screen. The first always does.
 */
internal fun lunaTilePromptCount(counts: Boolean, prompts: Int, tall: Boolean = false): Int =
    minOf(prompts, (WatchQuickPrompt.TILE - (if (counts) 1 else 0) - (if (tall) 1 else 0)).coerceAtLeast(1))

/**
 * Whether [prompts], as the tile's keys from the one at [row] on, need keys of two lines: cut off after two words, a prompt
 * no longer says what it asks.
 */
internal fun lunaTilePromptsTall(context: Context, prompts: List<WatchQuickPrompt>, row: Int): Boolean {
    val metrics = context.resources.displayMetrics
    val paint = Paint().apply { textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TILE_PROMPT_TEXT, metrics) }
    return prompts.withIndex().any { (i, prompt) ->
        paint.measureText(prompt.label) > (TILE_PROMPT_WIDTHS[row + i] - 2 * TILE_PROMPT_SIDE) * metrics.density
    }
}

/** The prompt a tile tap asks for: [id] among [prompts], only with the tile's [token]. */
internal fun watchQuickPromptFor(id: String?, token: String?, expected: String, prompts: List<WatchQuickPrompt>): WatchQuickPrompt? {
    if (id == null || token == null || token != expected) return null
    return prompts.firstOrNull { it.id == id }
}

/** A launch of [MainActivity] that sends [prompt] (with the tile's token, [WatchTalk5Prefs.promptToken]). */
internal fun lunaTilePromptLaunch(context: Context, prompt: WatchQuickPrompt, token: String): ModifiersBuilders.Clickable {
    val activity = ActionBuilders.AndroidActivity.Builder()
        .setPackageName(context.packageName)
        .setClassName(MainActivity::class.java.name)
        .addKeyToExtraMapping(MainActivity.EXTRA_PROMPT, ActionBuilders.AndroidStringExtra.Builder().setValue(prompt.id).build())
        .addKeyToExtraMapping(MainActivity.EXTRA_PROMPT_TOKEN, ActionBuilders.AndroidStringExtra.Builder().setValue(token).build())
        .build()
    return ModifiersBuilders.Clickable.Builder()
        .setId("prompt:${prompt.id}")
        .setOnClick(ActionBuilders.LaunchAction.Builder().setAndroidActivity(activity).build())
        .build()
}

/**
 * One prompt as a soft key on the tile, [width] wide (narrower further down the round screen), its label on one line or, on
 * a [tall] key, on two, cut with … when longer still. [face] is the key's colour and [ink] its words'.
 */
internal fun lunaTilePromptKey(
    context: Context,
    prompt: WatchQuickPrompt,
    click: ModifiersBuilders.Clickable,
    width: Float,
    tall: Boolean,
    face: Int,
    ink: Int,
): LayoutElementBuilders.LayoutElement =
    LayoutElementBuilders.Box.Builder()
        .setWidth(dp(width))
        .setHeight(dp(if (tall) TILE_TALL_HEIGHT else TILE_PROMPT_HEIGHT))
        .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
        .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
        .setModifiers(
            ModifiersBuilders.Modifiers.Builder()
                .setClickable(click)
                .setBackground(
                    ModifiersBuilders.Background.Builder()
                        .setColor(argb(face))
                        .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(if (tall) TILE_TALL_CORNER else TILE_PROMPT_HEIGHT / 2)).build())
                        .build(),
                )
                .setPadding(ModifiersBuilders.Padding.Builder().setStart(dp(TILE_PROMPT_SIDE)).setEnd(dp(TILE_PROMPT_SIDE)).build())
                .setSemantics(ModifiersBuilders.Semantics.Builder().setContentDescription(context.getString(R.string.port5_qp_ask, prompt.label)).build())
                .build(),
        )
        .addContent(
            LayoutElementBuilders.Text.Builder()
                .setText(prompt.label)
                .setMaxLines(if (tall) 2 else 1)
                .setMultilineAlignment(LayoutElementBuilders.TEXT_ALIGN_CENTER)
                .setOverflow(LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE)
                .setFontStyle(LayoutElementBuilders.FontStyle.Builder().setSize(sp(TILE_PROMPT_TEXT)).setColor(argb(ink)).build())
                .build(),
        )
        .build()

/** The prompt keys' widths, top to bottom: a round screen narrows towards its foot. */
internal val TILE_PROMPT_WIDTHS = floatArrayOf(136f, 124f, 100f)
internal const val TILE_PROMPT_HEIGHT = 28f
private const val TILE_PROMPT_SIDE = 10f

/** The same for keys of two lines, and for the only one there is room for under the counts' line. */
internal val TILE_TALL_WIDTHS = floatArrayOf(148f, 118f)
internal const val TILE_TALL_ALONE = 138f
private const val TILE_TALL_HEIGHT = 42f
private const val TILE_TALL_CORNER = 16f
private const val TILE_PROMPT_TEXT = 13f

/** The watch's Quick prompts page: each prompt the phone picked; a tap sends it ([onPick]). */
@Composable
internal fun WatchQuickPromptsScreen(onPick: (WatchQuickPrompt) -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { WatchTalk5Prefs.of(context) }
    val settings by prefs.settings.collectAsState()
    LunaQuickPromptsView(settings.prompts, onPick)
}

/** The page itself, from plain values (the snapshot test draws it too): things one says, so they stand in the serif. */
@Composable
internal fun LunaQuickPromptsView(prompts: List<WatchQuickPrompt>, onPick: (WatchQuickPrompt) -> Unit) {
    val state = rememberTransformingLazyColumnState()
    LunaWatchList(state) {
        item { WatchHeading(stringResource(R.string.port5_qp_title)) }
        for (prompt in prompts) item(key = prompt.id) {
            WatchSaying(prompt.label, actionLabel = stringResource(R.string.port5_qp_ask, prompt.label)) { onPick(prompt) }
        }
    }
}
