package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.ScreenScaffold
import dev.hermeskotlin.ui.rememberLanguageChoice
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** Settings › Language: System default, then every language the app ships, each named in itself. A tap applies it. */
@Composable
fun LanguageScreen(onBack: () -> Unit) {
    val choice = rememberLanguageChoice()
    PlatformBackHandler(enabled = true, onBack = onBack)
    LanguageView(picked = choice.picked, system = choice.system, onBack = onBack, onPick = choice::pick)
}

/** The page itself, stateless so previews and tests can draw it. */
@Composable
internal fun LanguageView(picked: String?, system: AppLanguage, onBack: () -> Unit, onPick: (String?) -> Unit) {
    ScreenScaffold(stringResource(Res.string.settings_language), onBack = onBack) {
        LunaPageNote(stringResource(Res.string.settings_language_hint))
        Column(Modifier.padding(top = 14.dp).selectableGroup()) {
            LanguageRow(
                name = stringResource(Res.string.settings_language_system),
                detail = stringResource(Res.string.settings_language_system_detail, system.endonym),
                tag = null,
                picked = picked == null,
                onClick = { onPick(null) },
            )
            for (language in AppLanguages) {
                LanguageRow(language.endonym, detail = null, tag = language.tag, picked = picked == language.tag, onClick = { onPick(language.tag) })
            }
        }
    }
}

/**
 * One choice: its name in the page's own voice ([tag]'s language reads it, so a screen reader says it right), a full moon
 * after the one in use.
 */
@Composable
private fun LanguageRow(name: String, detail: String?, tag: String?, picked: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .selectable(selected = picked, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val style = Theme[typography][heading].let { if (tag != null) it.copy(localeList = LocaleList(tag)) else it }
            Text(name, style = style, color = Theme[colors][if (picked) text else textSecondary], modifier = Modifier.weight(1f, fill = false))
            if (picked) PhaseMark(1f)
        }
        if (detail != null) Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}
