package dev.hermeskotlin.ui.apiserver

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.EclipsedMoon
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.title
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.AdminDangerWords
import dev.hermeskotlin.ui.admin.AdminPageKey
import dev.hermeskotlin.ui.admin.AdminScaffold
import dev.hermeskotlin.ui.admin.AdminTextLoading
import dev.hermeskotlin.ui.admin.LunaHermesTextInset
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * A server that can't be used yet: while it is asked, a chat on its way; then, under an eclipse, that it can't (a key turned
 * down, nothing answering), why, and Try again. Removing is the other way out, well apart from it; it asks first.
 */
@Composable
internal fun ApiServerClosedPage(ui: ApiServerPageUi, actions: ApiServerPageActions) {
    val problem = when (val probe = ui.probe) {
        ApiServerLoad.Loading -> null
        is ApiServerLoad.Failed -> probe.message
        is ApiServerLoad.Ready -> probeProblemText(probe.value)
    }
    AdminScaffold(ui.title, onBack = actions::back, subtitle = stringResource(Res.string.moon_admin_api_where, ui.address)) {
        if (problem == null) {
            AdminTextLoading(side = LunaHermesTextInset)
            return@AdminScaffold
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = LunaHermesTextInset), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EclipsedMoon(96.dp, Modifier.padding(bottom = 10.dp))
            Text(stringResource(Res.string.port4_polish9_api_problem_title), style = Theme[typography][title], color = Theme[colors][text], modifier = Modifier.semantics { heading() })
            CopyableOnDesktop { Text(problem, style = Theme[typography][body], color = Theme[colors][textSecondary]) }
        }
        AdminPageKey(stringResource(Res.string.port4_endpoints4_api_retry), onClick = actions::retry, icon = Glyphs.RefreshCw)
        AdminDangerWords(stringResource(Res.string.port4_endpoints4_api_remove), onClick = actions::remove)
    }
}
