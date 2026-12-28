package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.Shortcut
import dev.hermeskotlin.ui.ShortcutHandler
import dev.hermeskotlin.ui.admin.AdminTextLoading
import dev.hermeskotlin.ui.admin.AdminTextPage
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.common_cancel
import dev.hermeskotlin.ui.resources.moon_skills_config_save_lines
import dev.hermeskotlin.ui.resources.sessions_config_replace_detail
import dev.hermeskotlin.ui.resources.sessions_config_replace_title
import dev.hermeskotlin.ui.resources.sessions_config_yaml_detail
import dev.hermeskotlin.ui.resources.sessions_couldnt_load
import dev.hermeskotlin.ui.resources.sessions_replace
import dev.hermeskotlin.ui.resources.sessions_save
import dev.hermeskotlin.ui.resources.sessions_try_again
import dev.hermeskotlin.ui.skilltools.FootRefusal
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The whole config.yaml, on a well as large as the page. The key at its foot says how many lines it saves, and asks
 * first, since the file is replaced. The gateway refuses YAML that isn't a mapping; its reason stands over the key.
 */
@Composable
internal fun ConfigYamlPage(state: YamlState?, file: TextFieldState, onBack: () -> Unit, onSave: () -> Unit, onRetry: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    val loaded = state?.loaded
    val typed = file.text.toString()
    val lines = remember(loaded, typed) { if (loaded == null) 0 else changedLines(loaded, typed) }
    val saving = state?.saving == true
    // Why the text as it stands was refused; with every change taken back there is nothing left to say it of.
    val refused = state?.error?.takeIf { lines > 0 }
    // Ctrl+S asks as the key does.
    ShortcutHandler(enabled = lines > 0 && !saving && !confirming) { (it == Shortcut.Save).also { save -> if (save) confirming = true } }
    AdminTextPage(
        CONFIG_FILE, onBack,
        subtitle = state?.path?.ifEmpty { null } ?: stringResource(Res.string.sessions_config_yaml_detail),
        // There from the start, off while there's nothing to save: coming with the first letter typed, it would cover the line being typed.
        foot = if (loaded == null) {
            null
        } else {
            {
                if (refused != null) FootRefusal(refused)
                Button(
                    if (lines > 0) pluralStringResource(Res.plurals.moon_skills_config_save_lines, lines, lines) else stringResource(Res.string.sessions_save),
                    onClick = { confirming = true },
                    modifier = Modifier.padding(horizontal = PageGutter).fillMaxWidth(),
                    size = ButtonSize.Large,
                    enabled = lines > 0 && !saving,
                    loading = saving,
                )
            }
        },
    ) { end ->
        when {
            state == null || state.loading -> AdminTextLoading()
            loaded == null -> EmptyState(Glyphs.CloudOff, stringResource(Res.string.sessions_couldnt_load), state.error.orEmpty(), error = true) {
                Button(stringResource(Res.string.sessions_try_again), onClick = onRetry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
            }
            else -> YamlText(file, end)
        }
    }
    ConfigQuestion(
        confirming, stringResource(Res.string.sessions_config_replace_title), stringResource(Res.string.sessions_config_replace_detail),
        yes = stringResource(Res.string.sessions_replace), no = stringResource(Res.string.common_cancel),
        onYes = {
            confirming = false
            onSave()
        },
        onNo = { confirming = false },
    )
}

/** The file as one types in it. What is in view ends over the [foot], so the line with the cursor is never under the key. */
@Composable
private fun YamlText(file: TextFieldState, foot: Dp) {
    val scroll = rememberScrollState()
    val under = foot + 24.dp
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = under)) {
        val page = maxHeight
        ScrollbarBox(scroll, Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                BasicTextField(
                    state = file,
                    // Code reads left to right in every language the app speaks.
                    textStyle = Theme[typography][code].copy(color = Theme[colors][text], textDirection = TextDirection.Ltr),
                    cursorBrush = SolidColor(Theme[colors][accent]),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
                    modifier = Modifier
                        .fillMaxWidth()
                        // As tall as the page at least: a tap under a short file lands in it.
                        .heightIn(min = page)
                        .padding(horizontal = PageGutter, vertical = 18.dp)
                        // YAML takes no tabs: on a desktop Tab indents by two spaces and Shift+Tab takes two off the lines, as
                        // a code editor's do, rather than a tab the gateway would refuse the file for. A Shift+Tab with nothing
                        // to take off moves the focus back out, so the keyboard isn't held in the field.
                        .then(
                            if (isDesktop) {
                                Modifier.onPreviewKeyEvent { event ->
                                    val plainTab = event.type == KeyEventType.KeyDown && event.key == Key.Tab &&
                                        !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
                                    if (!plainTab) return@onPreviewKeyEvent false
                                    var changed = false
                                    file.edit { changed = yamlIndent(this, outdent = event.isShiftPressed) }
                                    changed
                                }
                            } else {
                                Modifier
                            },
                        )
                        .semantics { contentDescription = CONFIG_FILE },
                )
            }
        }
    }
}

/** The file's name, the same in every language. */
private const val CONFIG_FILE = "config.yaml"

/**
 * Tab's two spaces at the caret, or before each selected line; Shift+Tab's up to two taken off the start of each.
 * Says whether the text changed: a Shift+Tab with nothing to take off leaves the key to move the focus on.
 */
internal fun yamlIndent(text: TextFieldBuffer, outdent: Boolean): Boolean {
    val from = text.selection.min
    val to = text.selection.max
    if (!outdent && from == to) {
        text.replace(from, to, "  ")
        text.selection = TextRange(from + 2)
        return true
    }
    val all = text.toString()
    // The lines the selection touches; a selection ending at a line's very start leaves that line out.
    val last = if (to > from && all.getOrNull(to - 1) == '\n') to - 1 else to
    val starts = buildList {
        add(if (from == 0) 0 else all.lastIndexOf('\n', from - 1) + 1)
        var at = all.indexOf('\n', from)
        while (at in 0 until last) {
            add(at + 1)
            at = all.indexOf('\n', at + 1)
        }
    }
    var newFrom = from
    var newTo = to
    var changed = false
    // From the last line up, so the earlier lines' offsets hold.
    for (start in starts.asReversed()) {
        val delta = if (outdent) {
            val spaces = all.drop(start).takeWhile { it == ' ' }.length.coerceAtMost(2)
            if (spaces == 0) continue
            text.replace(start, start + spaces, "")
            -spaces
        } else {
            text.replace(start, start, "  ")
            2
        }
        changed = true
        if (start < from) newFrom = (newFrom + delta).coerceAtLeast(start)
        if (start < to || from == to) newTo = (newTo + delta).coerceAtLeast(start)
    }
    text.selection = TextRange(newFrom, newTo)
    return changed
}
