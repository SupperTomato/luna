package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.activeModelFallback
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.models.RouteKind86
import dev.hermeskotlin.core.models.RouteRules86
import dev.hermeskotlin.core.models.RouteTarget86
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.core.models.routeKind86
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Route
import dev.hermeskotlin.designsystem.icons.SearchX
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.arrowFocus
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** What a kind of message is called. */
private fun RouteKind86.label86() = when (this) {
    RouteKind86.Simple -> Res.string.route86_simple
    RouteKind86.Code -> Res.string.route86_code
    RouteKind86.Complex -> Res.string.route86_complex
    RouteKind86.LongContext -> Res.string.route86_long
    RouteKind86.Attachment -> Res.string.route86_attachment
}

/** The exact way to a model, since two providers can have one of the same name. */
private fun RouteTarget86.label86() = "$provider / $model"

private fun ModelOption.target86() = RouteTarget86(provider, id)

/** Where a message would go if it were sent as things stand. */
@Composable
private fun RouteState86.destination(target: RouteTarget86?): String = when {
    target == null -> stringResource(Res.string.route86_current)
    find(target) == null -> stringResource(Res.string.route86_unavailable, target.label86())
    else -> target.label86()
}

/** The gateway has said which models it has, and [target] isn't one of them. */
private fun RouteState86.lacks(target: RouteTarget86?): Boolean = target != null && options.isNotEmpty() && find(target) == null

/**
 * Over the composer, where the message in it would go. It reads what is typed only while the rules are on, and says so before
 * anything is sent. A tap opens the models.
 */
