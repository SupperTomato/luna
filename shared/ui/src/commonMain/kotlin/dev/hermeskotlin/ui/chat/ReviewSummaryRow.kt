package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Sparkles
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ReviewChange
import dev.hermeskotlin.core.chat.ReviewFiles
import dev.hermeskotlin.core.chat.ReviewSummary
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.rememberLunaPress
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Hermes's self-improvement review as a quiet line of the transcript: what it updated (memory, the user profile, a skill),
 * opening to each change in Hermes's words. A change whose file can be found opens it in the file viewer. Null when [text]
 * isn't a review, so the caller draws its plain notice.
 */
@Composable
internal fun ReviewSummaryRow(text: String): Unit? {
    val review = remember(text) { ReviewSummary.parse(text) } ?: return null
    var open by rememberSaveable(text) { mutableStateOf(false) }
    val state = stringResource(if (open) Res.string.sessions_expanded else Res.string.sessions_collapsed)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(Theme[radii][radiusMedium])).handCursor()
                .clickable(interactionSource = null, indication = rememberLunaPress(), role = Role.Button) { open = !open }
                .semantics { stateDescription = state }
                .heightIn(min = MinTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TintedIcon(Glyphs.Sparkles, Theme[colors][textTertiary], size = TintedIconSize.Small)
            Text(
                reviewTitle(review),
                Modifier.weight(1f, fill = false).padding(start = ReviewGap, end = 8.dp),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
            )
            UnstyledIcon(
                Glyphs.ChevronDown,
                contentDescription = null,
                tint = Theme[colors][textTertiary],
                modifier = Modifier.padding(end = 4.dp).size(14.dp).rotate(if (open) 0f else -90f),
            )
        }
        if (open) review.changes.forEach { change -> ReviewChangeLine(change) }
    }
    return Unit
}

@Composable
private fun reviewTitle(review: ReviewSummary): String {
    val kinds = review.kinds - ReviewChange.Kind.Other
    return stringResource(
        when {
            kinds.size > 1 -> Res.string.port2_review_memory_and_skills
            ReviewChange.Kind.Skill in kinds -> Res.string.port2_review_skill
            ReviewChange.Kind.UserProfile in kinds -> Res.string.port2_review_user_profile
            ReviewChange.Kind.Memory in kinds -> Res.string.port2_review_memory
            else -> Res.string.port2_review_saved
        },
    )
}

/** One change, as Hermes wrote it, under the line's words. Where its file can be found, a tap anywhere on it opens that. */
@Composable
private fun ReviewChangeLine(change: ReviewChange) {
    val openFile = LocalFileLinks.current
    // The chat's gateway and profile, as the file viewer reads files for it.
    val scope = (LocalWidgetFiles.current?.identity as? Pair<*, *>)
    val gateway = scope?.first as? GatewayUrl
    val profile = scope?.second as? String
    val coroutines = rememberCoroutineScope()
    val memory = ReviewFiles.memoryPath(change.kind, profile)
    val skill = change.skill.takeIf { change.kind == ReviewChange.Kind.Skill && gateway != null }
    val onOpen: (() -> Unit)? = when {
        openFile == null -> null
        memory != null -> ({ openFile(memory) })
        skill != null && gateway != null -> ({
            coroutines.launch {
                val files = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ReviewFiles>() }.getOrNull() ?: return@launch
                files.skillPath(gateway, profile, skill)?.let(openFile)
            }
        })
        else -> null
    }
    Row(
        Modifier.fillMaxWidth()
            .then(
                if (onOpen == null) Modifier else {
                    Modifier.clip(RoundedCornerShape(Theme[radii][radiusMedium])).handCursor()
                        .clickable(interactionSource = null, indication = rememberLunaPress(), role = Role.Button, onClick = onOpen)
                        .heightIn(min = MinTouchTarget)
                },
            )
            .padding(start = TintedIconSize.Small.size + ReviewGap, top = 4.dp, bottom = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            change.text,
            Modifier.weight(1f, fill = false),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textTertiary],
            maxLines = 8,
            overflow = TextOverflow.Ellipsis,
        )
        if (onOpen != null) Text(stringResource(Res.string.port2_review_open), style = Theme[typography][label], color = Theme[colors][accentText])
    }
}

/** Between the line's mark and its words, which its changes stand under. */
private val ReviewGap = 12.dp
