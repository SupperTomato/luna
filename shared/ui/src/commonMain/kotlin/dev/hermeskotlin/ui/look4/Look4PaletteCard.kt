package dev.hermeskotlin.ui.look4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.appearance3.appearance3ParsePalette
import dev.hermeskotlin.core.look4.Look4ThemeSpec
import dev.hermeskotlin.core.look4.look4ParseThemeFence
import dev.hermeskotlin.core.look4.look4StoredPalette
import dev.hermeskotlin.core.look4.showsLook4Theme
import dev.hermeskotlin.core.look4.undoLook4Theme
import dev.hermeskotlin.core.look4.withLook4Theme
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.ReplyFenceRenderer
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.surface
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.appearance3.InPalette
import dev.hermeskotlin.ui.appearance3.PaletteWords
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Field
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal val LocalLook4Dark = staticCompositionLocalOf { true }
internal val LocalLook4ThemeStore = staticCompositionLocalOf<SettingsStore?> { null }

private val paletteRenderer = ReplyFenceRenderer { fence ->
    if (fence.streaming) return@ReplyFenceRenderer null
    val spec = look4ParseThemeFence(fence.language, fence.code) ?: return@ReplyFenceRenderer null
    { Look4ReplyPalette(spec) }
}

@Composable
internal fun rememberLook4FenceRenderers(renderers: List<ReplyFenceRenderer>): List<ReplyFenceRenderer> =
    remember(renderers) { listOf(paletteRenderer) + renderers }

@Composable
private fun Look4ReplyPalette(spec: Look4ThemeSpec) {
    val store = LocalLook4ThemeStore.current
    val settings = LocalAppSettings.current
    val active = remember(settings.appearance3, spec) { settings.showsLook4Theme(spec) }
    val paper = settings.eInk4.enabled
    Look4PaletteCard(
        spec = spec,
        eInk = paper,
        dark = LocalLook4Dark.current,
        applied = active,
        onApply = if (store != null && !active && !paper) ({ store.update { it.withLook4Theme(spec) } }) else null,
        onUndo = if (store != null && active && settings.look4.undo != null && !paper) ({
            store.update { if (it.showsLook4Theme(spec)) it.undoLook4Theme() ?: it else it }
        }) else null,
    )
}

/**
 * A theme Hermes sent, as a small page set in that theme's own colours: its name, who it is from and whether it is the one
 * in use, a piece of a chat, and the key that puts it on or takes it off again. The page shows what the colours do, so none
 * is named by itself. On an E Ink screen there are no colours to show: it says so, on a pane like any other.
 */
@Composable
internal fun Look4PaletteCard(
    spec: Look4ThemeSpec,
    eInk: Boolean,
    dark: Boolean,
    applied: Boolean,
    onApply: (() -> Unit)?,
    onUndo: (() -> Unit)?,
) {
    DisableSelection {
        if (eInk) {
            ThemePage(spec.name, stringResource(Res.string.look4_schedule_eink), Theme[colors][surface], onApply, onUndo)
        } else {
            val palette = remember(spec, dark) { appearance3ParsePalette(look4StoredPalette(spec, dark)) }
            val from = stringResource(if (applied) Res.string.moon_settings_theme_in_use else Res.string.look4_palette_label)
            InPalette(palette, dark, LocalAppSettings.current) {
                ThemePage(spec.name, from, Theme[colors][background], onApply, onUndo) { PaletteWords() }
            }
        }
    }
}

/** The card's page on [ground]: the theme's [name], a quiet line, what there is to [see] of it, and the one key it has. */
@Composable
private fun ThemePage(
    name: String,
    detail: String,
    ground: Color,
    onApply: (() -> Unit)?,
    onUndo: (() -> Unit)?,
    see: (@Composable () -> Unit)? = null,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .glass(RoundedCornerShape(Theme[radii][radiusLarge]), ground)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, style = Theme[typography][heading], color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
        see?.invoke()
        when {
            onApply != null -> Button(stringResource(Res.string.common_apply), onClick = onApply, modifier = Modifier.heightIn(min = KEY_HEIGHT))
            onUndo != null -> Button(
                stringResource(Res.string.look4_undo),
                onClick = onUndo,
                variant = ButtonVariant.Secondary,
                modifier = Modifier.heightIn(min = KEY_HEIGHT),
            )
        }
    }
}

/** A thumb's height for the keys here, on a phone and beside a mouse alike. */
private val KEY_HEIGHT = 48.dp

/** Asking Hermes for a theme: the words to paste into a chat, one tap from the clipboard. */
@Composable
internal fun Look4ThemeRequestRow() {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val prompt = stringResource(Res.string.look4_request)
    Field(stringResource(Res.string.look4_request_title), detail = stringResource(Res.string.look4_request_detail)) {
        Button(
            stringResource(Res.string.app_copy),
            onClick = { scope.launch { clipboard.setClipEntry(plainTextClipEntry(prompt)) } },
            variant = ButtonVariant.Secondary,
            modifier = Modifier.heightIn(min = KEY_HEIGHT),
        )
    }
}
