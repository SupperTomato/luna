package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.compactCount
import dev.hermeskotlin.core.insights.UsageReport
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.rememberShownMoon
import dev.hermeskotlin.designsystem.components.skyBackground
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.AppMark
import dev.hermeskotlin.ui.chat.rememberMediaActions
import dev.hermeskotlin.ui.chat.usd
import dev.hermeskotlin.ui.resources.*
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The usage card's figures: whose, which days, cost, tokens, chats, model calls and tool calls. */
data class UsagePosterData(
    val who: String,
    val range: String,
    val cost: Double,
    val tokens: Long,
    val chats: Int,
    val calls: Int,
    val toolCalls: Long,
)

fun UsageReport.posterData(who: String, range: String) = UsagePosterData(
    who = who,
    range = range,
    cost = totals.cost,
    tokens = totals.input + totals.output,
    chats = totals.sessions,
    calls = totals.apiCalls,
    toolCalls = tools.sumOf { it.count.toLong() },
)

/** A period's usage as a picture: what it cost, under tonight's Moon, and what that bought. */
@Composable
internal fun UsagePosterCard(data: UsagePosterData, modifier: Modifier = Modifier) {
    PosterPage(data.who, data.range, rememberShownMoon(), modifier) {
        PosterFigure(
            costFigure(usd(data.cost)),
            pluralStringResource(Res.plurals.moon_pages_tokens_in_chats, data.chats, compactCount(data.tokens), data.chats),
        )
        PosterWords(stringResource(Res.string.moon_pages_with_calls, compactCount(data.calls.toLong()), compactCount(data.toolCalls)))
    }
}

/** The usage card, shown before it is saved or shared; nothing while there is no [data]. */
@Composable
internal fun UsagePosterDialog(data: UsagePosterData?, onDismiss: () -> Unit) {
    if (data == null) return
    val name = "hermes-usage-${data.range.filter { it.isLetterOrDigit() || it == '-' }.take(40)}.png"
    PosterDialog(stringResource(Res.string.models_usage_share_card), name, onDismiss) { recorded -> UsagePosterCard(data, recorded) }
}

/**
 * A page to keep or share as a picture: Luna's sky with the Moon out of its upper corner, [title] and [range] beside it,
 * the numbers of [content] under it, and the app's name at the foot. Every phone draws the same one, however wide it is
 * and however large its text.
 */
@Composable
internal fun PosterPage(title: String, range: String, phase: MoonPhase, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density)) {
        Box(modifier.width(POSTER_WIDTH).clip(RoundedCornerShape(Theme[radii][radiusLarge])).skyBackground()) {
            RealMoon(POSTER_MOON, Modifier.align(Alignment.TopEnd).offset(x = POSTER_MOON * 0.3f, y = POSTER_MOON * -0.12f), phase)
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 20.dp)) {
                // As wide as the Moon leaves it, and as tall as the Moon reaches down.
                Column(Modifier.width(132.dp).heightIn(min = 150.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, style = Theme[typography][headingStyle], color = Theme[colors][textColor], maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(range, style = Theme[typography][caption], color = Theme[colors][textSecondary])
                }
                content()
                Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppMark(20.dp, glow = false)
                    Text(stringResource(Res.string.models_usage_poster_footer), style = Theme[typography][caption], color = Theme[colors][textTertiary])
                }
            }
        }
    }
}

private val POSTER_WIDTH = 320.dp
private val POSTER_MOON = 230.dp

/** A poster's one large figure, and under it what it counts. */
@Composable
internal fun PosterFigure(figure: AnnotatedString, said: String) {
    Figure(figure)
    Text(said, style = Theme[typography][headingStyle], color = Theme[colors][textColor])
}

/** A quiet sentence on a poster. */
@Composable
internal fun PosterWords(words: String) {
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.padding(top = 8.dp))
}

/**
 * A [poster] in a dialog with Save and Share. What is seen is the picture, all of it, and it goes nowhere before a tap.
 * [poster] is drawn on the modifier it is given, which records it under [fileName].
 */
@Composable
internal fun PosterDialog(title: String, fileName: String, onDismiss: () -> Unit, poster: @Composable (Modifier) -> Unit) {
    val layer = rememberGraphicsLayer()
    val actions = rememberMediaActions()
    val scope = rememberCoroutineScope()
    suspend fun png(): ByteArray? = runCatching { usagePosterPng(layer.toImageBitmap()) }.getOrNull()
    Dialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = title,
        actions = {
            // Three keys are more than a narrow phone has a line for in most languages.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(stringResource(Res.string.models_usage_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.models_usage_save), onClick = { scope.launch { png()?.let { actions.save(it, fileName) } } }, variant = ButtonVariant.Secondary)
                Button(stringResource(Res.string.models_usage_share), onClick = { scope.launch { png()?.let { actions.share(it, fileName) } } })
            }
        },
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).wholeInView()) { poster(Modifier.recordInto(layer)) }
    }
}

/** Lays its content out at its own size and shows it scaled down to the room there is, so that all of it is in view. */
private fun Modifier.wholeInView(): Modifier = layout { measurable, constraints ->
    val whole = measurable.measure(Constraints())
    val fit = minOf(1f, constraints.maxWidth.toFloat() / whole.width.coerceAtLeast(1), constraints.maxHeight.toFloat() / whole.height.coerceAtLeast(1))
    layout((whole.width * fit).roundToInt(), (whole.height * fit).roundToInt()) {
        whole.placeWithLayer(0, 0) {
            scaleX = fit
            scaleY = fit
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

private fun Modifier.recordInto(layer: GraphicsLayer): Modifier = drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

/** [image] as PNG bytes; null when it can't be encoded. */
internal expect fun usagePosterPng(image: ImageBitmap): ByteArray?
