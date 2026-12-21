package dev.hermeskotlin.ui.phonecontrol5

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleStop
import com.composables.icons.lucide.FlaskConical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MonitorSmartphone
import com.composables.icons.lucide.Radio
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.phonecontrol4.ControlSession
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.components.ScreenScaffold
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The separate screen, live (phonecontrol5): what Hermes's app shows on the screen Luna made for it, framed like a
 * phone, with the session's time and Stop always on screen under it. It only shows; touches on the picture go nowhere.
 * Stateless, so snapshots can draw it: [frame] null shows that nothing is drawn there yet, [session] null that no
 * separate-screen session runs.
 */
@Composable
fun PhoneControl5WatchView(frame: ImageBitmap?, session: ControlSession?, now: Long, onStop: () -> Unit, onClose: () -> Unit) {
    ScreenScaffold(
        title = stringResource(Res.string.pc5ui_watch_title),
        onBack = onClose,
        scrollable = false,
    ) {
        Column(
            Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // What this is, above the picture: live (while it shows one) and experimental.
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (frame != null && session != null) Tag(stringResource(Res.string.pc5ui_live), gold = true, icon = Lucide.Radio)
                    Tag(stringResource(Res.string.pc5ui_experimental), icon = Lucide.FlaskConical)
                }
                // What watching does, beside the picture it's about.
                Text(stringResource(Res.string.pc5ui_watch_only), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], textAlign = TextAlign.Center)
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val shape = RoundedCornerShape(Theme[radii][radiusLarge])
                val described = stringResource(Res.string.pc5ui_watch_picture)
                if (frame != null && session != null) {
                    Image(
                        frame,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .aspectRatio(frame.width.toFloat() / frame.height.coerceAtLeast(1), matchHeightConstraintsFirst = true)
                            .clip(shape)
                            .border(1.dp, Theme[colors][strokeStrong], shape)
                            .semantics { contentDescription = described },
                    )
                } else {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        UnstyledIcon(Lucide.MonitorSmartphone, contentDescription = null, tint = Theme[colors][textSecondary], modifier = Modifier.size(36.dp))
                        Text(
                            stringResource(if (session == null) Res.string.pc5ui_watch_none else Res.string.pc5ui_watch_empty),
                            style = Theme[typography][body],
                            color = Theme[colors][text],
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            Surface(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (session != null) {
                                Text(stringResource(Res.string.pc4ui_running), style = Theme[typography][body].copy(fontWeight = FontWeight.SemiBold), color = Theme[colors][text])
                                val minutes = (((session.endsAt - now).coerceAtLeast(0) + 59_999) / 60_000).toInt()
                                Text(stringResource(Res.string.pc4ui_running_detail, minutes, session.steps), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                            } else {
                                Text(stringResource(Res.string.pc5ui_watch_ended), style = Theme[typography][body], color = Theme[colors][textSecondary])
                            }
                        }
                        if (session != null) {
                            // Always on screen while a session runs: the clearest control here.
                            Button(stringResource(Res.string.pc4ui_stop), onClick = onStop, variant = ButtonVariant.Danger, size = ButtonSize.Large, leadingIcon = Lucide.CircleStop)
                        } else {
                            Button(stringResource(Res.string.pc5ui_close), onClick = onClose, variant = ButtonVariant.Outline, size = ButtonSize.Medium)
                        }
                    }
                }
            }
        }
    }
}
