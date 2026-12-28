package dev.hermeskotlin.ui.automation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatLink
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.scrollbar
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Asks before a `hermes://new-chat?…&send=1` link's text goes to Hermes, showing all of it: any app, web page, QR code
 * or NFC tag can open a link, and Hermes acts on what it reads. Send opens the new chat and sends it; Edit opens it
 * with the text in the composer; Cancel, or putting the sheet away, opens nothing. Shown while [link] is set.
 */
@Composable
internal fun NewChatLinkDialog(link: ChatLink?, onSend: () -> Unit, onEdit: () -> Unit, onDismiss: () -> Unit) {
    // Kept while the sheet goes down, so its words don't vanish first.
    var shown by remember { mutableStateOf(link) }
    if (link != null) shown = link
    val asked = shown ?: return
    val profile = asked.profile
    LunaChatSheet(visible = link != null, onDismiss = onDismiss) {
        LunaSheetTitle(stringResource(Res.string.port2_automation_link_send_title))
        // Not the title's own quiet line, which is cut at three: that nothing goes out by itself has to be read whole.
        Text(
            if (profile != null) {
                stringResource(Res.string.port2_automation_link_send_detail_profile, profile)
            } else {
                stringResource(Res.string.port2_automation_link_send_detail)
            },
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
            maxLines = 8,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, bottom = 14.dp),
        )
        val scroll = rememberScrollState()
        Text(
            asked.draft?.text.orEmpty(),
            style = Theme[typography][body],
            color = Theme[colors][textColor],
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(horizontal = LunaSheetCardEdge)
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .background(Theme[colors][well], RoundedCornerShape(Theme[radii][radiusMedium]))
                .scrollbar(scroll)
                .verticalScroll(scroll)
                .padding(horizontal = LunaSheetRowEdge, vertical = 14.dp),
        )
        Column(Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(stringResource(Res.string.common_cancel), onClick = onDismiss, modifier = Modifier.weight(1f), variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.port2_automation_link_edit), onClick = onEdit, modifier = Modifier.weight(1f), variant = ButtonVariant.Secondary)
            }
            Button(stringResource(Res.string.port2_automation_link_send), onClick = onSend, modifier = Modifier.fillMaxWidth(), size = ButtonSize.Large)
        }
    }
}