@Composable
internal fun RoutePreview86(vm: ChatViewModel, chat: ChatState, attachments: Boolean, open: () -> Unit) {
    val view by vm.routing86.state.collectAsState()
    if (!view.rules.enabled) return
    val text = vm.composer.text.toString()
    val kind = remember(text, attachments, chat.usage) { routeKind86(text, attachments, chat.usage) }
    val target = view.rules.targets[kind]
    val paused = chat.running || chat.activeModelFallback != null || vm.routing86.projectModel || text.trimStart().startsWith("/")
    val written = attachments || text.isNotBlank()
    val words = when {
        paused -> stringResource(Res.string.route86_paused)
        !written -> stringResource(Res.string.moon_sheets_route_each)
        else -> stringResource(Res.string.chat_detail_line, stringResource(kind.label86()), view.destination(target))
    }
    Row(
        Modifier.sheetLight(stringResource(Res.string.chat_change_model), open).padding(horizontal = LunaSheetRowEdge, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnstyledIcon(Glyphs.Route, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(16.dp))
        Text(
            words,
            style = Theme[typography][bodySmall],
            color = Theme[colors][if (!paused && written && view.lacks(target)) danger else textSecondary],
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The open chat's rules, as [controller] has them. [loading] while the gateway is still listing its models. */
@Composable
internal fun RoutePage86(controller: RouteController86, loading: Boolean, onBack: () -> Unit, onRefresh: () -> Unit) {
    val view by controller.state.collectAsState()
    val scope = rememberCoroutineScope()
    RouteEditor86(view, onBack, onRefresh, onVerify = controller::requestVerification, loading = loading) { rules ->
        scope.launch { if (controller.save(view, rules)) onBack() else controller.requestVerification() }
    }
}

/**
 * A page of the chat's model sheet: which model each kind of message goes to, a line for each kind, in the order in which they
 * are tried. A line opens the models to pick from. Nothing changes until the whole set is applied with the key at the foot.
 */
@Composable
internal fun RouteEditor86(
    view: RouteState86,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onVerify: () -> Unit,
    loading: Boolean = false,
    onApply: (RouteRules86) -> Unit,
) {
    // The models can come in while one is choosing, and what was chosen so far stays. Another account or other rules start over.
    val basis = view.copy(options = emptyList())
    var draft by remember(basis) { mutableStateOf(view.rules) }
    var editing by remember(basis) { mutableStateOf<RouteKind86?>(null) }
    val desktop = LocalDesktopLayout.current
    val kind = editing
    val back: () -> Unit = { if (kind == null) onBack() else editing = null }
    if (!desktop) PlatformBackHandler(enabled = true, onBack = back)
    if (kind != null) {
        RouteTargets86(stringResource(kind.label86()), draft.targets[kind], view.options, loading, back) { target ->
            draft = draft.copy(targets = if (target == null) draft.targets - kind else draft.targets + (kind to target))
            editing = null
        }
        return
    }
    TallSheet {
        PageOverFoot(
            foot = {
                if (view.verified && draft.enabled && draft.targets.isEmpty()) {
                    SheetNote(stringResource(Res.string.moon_sheets_route_none), Modifier.padding(top = 14.dp), Theme[colors][textColor])
                }
                SheetKeys {
                    if (view.verified) {
                        Button(
                            stringResource(Res.string.common_apply),
                            onClick = { onApply(draft) },
                            size = ButtonSize.Large,
                            enabled = !draft.enabled || draft.targets.isNotEmpty() && draft.targets.values.all { view.find(it) != null },
                            loading = view.checking,
                        )
                    } else {
                        Button(
                            stringResource(if (view.checking) Res.string.common_checking else Res.string.route86_setup),
                            onClick = onVerify,
                            size = ButtonSize.Large,
                            loading = view.checking,
                        )
                    }
                    if (!desktop) Button(stringResource(Res.string.common_back), onClick = back, variant = ButtonVariant.Ghost)
                }
            },
        ) {
            RouteHead86(stringResource(Res.string.route86_title), stringResource(Res.string.route86_intro), back)
            if (view.verified) {
                SheetSwitchRow(stringResource(Res.string.route86_on), detail = null, on = draft.enabled, onChange = { draft = draft.copy(enabled = it) })
                if (view.options.isEmpty() && !loading) ModelsMissing86(onRefresh)
                LunaSheetLabel(stringResource(Res.string.obsidian_sheets_route_rules))
                for (each in RouteKind86.entries) {
                    val target = draft.targets[each]
                    RouteRule86(stringResource(each.label86()), target, missing = view.lacks(target)) { editing = each }
                }
                SheetNote(stringResource(Res.string.route86_scope), Modifier.padding(top = 10.dp), Theme[colors][textTertiary])
            } else if (view.failed) {
                SheetNote(stringResource(Res.string.route86_auth), color = Theme[colors][danger])
            }
        }
    }
}

/** The head of a page of the rules. A desktop's popover has the way back before the name; on a phone it is the last key at the foot. */
@Composable
private fun RouteHead86(name: String, note: String?, onBack: () -> Unit) {
    if (LocalDesktopLayout.current) PopoverPageHead(name, note, onBack) else SheetHead(name, note)
}

/** A kind of message by its [name] and, under it, the model it goes to; [missing] where the gateway no longer has that one. A tap picks another. */
@Composable
private fun RouteRule86(name: String, target: RouteTarget86?, missing: Boolean, onClick: () -> Unit) {
    Column(Modifier.sheetLine(onClick = onClick), verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
        Text(name, style = lunaRowWords, color = Theme[colors][textColor])
        when {
            target == null -> Text(stringResource(Res.string.route86_current), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            missing -> Text(stringResource(Res.string.route86_unavailable, target.label86()), style = Theme[typography][bodySmall], color = Theme[colors][danger])
            else -> Text(target.label86(), style = Theme[typography][code], color = Theme[colors][textSecondary])
        }
    }
}

/** The gateway's models didn't come: what was chosen still stands under this, but nothing else can be picked until they do. */
@Composable
private fun ModelsMissing86(onRefresh: () -> Unit) {
    Beside(
        start = { Text(stringResource(Res.string.chat_model_load_failed), style = Theme[typography][bodySmall], color = Theme[colors][danger]) },
        end = {
            Button(
                stringResource(Res.string.chat_try_again),
                onClick = onRefresh,
                modifier = Modifier.heightIn(min = MinTouchTarget),
                variant = ButtonVariant.Secondary,
                size = ButtonSize.Small,
            )
        },
        modifier = Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 12.dp),
    )
}

/**
 * The models the kind of message called [name] can go to, each with the exact way to it and its price, the [chosen] one with
 * its moon full. Keeping whichever model the chat has comes first. The search looks through names, ids and providers.
 */
@Composable
private fun RouteTargets86(
    name: String, chosen: RouteTarget86?, options: List<ModelOption>, loading: Boolean, onBack: () -> Unit, onPick: (RouteTarget86?) -> Unit,
) {
    val desktop = LocalDesktopLayout.current
    val query = rememberTextFieldState()
    val needle = query.text.toString().trim()
    val searching = needle.isNotEmpty()
    val named = remember(options) { options.map { it to displayModelName(it.id) } }
    val shown = remember(needle, named) {
        named.filter { (option, words) -> listOf(words, option.id, option.provider).any { it.contains(needle, ignoreCase = true) } }
    }
    val best = if (searching) shown.firstOrNull()?.first?.target86() else null
    val priced = remember(options) { options.any { it.price?.contains('/') == true } }
    val focus = remember { FocusRequester() }
    val search: @Composable () -> Unit = {
        if (options.isNotEmpty()) ModelSearchField(query, options.size, focus, onEnter = { best?.let(onPick) != null })
    }
    val list = rememberLazyListState()
    LaunchedEffect(needle) { list.requestScrollToItem(0) }
    if (!desktop) PlatformBackHandler(enabled = query.text.isNotEmpty()) { query.clearText() }
    // Escape goes back to the rules. Left to the sheet, it would leave them too, with all that isn't applied yet.
    val escape = Modifier.onKeyEvent { event ->
        val left = event.type == KeyEventType.KeyDown && event.key == Key.Escape
        if (left) onBack()
        left
    }
    TallSheet(searching, escape) {
        if (desktop || !searching) RouteHead86(name, note = null, onBack)
        if (desktop) search()
        ScrollbarBox(list, Modifier.fillMaxWidth().weight(1f, fill = searching && !desktop)) {
            LazyColumn(Modifier.fillMaxWidth().then(if (desktop) Modifier.heightIn(max = 410.dp) else Modifier).arrowFocus(), state = list) {
                if (!searching) item("current") {
                    Box(Modifier.padding(horizontal = LunaSheetCardEdge)) {
                        PickLine(selected = chosen == null, onClick = { onPick(null) }) {
                            Text(stringResource(Res.string.route86_current), style = lunaRowWords, color = Theme[colors][textColor], modifier = Modifier.weight(1f))
                        }
                    }
                }
                items(shown) { (option, words) ->
                    val target = option.target86()
                    Box(Modifier.padding(horizontal = LunaSheetCardEdge)) {
                        PickLine(selected = target == chosen, onClick = { onPick(target) }) {
                            Beside(
                                start = {
                                    Column {
                                        Text(words, style = lunaRowWords, color = Theme[colors][textColor])
                                        Text(target.label86(), style = Theme[typography][code], color = Theme[colors][textTertiary])
                                    }
                                },
                                end = { option.price?.let { ModelPrice(it.take(96)) } },
                                modifier = Modifier.weight(1f),
                                gap = 12.dp,
                                onBaseline = false,
                            )
                        }
                    }
                }
                if (shown.isEmpty()) item("empty") {
                    when {
                        options.isNotEmpty() -> LunaSheetEmpty(Glyphs.SearchX, stringResource(Res.string.chat_model_no_match, needle))
                        loading -> LunaSheetSkeleton(rows = 3)
                        else -> LunaSheetEmpty(Glyphs.CloudOff, stringResource(Res.string.chat_model_load_failed), error = true)
                    }
                }
                if (priced && !searching) item("prices") { ModelPricesNote() }
            }
        }
        if (!desktop) {
            search()
            SheetKeys { Button(stringResource(Res.string.common_back), onClick = onBack, variant = ButtonVariant.Ghost) }
        }
    }
}
