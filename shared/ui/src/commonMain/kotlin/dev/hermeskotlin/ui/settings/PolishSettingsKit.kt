package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ShieldAlert
import dev.hermeskotlin.ui.PageRowHeight

/*
 * Round 4 polish6: pieces the safety pages (Screen control, Anti-theft) share. Their rows' words and group labels keep
 * to the edge every Settings row does, and a riskier switch carries a mark in the danger colour.
 */

/** Where every line of text on these pages starts. */
internal val PolishEdge = LunaRowInset

/** A group label over its card, as on every other page of Settings. */
@Composable
internal fun PolishGroup(title: String, content: @Composable ColumnScope.() -> Unit) = LunaGroup(title, content = content)

/** A small mark that a switch reaches further than the others: a shield and a few words, in the danger colour. */
@Composable
internal fun PolishRiskMark(words: String) {
    val shape = RoundedCornerShape(Theme[radii][radiusXSmall])
    Row(
        Modifier.background(Theme[colors][dangerSoft], shape).padding(horizontal = 9.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnstyledIcon(Glyphs.ShieldAlert, contentDescription = null, tint = Theme[colors][danger], modifier = Modifier.size(14.dp))
        // Wraps where large text needs it: a warning is never cut short.
        Text(words, style = Theme[typography][label], color = Theme[colors][danger])
    }
}

/** An icon and a line beside it, in [color]. */
@Composable
internal fun PolishLine(icon: ImageVector, said: String, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        UnstyledIcon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(top = 2.dp).size(14.dp))
        Text(said, style = Theme[typography][bodySmall], color = color, modifier = Modifier.weight(1f))
    }
}

/**
 * A switch with its title, a [risk] mark under it when it reaches further, and what it does in full (never folded
 * away: these words are the safeguards). The switch sits level with the title; the whole row toggles it.
 */
@Composable
internal fun PolishSwitch(title: String, detail: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, risk: String? = null, enabled: Boolean = true) {
    if (!settingRowShown(title, detail)) return
    Column(
        Modifier
            .fillMaxWidth()
            .lunaSettingTarget(title)
            .heightIn(min = PageRowHeight)
            .handCursor(enabled)
            .alpha(if (enabled) 1f else 0.45f)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = PolishEdge, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Bolder than a plain switch's: its words under it are as dark as it is.
            Text(title, style = Theme[typography][body].copy(fontWeight = FontWeight.SemiBold), color = Theme[colors][text], modifier = Modifier.weight(1f))
            Switch(checked)
        }
        if (risk != null) PolishRiskMark(risk)
        Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][text])
    }
}
