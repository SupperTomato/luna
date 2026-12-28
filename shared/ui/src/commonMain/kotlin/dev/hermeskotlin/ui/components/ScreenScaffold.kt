package dev.hermeskotlin.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.VerticalScrollbar
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.halo
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.pageTitle
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.textSecondary as textSecondaryColor
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.shell.opensOver
import dev.hermeskotlin.ui.windowControlsHeight
import org.jetbrains.compose.resources.stringResource

/**
 * A page on Luna's sky, inset-aware, with the page head when it has a [title] or [onBack]: Back, the title, the page's
 * [actions] and an optional search ([onSearch] puts a search button in the bar; [search] puts a field
 * under it, with [searchPlaceholder]). A long title wraps to [titleMaxLines] lines before any of it is cut off.
 *
 * With a bar, [content] runs at the card edge ([ScreenScaffoldEdge] from the screen's sides, where the bar's arrow and
 * last button stand: give section labels 12dp more, so they line up with the words in the cards) and scrolls, under a
 * hairline once some of it has gone up out of view. With [scrollable] false it gets the whole width and the rest of the
 * height, for a page that scrolls a lazy list itself (give it [ScreenScaffoldEdge] as content padding) or shows a state
 * (EmptyState, ListSkeleton and ReportSkeleton pad themselves). Without one it is the centred single column of the
 * onboarding-style screens, at 24dp.
 */
@Composable
fun ScreenScaffold(
    title: String? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    onSearch: (() -> Unit)? = null,
    search: TextFieldState? = null,
    searchPlaceholder: String = "",
    scrollable: Boolean = true,
    titleMaxLines: Int = 2,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bar = title != null || onBack != null
    Box(
        modifier
            .fillMaxSize()
            .background(Theme[colors][background])
            .halo()
            .opensOver()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val scroll = rememberScrollState()
        if (bar) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                LunaTopBar(title.orEmpty(), onBack = onBack, actions = actions, onSearch = onSearch, titleMaxLines = titleMaxLines)
                if (search != null) {
                    ScreenSearchField(
                        search,
                        searchPlaceholder,
                        Modifier.padding(start = ScreenScaffoldEdge, end = ScreenScaffoldEdge, bottom = 16.dp),
                    )
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .then(if (scrollable) Modifier.fadeWhereMore(scroll).verticalScroll(scroll) else Modifier)
                        .then(if (scrollable) Modifier.padding(start = ScreenScaffoldEdge, end = ScreenScaffoldEdge, bottom = 32.dp) else Modifier),
                    content = content,
                )
            }
        } else {
            Column(
                Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    // Room at the end for a last button's glow, which reaches about 24dp below it.
                    .padding(start = 24.dp, end = 24.dp, top = 36.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                content = content,
            )
        }
        // The desktop's scrollbar at the window's edge, below its buttons; a phone's thin thumb while it scrolls.
        if (scrollable) {
            VerticalScrollbar(
                scroll,
                Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(top = windowControlsHeight() + 4.dp, bottom = 4.dp, end = 2.dp),
            )
        }
    }
}

/** The head of a page inside another ([LunaPageHead]), with a search button after its [actions] when there's [onSearch]. */
@Composable
fun LunaTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    onSearch: (() -> Unit)? = null,
    titleMaxLines: Int = 2,
) = LunaPageHead(title, onBack, modifier, large = false, maxLines = titleMaxLines) {
    actions()
    if (onSearch != null) {
        IconButton(Glyphs.Search, contentDescription = stringResource(Res.string.luna_polish_search), onClick = onSearch, tint = Theme[colors][textSecondaryColor])
    }
}

/** The page's search field under its bar: the keyboard's Search key puts the keyboard away to see the matches. */
@Composable
private fun ScreenSearchField(state: TextFieldState, placeholder: String, modifier: Modifier) {
    val focus = LocalFocusManager.current
    TextField(
        state = state,
        placeholder = placeholder,
        leadingIcon = Glyphs.Search,
        clearable = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { focus.clearFocus() },
        modifier = modifier,
    )
}

/** What a page is for, in the serif's largest, and a line on what to do. An [icon] of its own stands over them in two tones. */
@Composable
fun ScreenHeader(icon: ImageVector?, title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (icon != null) UnstyledIcon(icon.duotone(), contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.padding(bottom = 8.dp).size(38.dp))
        PageTitle(title, Theme[typography][pageTitle], maxLines = 3)
        Text(subtitle, style = Theme[typography][body], color = Theme[colors][textSecondaryColor])
    }
}

/** How far a page's content sits from the screen's side under a [ScreenScaffold] bar: where its panes start ([PageCardSide]). */
val ScreenScaffoldEdge: Dp = PageCardSide

/**
 * How far an [IconButton]'s icon stands inside the target around it. A bar keeps its buttons this much closer to the
 * side than its page's edge, so it is the icon one sees that lines up with what's below, not the target one doesn't.
 */
internal val IconButtonInset: Dp
    @Composable @ReadOnlyComposable
    get() = if (LocalDesktopLayout.current) 9.dp else 14.dp
