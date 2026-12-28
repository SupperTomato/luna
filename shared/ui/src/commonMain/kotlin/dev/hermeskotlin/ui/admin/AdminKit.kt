package dev.hermeskotlin.ui.admin

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.EclipsedMoon
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.halo
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.CircleCheck
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.PageRowHeight
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.app_loading
import dev.hermeskotlin.ui.resources.app_try_again
import dev.hermeskotlin.ui.resources.common_cancel
import dev.hermeskotlin.ui.resources.gwadmin_load_failed
import dev.hermeskotlin.ui.resources.gwadmin_refresh
import dev.hermeskotlin.ui.shell.opensOver
import org.jetbrains.compose.resources.stringResource

/**
 * A gateway-admin page over the app, as Saved logins is: its header with Back and a refresh, then [content] in a
 * scrolling column. [loading] shows a spinner by the title while the page is read again.
 */
@Composable
internal fun AdminScaffold(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    loading: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Theme[colors][background])
            .halo()
            .opensOver()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            LunaHermesBar(title, onBack = onBack, subtitle = subtitle?.takeIf { it.isNotBlank() }, large = false) {
                when {
                    loading -> Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) { Spinner(Modifier.size(18.dp)) }
                    onRefresh != null -> IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.gwadmin_refresh), onClick = onRefresh)
                }
            }
            val body = Modifier.fillMaxWidth().weight(1f)
            // The shared rows take their Luna look here: sentence-case labels over glass cards, tinted icons.
            LunaHermesLook {
                Column(
                    (if (scroll) body.verticalScrollWithBar() else body).padding(start = LunaHermesEdge, end = LunaHermesEdge, top = 4.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                    content = content,
                )
            }
        }
    }
}

/**
 * The page couldn't be read: an eclipse, why, and Try again. A block in the page rather than an EmptyState, which scrolls
 * by itself: inside a page that scrolls too, it can't be measured.
 */
@Composable
internal fun AdminLoadError(notice: AdminNotice, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaHermesTextInset, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EclipsedMoon(112.dp, Modifier.padding(bottom = 14.dp))
        Text(
            stringResource(Res.string.gwadmin_load_failed),
            style = Theme[typography][dev.hermeskotlin.designsystem.title],
            color = Theme[colors][text],
            modifier = Modifier.semantics { heading() },
        )
        noticeText(notice).takeIf { it.isNotBlank() }?.let { why ->
            CopyableOnDesktop {
                Text(why, style = Theme[typography][body], color = Theme[colors][textSecondary], modifier = Modifier.widthIn(max = 440.dp))
            }
        }
        Button(
            stringResource(Res.string.app_try_again),
            onClick = onRetry,
            modifier = Modifier.padding(top = 10.dp),
            variant = ButtonVariant.Secondary,
            leadingIcon = Glyphs.RefreshCw,
        )
    }
}

/** A card of placeholder rows while the page is read, on the same edges as the cards that take its place. */
@Composable
internal fun AdminLoading() = LunaHermesSkeleton()

/** The same inside a card that's already there (a log's, a preview's), where another card would sit in it. */
@Composable
internal fun AdminCardLoading(rows: Int = 3) {
    val loading = stringResource(Res.string.app_loading)
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = loading }) { LunaHermesSkeletonRows(rows) }
}

@Composable
internal fun noticeText(notice: AdminNotice): String =
    notice.res?.let { if (notice.args.isEmpty()) stringResource(it) else stringResource(it, *notice.args.toTypedArray()) } ?: notice.raw.orEmpty()

/**
 * What the last action left: a green tick, or the danger's colour when it failed. Read aloud when it comes, as nothing
 * else on the page may change; selectable on the desktop, so it can go in a report.
 */
@Composable
internal fun AdminNoticeLine(notice: AdminNotice?, modifier: Modifier = Modifier) {
    notice ?: return
    LunaHermesNotice(
        if (notice.error) Glyphs.CircleAlert else Glyphs.CircleCheck,
        noticeText(notice),
        if (notice.error) LunaHermesTone.Bad else LunaHermesTone.Good,
        modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    )
}

/** Grey words on the page itself, saying what it or the card under them does. In a card, [AdminCardHint]. */
@Composable
internal fun AdminHint(words: String) {
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = LunaHermesTextInset))
}

/** Grey words inside a card, on its rows' edge and with a row's room above and below. */
@Composable
internal fun AdminCardHint(words: String) {
    Text(
        words,
        style = Theme[typography][bodySmall],
        color = Theme[colors][textTertiary],
        modifier = Modifier.fillMaxWidth().padding(horizontal = LunaHermesInset, vertical = 12.dp),
    )
}

/**
 * A row of [title] with [value] at its end, or under it when the two don't fit on one line; the value selectable on the
 * desktop. A page of short facts reads as a table then, and a long path still has the whole width.
 */
