package dev.hermeskotlin.ui.chatnav4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.ChatNav4SmartFolder
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.sessions.ChatFilterSwitch
import dev.hermeskotlin.ui.sessions.NameField
import dev.hermeskotlin.ui.sessions.SheetHairline
import dev.hermeskotlin.ui.sessions.SheetKeys
import dev.hermeskotlin.ui.sessions.SheetNote
import org.jetbrains.compose.resources.stringResource

/** The folders with [edited] put in [at] (null adds it at the end), or [at] taken out when [edited] is null. */
fun smartFoldersEdited(folders: List<ChatNav4SmartFolder>, at: Int?, edited: ChatNav4SmartFolder?): List<ChatNav4SmartFolder> {
    val cleaned = edited?.let { f -> smartFolderCleaned(f) }
    return when {
        at == null -> if (cleaned == null) folders else folders + cleaned
        at !in folders.indices -> folders
        cleaned == null -> folders.filterIndexed { i, _ -> i != at }
        else -> folders.mapIndexed { i, f -> if (i == at) cleaned else f }
    }
}

/** [folder] with its name and prefix on one trimmed line; null when either is blank. Without a name, the prefix names it. */
fun smartFolderCleaned(folder: ChatNav4SmartFolder): ChatNav4SmartFolder? {
    fun line(s: String) = s.lineSequence().joinToString(" ").trim().take(60)
    val prefix = line(folder.prefix).ifEmpty { return null }
    return folder.copy(name = line(folder.name).ifEmpty { prefix }, prefix = prefix)
}

/**
 * Adds or edits one smart folder, on a sheet that begins with what makes it: the words its chats' titles start with, large.
 * Then its name, which is those words when left empty, and whether its chats stay in the list too.
 */
@Composable
internal fun SmartFolderSheet(
    visible: Boolean,
    folder: ChatNav4SmartFolder?,
    onDismiss: () -> Unit,
    onSave: (ChatNav4SmartFolder) -> Unit,
    onDelete: () -> Unit,
) {
    val name = rememberTextFieldState()
    val prefix = rememberTextFieldState()
    var alsoInList by remember { mutableStateOf(false) }
    // The one last opened stays on the sheet while it slides out.
    var shown by remember { mutableStateOf(folder) }
    if (visible) shown = folder
    LaunchedEffect(visible, folder) {
        if (visible) {
            name.setTextAndPlaceCursorAtEnd(folder?.name.orEmpty())
            prefix.setTextAndPlaceCursorAtEnd(folder?.prefix.orEmpty())
            alsoInList = folder?.alsoInList ?: false
        }
    }
    val save = {
        if (visible && prefix.text.isNotBlank()) onSave(ChatNav4SmartFolder(name.text.toString(), prefix.text.toString(), alsoInList))
    }
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
            Column(Modifier.padding(horizontal = SheetGutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(if (shown == null) Res.string.port4_chatnav4_folders_add else Res.string.port4_chatnav4_folders_edit),
                    style = Theme[typography][labelStyle],
                    color = Theme[colors][textSecondary],
                    modifier = Modifier.semantics { heading() },
                )
                NameField(
                    prefix,
                    label = stringResource(Res.string.port4_chatnav4_folders_prefix),
                    hint = stringResource(Res.string.port4_chatnav4_folders_prefix_hint),
                    modifier = Modifier.fillMaxWidth(),
                    autofocus = true,
                    imeAction = ImeAction.Next,
                )
            }
            SheetNote(stringResource(Res.string.port4_chatnav4_folders_dialog_detail))
            Column(Modifier.padding(start = SheetGutter, end = SheetGutter, top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    state = name,
                    label = stringResource(Res.string.port4_chatnav4_folders_name),
                    placeholder = stringResource(Res.string.port4_chatnav4_folders_name_hint),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    onKeyboardAction = { save() },
                )
                ChatFilterSwitch(stringResource(Res.string.port4_chatnav4_folders_also), alsoInList) { alsoInList = it }
            }
            if (shown != null) {
                SheetHairline()
                SheetAction(stringResource(Res.string.port4_chatnav4_folders_delete), Glyphs.Trash2, onClick = { if (visible) onDelete() }, destructive = true)
            }
        }
        SheetKeys {
            Button(stringResource(Res.string.port4_chatnav4_folders_save), onClick = save, size = ButtonSize.Large, enabled = prefix.text.isNotBlank())
        }
    }
}
