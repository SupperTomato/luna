package dev.hermeskotlin.ui.agents4

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.FileDiff
import dev.hermeskotlin.designsystem.icons.Glyphs
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.agents4.SessionChanges
import dev.hermeskotlin.core.agents4.SessionVerification
import dev.hermeskotlin.core.agents4.sessionChanges
import dev.hermeskotlin.core.agents4.sessionVerification
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.chat.DiffText
import dev.hermeskotlin.ui.chat.WorkMoon
import dev.hermeskotlin.ui.chat.WorkState
import dev.hermeskotlin.ui.chat.lineHeightDp
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaIconTile
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaMirrored
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource

/**
 * The chat's whole-session card at the top of its checkpoints: everything the agent changed in the working folder this
 * session (`rollback.session_diff`), and, where the gateway answers `verification.status`, the best known check of that
 * work. Read only while the card is open, and again each time it's opened. After hermes-mobile-android's ChangesSheet
 * (MIT).
 */
@Composable
internal fun SessionChangesCard(chat: ChatSession?) {
    chat ?: return
    var expanded by remember(chat) { mutableStateOf(false) }
    var changes by remember(chat) { mutableStateOf<SessionChanges?>(null) }
    var verification by remember(chat) { mutableStateOf<SessionVerification?>(null) }
    LaunchedEffect(chat, expanded) {
        if (!expanded) return@LaunchedEffect
        changes = null
        verification = null
        changes = chat.sessionChanges()
        verification = chat.sessionVerification()
    }
    if (changes?.unsupported == true) return
    SessionChangesCardView(expanded, changes, verification, onToggle = { expanded = !expanded })
}

/**
 * The card as drawn, apart from its reads, so snapshots can draw it from sample data: a row of the sheet itself that
 * opens, under it, to how the work was checked and to the diff in a recess.
 */
@Composable
internal fun SessionChangesCardView(
    expanded: Boolean,
    changes: SessionChanges?,
    verification: SessionVerification?,
    onToggle: () -> Unit,
) {
    val state = stringResource(if (expanded) Res.string.chat_expanded else Res.string.chat_collapsed)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (LocalDesktopLayout.current) 52.dp else 62.dp)
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .handCursor()
                .clickable(role = Role.Button, onClickLabel = stringResource(if (expanded) Res.string.ag4_session_hide else Res.string.ag4_session_show), onClick = onToggle)
                .semantics { stateDescription = state }
                .padding(horizontal = LunaRowInset, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LunaIconTile(Glyphs.FileDiff)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(stringResource(Res.string.ag4_session_title), style = lunaRowWords, color = Theme[colors][text])
                Text(stringResource(Res.string.ag4_session_subtitle), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
            UnstyledIcon(
                if (expanded) Glyphs.ChevronDown else Glyphs.ChevronRight,
                contentDescription = null,
                tint = Theme[colors][textTertiary],
                modifier = Modifier.size(16.dp).lunaMirrored(),
            )
        }
        if (!expanded) return@Column
        verification?.takeIf { it.worthShowing }?.let { VerificationLine(it) }
        when {
            changes == null -> DiffWell { LinesLoading(Modifier.padding(LunaRowInset)) }
            !changes.enabled -> Note(stringResource(Res.string.ag4_session_off))
            changes.diff.error != null -> Note(changes.diff.error.orEmpty(), failed = true)
            changes.empty -> Note(stringResource(Res.string.ag4_session_empty))
            else -> DiffWell {
                DiffText(changes.diff)
                if (changes.cut) {
                    Text(
                        stringResource(Res.string.ag4_session_cut, changes.diffLines),
                        style = Theme[typography][bodySmall],
                        color = Theme[colors][textSecondary],
                        modifier = Modifier.padding(horizontal = LunaRowInset, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

/** Why there is no diff, under the words of the card's row. */
@Composable
private fun Note(words: String, failed: Boolean = false) {
    Box(Modifier.padding(start = RowWordsStart, end = LunaRowInset, top = 2.dp, bottom = 10.dp)) {
        CopyableOnDesktop { Text(words, style = Theme[typography][bodySmall], color = Theme[colors][if (failed) danger else textSecondary]) }
    }
}

/**
 * How the changes were checked, or that nothing checked them: the gateway's own evidence, as it says it. The moon is
 * full where the check passed, full but quiet where it says nothing about the work as it is, and dark otherwise.
 */
@Composable
private fun VerificationLine(v: SessionVerification) {
    val (state, words) = when {
        v.passed -> WorkState.Done to stringResource(Res.string.ag4_verify_passed)
        v.failed -> WorkState.Failed to stringResource(Res.string.ag4_verify_failed)
        v.status == "unverified" -> WorkState.Waiting to stringResource(Res.string.ag4_verify_unverified)
        v.status == "stale" -> WorkState.Unknown to stringResource(Res.string.ag4_verify_stale)
        else -> WorkState.Unknown to stringResource(Res.string.ag4_verify_other, v.status)
    }
    val style = Theme[typography][bodySmall]
    Row(
        Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, top = 2.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
    ) {
        // In the column of the row's own mark, level with the words' first line.
        Box(Modifier.width(LunaMarkColumn).height(style.lineHeightDp()), contentAlignment = Alignment.Center) { WorkMoon(state) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(words, style = style, color = Theme[colors][if (v.failed) danger else text])
            v.command?.let { CopyableOnDesktop { Text(it, style = Theme[typography][code], color = Theme[colors][textSecondary]) } }
            v.summary?.let { Text(it, style = style, color = Theme[colors][textTertiary]) }
        }
    }
}

/** Where the words of a row with a mark start, from the edge of its pane. What opens under the row keeps to it. */
internal val RowWordsStart = LunaRowInset + LunaMarkColumn + LunaMarkGap

/** The recess a diff stands in, as wide as a pane, since code needs the width. The diff brings its own inset. */
@Composable
internal fun DiffWell(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Theme[radii][radiusMedium])).background(Theme[colors][well]),
        content = content,
    )
}

/** A few lines on their way, where they will stand. */
@Composable
internal fun LinesLoading(modifier: Modifier = Modifier) {
    val loading = stringResource(Res.string.app_loading)
    Column(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for (share in LINE_SHARES) Skeleton(Modifier.fillMaxWidth(share).height(10.dp), CircleShape)
    }
}

/** How much of the width each of them takes: uneven, as text is. */
private val LINE_SHARES = listOf(0.55f, 0.8f, 0.4f)