@Composable
internal fun AdminValueRow(title: String, value: String, valueColor: androidx.compose.ui.graphics.Color? = null, mono: Boolean = false) {
    // A value of several lines is a block of its own.
    val block = '\n' in value.trim()
    Layout(
        content = {
            Text(title, style = dev.hermeskotlin.ui.settings.lunaRowWords, color = Theme[colors][text])
            if (value.isNotBlank()) {
                Box {
                    CopyableOnDesktop {
                        Text(
                            value,
                            style = if (mono) Theme[typography][code] else Theme[typography][bodySmall],
                            color = valueColor ?: Theme[colors][textSecondary],
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = PageRowHeight).padding(horizontal = LunaHermesInset, vertical = 10.dp),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val name = measurables[0].measure(loose)
        val fact = measurables.getOrNull(1)?.measure(loose)
        // Text that wraps takes the whole width, so two that fit side by side are on a line each.
        val needed = name.width + 16.dp.roundToPx() + (fact?.width ?: 0)
        val beside = fact == null || !block && constraints.hasBoundedWidth && needed <= constraints.maxWidth
        val gap = 2.dp.roundToPx()
        val content = if (beside) maxOf(name.height, fact?.height ?: 0) else name.height + gap + (fact?.height ?: 0)
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else maxOf(name.width, fact?.width ?: 0)
        val height = content.coerceAtLeast(constraints.minHeight)
        val top = (height - content) / 2
        // The two are set in different sizes: on one baseline they read as one line.
        val nameTop = if (beside) top + (content - name.height) / 2 else top
        val nameLine = name[FirstBaseline]
        val factLine = fact?.get(FirstBaseline) ?: AlignmentLine.Unspecified
        val level = nameLine != AlignmentLine.Unspecified && factLine != AlignmentLine.Unspecified
        layout(width, height) {
            name.placeRelative(0, nameTop)
            when {
                fact == null -> Unit
                !beside -> fact.placeRelative(0, top + name.height + gap)
                else -> fact.placeRelative(width - fact.width, if (level) nameTop + nameLine - factLine else top + (content - fact.height) / 2)
            }
        }
    }
}

/** An item's name and facts, with its controls at the end of the line, or below the text when space is tight. */
@Composable
internal fun AdminItemRow(
    title: String,
    detail: String? = null,
    icon: ImageVector? = null,
    extra: String? = null,
    extraColor: androidx.compose.ui.graphics.Color? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val tile: (@Composable () -> Unit)? = icon?.let { glyph -> { dev.hermeskotlin.ui.settings.IconTile(glyph) } }
    LunaHermesFittedRow(
        Modifier.fillMaxWidth().heightIn(min = PageRowHeight).padding(start = LunaHermesInset, end = AdminRowEnd, top = 8.dp, bottom = 8.dp),
        lead = tile,
        controls = trailing,
        wordsEnd = LunaHermesInset - AdminRowEnd,
    ) {
        Text(title.lines().joinToString(" "), style = dev.hermeskotlin.ui.settings.lunaRowWords, color = Theme[colors][text])
        detail?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
        extra?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = Theme[typography][bodySmall], color = extraColor ?: Theme[colors][textTertiary])
        }
    }
}

/**
 * The switch of an [AdminItemRow] among its other controls, where the row's own words already name what it turns on.
 * [label] is what a screen reader says it does. Its track ends where a SwitchRow's does; the touch target goes past it.
 */
@Composable
internal fun AdminSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    // It dims and comes back softly: most waits are over before it has.
    val strength by animateFloatAsState(if (enabled) 1f else 0.45f)
    Box(
        Modifier
            .height(MinTouchTarget)
            .handCursor(enabled)
            .graphicsLayer { alpha = strength }
            .clip(CircleShape)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .semantics { contentDescription = label }
            .padding(start = 4.dp, end = LunaHermesInset - AdminRowEnd),
        contentAlignment = Alignment.Center,
    ) {
        Switch(checked)
    }
}

/** How near a card's edge a row's controls end: an icon button's glyph and a switch's track are well inside their targets. */
internal val AdminRowEnd = 4.dp

/** A card's buttons, on its rows' edge, wrapping onto the next line on a narrow phone. */
@Composable
internal fun AdminButtons(content: @Composable () -> Unit) {
    LunaHermesActions(Modifier.padding(LunaHermesInset)) { content() }
}

/** Buttons on the page itself, outside any card: on the cards' own edges. */
@Composable
internal fun AdminPageButtons(content: @Composable () -> Unit) {
    LunaHermesActions { content() }
}

/** A log's or a command's output: monospace on a recessed band the card's own width, selectable on the desktop. */
@Composable
internal fun AdminOutput(lines: List<String>, modifier: Modifier = Modifier) {
    if (lines.isEmpty()) return
    Box(modifier.fillMaxWidth().background(Theme[colors][well])) {
        CopyableOnDesktop {
            Text(
                lines.joinToString("\n"),
                style = Theme[typography][code],
                color = Theme[colors][textSecondary],
                modifier = Modifier.fillMaxWidth().padding(horizontal = LunaHermesInset, vertical = 12.dp),
            )
        }
    }
}

/** What a confirm dialog asks: a [title], what will happen, and the word on its button. */
data class AdminAsk(val title: String, val message: String, val confirm: String, val destructive: Boolean = false, val run: () -> Unit)

/**
 * Holds the one question a page may be asking before a change. Every write in gateway admin goes through it: the
 * change runs only from the dialog's own button.
 */
class AdminConfirmState {
    var asking by mutableStateOf<AdminAsk?>(null)
        private set

    fun ask(ask: AdminAsk) {
        asking = ask
    }

    fun dismiss() {
        asking = null
    }
}

@Composable
internal fun rememberAdminConfirm(): AdminConfirmState = remember { AdminConfirmState() }

@Composable
internal fun AdminConfirmDialog(state: AdminConfirmState) {
    // Kept while the dialog fades out, so its words don't go blank.
    var shown by remember { mutableStateOf(state.asking) }
    state.asking?.let { shown = it }
    val ask = shown ?: return
    Dialog(
        visible = state.asking != null,
        onDismissRequest = state::dismiss,
        title = ask.title,
        message = ask.message,
        actions = {
            LunaHermesActions(alignment = Alignment.End) {
                Button(stringResource(Res.string.common_cancel), onClick = state::dismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                Button(
                    ask.confirm,
                    onClick = {
                        state.dismiss()
                        ask.run()
                    },
                    variant = if (ask.destructive) ButtonVariant.Danger else ButtonVariant.Primary,
                    size = ButtonSize.Small,
                )
            }
        },
    )
}

/** Runs [onExpired] once when [model] says the sign-in expired, clearing the flag first (the model outlives the page). */
@Composable
internal fun AdminSessionExpiry(model: AdminViewModel, onExpired: () -> Unit) {
    val expired by model.sessionExpired.collectAsStateWithLifecycle()
    LaunchedEffect(expired) {
        if (expired) {
            model.consumeSessionExpired()
            onExpired()
        }
    }
}

/** One field of an [AdminForm]. [options], when given, are picked with chips instead of typed. */
data class AdminField(
    val key: String,
    val label: String,
    val placeholder: String? = null,
    val initial: String = "",
    val password: Boolean = false,
    val required: Boolean = true,
    val multiline: Boolean = false,
    val supporting: String? = null,
    val options: List<String> = emptyList(),
)

/** A small form in a dialog: its fields, and the button that sends them, which is the confirmation. */
data class AdminForm(val title: String, val message: String?, val fields: List<AdminField>, val confirm: String, val onConfirm: (Map<String, String>) -> Unit)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminFormDialog(form: AdminForm?, onDismiss: () -> Unit) {
    var shown by remember { mutableStateOf(form) }
    form?.let { shown = it }
    val current = shown ?: return
    // Fresh fields for each form: nothing typed into the last one (a key) carries over.
    val states = remember(current) { current.fields.associate { it.key to androidx.compose.foundation.text.input.TextFieldState(it.initial) } }
    val picks = remember(current) { androidx.compose.runtime.mutableStateMapOf<String, String>().apply { current.fields.filter { it.options.isNotEmpty() }.forEach { put(it.key, it.initial.ifBlank { it.options.first() }) } } }
    fun valueOf(field: AdminField): String = if (field.options.isNotEmpty()) picks[field.key].orEmpty() else states.getValue(field.key).text.toString()
    val complete = current.fields.all { !it.required || valueOf(it).isNotBlank() }
    Dialog(
        visible = form != null,
        onDismissRequest = onDismiss,
        title = current.title,
        message = current.message,
        actions = {
            LunaHermesActions(alignment = Alignment.End) {
                Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                Button(
                    current.confirm,
                    onClick = {
                        val values = current.fields.associate { it.key to valueOf(it).let { v -> if (it.password) v else v.trim() } }
                        onDismiss()
                        current.onConfirm(values)
                    },
                    enabled = complete,
                    size = ButtonSize.Small,
                )
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (field in current.fields) {
                if (field.options.isNotEmpty()) {
                    // Named as the text fields beside it are, close over its own choices.
                    Column {
                        Text(field.label, style = Theme[typography][label], color = Theme[colors][textSecondary], modifier = Modifier.padding(start = 4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (option in field.options) {
                                dev.hermeskotlin.designsystem.components.Chip(option, selected = picks[field.key] == option, onClick = { picks[field.key] = option })
                            }
                        }
                    }
                } else {
                    dev.hermeskotlin.designsystem.components.TextField(
                        state = states.getValue(field.key),
                        label = field.label,
                        placeholder = field.placeholder,
                        supportingText = field.supporting,
                        password = field.password,
                        singleLine = !field.multiline,
                        maxLines = if (field.multiline) 6 else 1,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(autoCorrectEnabled = false),
                    )
                }
            }
        }
    }
}

/** Holds the one form a page may have open. */
class AdminFormState {
    var form by mutableStateOf<AdminForm?>(null)
        private set

    fun open(form: AdminForm) {
        this.form = form
    }

    fun dismiss() {
        form = null
    }
}

@Composable
internal fun rememberAdminForm(): AdminFormState = remember { AdminFormState() }

/** Bytes as "1.2 GB". */
internal fun bytesText(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    val rounded = if (value >= 10 || unit == 0) value.toLong().toString() else ((value * 10).toLong() / 10.0).toString()
    return "$rounded ${units[unit]}"
}
