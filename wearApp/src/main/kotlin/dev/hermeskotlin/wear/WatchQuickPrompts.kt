package dev.hermeskotlin.wear

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import dev.hermeskotlin.wearlink.WatchQuickPrompt

/*
 * B1-8: quick-prompt chips on the watch, chosen on the phone (Settings › Voice › Voice chat › Quick prompts on the
 * watch, from the composer's saved prompts; none by default, so the tile looks as it did). The first ones are chips on
 * Luna's tile, all of them on the watch's own Quick prompts screen (a pill on the talk screen at rest). A tap sends the
 * prompt to the chat the watch is on, as the mic button would: the chat picked on the watch is where the person is
 * talking (a new chat when "New chat" is picked). A tile tap carries a token only Luna's own tile knows, so another app
 * can't send a prompt by starting Luna.
 */

/** How many prompt chips the tile shows: up to [WatchQuickPrompt.TILE], one fewer under the counts row, so it fits a small round screen. */
internal fun lunaTilePromptCount(counts: Boolean, prompts: Int): Int = minOf(prompts, if (counts) WatchQuickPrompt.TILE - 1 else WatchQuickPrompt.TILE)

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
 * One prompt as a glass chip on the tile, [width] wide (narrower further down the round screen), its label on one line,
 * cut with … when long.
 */
internal fun lunaTilePromptChip(context: Context, prompt: WatchQuickPrompt, click: ModifiersBuilders.Clickable, width: Float, glass: Int, ink: Int): LayoutElementBuilders.LayoutElement =
    LayoutElementBuilders.Box.Builder()
        .setWidth(dp(width))
        .setHeight(dp(TILE_PROMPT_HEIGHT))
        .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
        .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
        .setModifiers(
            ModifiersBuilders.Modifiers.Builder()
                .setClickable(click)
                .setBackground(
                    ModifiersBuilders.Background.Builder()
                        .setColor(argb(glass))
                        .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(TILE_PROMPT_HEIGHT / 2)).build())
                        .build(),
                )
                .setPadding(ModifiersBuilders.Padding.Builder().setStart(dp(10f)).setEnd(dp(10f)).build())
                .setSemantics(ModifiersBuilders.Semantics.Builder().setContentDescription(context.getString(R.string.port5_qp_ask, prompt.label)).build())
                .build(),
        )
        .addContent(
            LayoutElementBuilders.Text.Builder()
                .setText(prompt.label)
                .setMaxLines(1)
                .setOverflow(LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE)
                .setFontStyle(LayoutElementBuilders.FontStyle.Builder().setSize(sp(TILE_PROMPT_TEXT)).setColor(argb(ink)).build())
                .build(),
        )
        .build()

/** The prompt chips' widths, top to bottom: a round screen narrows towards its foot. */
internal val TILE_PROMPT_WIDTHS = floatArrayOf(136f, 124f, 100f)
internal const val TILE_PROMPT_HEIGHT = 24f
private const val TILE_PROMPT_TEXT = 12f

/** The watch's Quick prompts screen: each prompt the phone picked, as a pill; a tap sends it ([onPick]). */
@Composable
internal fun WatchQuickPromptsScreen(onPick: (WatchQuickPrompt) -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { WatchTalk5Prefs.of(context) }
    val settings by prefs.settings.collectAsState()
    LunaQuickPromptsView(settings.prompts, onPick)
}

/** The screen itself, from plain values (the snapshot test draws it too). */
@Composable
internal fun LunaQuickPromptsView(prompts: List<WatchQuickPrompt>, onPick: (WatchQuickPrompt) -> Unit) {
    val state = rememberTransformingLazyColumnState()
    ScreenScaffold(scrollState = state, contentPadding = LunaWatchScrollPadding) { padding ->
        TransformingLazyColumn(state = state, contentPadding = padding, modifier = Modifier.fillMaxSize().watchScrollEdges(state)) {
            item {
                Text(
                    stringResource(R.string.port5_qp_title),
                    style = geist(15, color = Text1),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                )
            }
            for (prompt in prompts) item(key = prompt.id) {
                Box(Modifier.fillMaxWidth().padding(vertical = 3.dp), contentAlignment = Alignment.Center) {
                    LunaWatchPill(prompt.label, icon = null, gold = false, onClick = { onPick(prompt) })
                }
            }
        }
    }
}
