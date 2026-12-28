package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.media.LinkPreview
import dev.hermeskotlin.core.replycards.ReplyVideoLinks
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.ArrowUpRight
import dev.hermeskotlin.designsystem.icons.CirclePlay
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.LocalLinkPreviewLoader
import dev.hermeskotlin.ui.chat.MediaStage
import dev.hermeskotlin.ui.chat.hostOf
import dev.hermeskotlin.ui.chat.rememberDecodedImage
import dev.hermeskotlin.ui.chat.videoPlayIcon
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Draws [page] (ReplyVideoLinks.playerPage) in the sandboxed viewer with network allowed for it; false where the
 * platform can't, and the card opens the video outside the app instead.
 */
@Composable
internal expect fun ReplyVideoPlayer(page: String, name: String, modifier: Modifier): Boolean

/** Up to three video links in a finished reply, as cards. Nothing loads until Play, except a thumbnail with link previews on. */
@Composable
internal fun VideoCards(message: ChatMessage.Assistant, text: String) {
    val settings = LocalAppSettings.current
    if (message.streaming || !settings.replyCards.videoCards) return
    val videos = remember(text) { runCatching { ReplyVideoLinks.find(text) }.getOrDefault(emptyList()) }
    if (videos.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(if (settings.showLinkPreviews) 16.dp else 0.dp)) {
        videos.forEach { video -> key(video.url) { VideoCard(video, settings.showLinkPreviews) } }
    }
}

/**
 * One video, set as a figure on the page: its picture, which a tap plays in place, and what it is as the caption under it.
 * Without link previews there is no picture to show, so it's a single row until it plays.
 */
@Composable
private fun VideoCard(video: ReplyVideoLinks.Video, previews: Boolean) {
    // A thumbnail and title are fetched only as reply link previews are: with Settings › Link previews on.
    val pictured = previews && video.site != ReplyVideoLinks.Site.File
    var playing by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(pictured) }
    var preview by remember { mutableStateOf<LinkPreview?>(null) }
    val load = LocalLinkPreviewLoader.current
    if (pictured) {
        LaunchedEffect(video.url, load) {
            preview = runCatching { load(video.url) }.getOrNull()
            loading = false
        }
    }
    val uris = LocalUriHandler.current
    val open: () -> Unit = { runCatching { uris.openUri(video.url) } }
    // A desktop has no player of its own, so its Play is the browser's.
    val play: () -> Unit = { if (isDesktop) open() else playing = true }
    val site = when (video.site) {
        ReplyVideoLinks.Site.YouTube -> "YouTube"
        ReplyVideoLinks.Site.Vimeo -> "Vimeo"
        ReplyVideoLinks.Site.File -> hostOf(video.url)
    }
    val title = preview?.title?.takeIf { it.isNotBlank() } ?: video.url.substringAfterLast('/').substringBefore('?').takeIf { video.site == ReplyVideoLinks.Site.File } ?: site
    val from = if (video.startSeconds > 0) stringResource(Res.string.rcards_video_from, ReplyVideoLinks.clock(video.startSeconds)) else null
    val about = listOfNotNull(site.takeIf { it != title }, from).joinToString(", ")
    val playWord = stringResource(Res.string.rcards_video_play)

    Column(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
        if (playing || pictured) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                    .background(Theme[colors][well])
                    .then(if (playing) Modifier else Modifier.handCursor().clickable(role = Role.Button, onClick = play).semantics { contentDescription = playWord }),
                contentAlignment = Alignment.Center,
            ) {
                if (playing) {
                    val page = remember(video) { ReplyVideoLinks.playerPage(video) }
                    if (!ReplyVideoPlayer(page, title, Modifier.fillMaxSize())) {
                        LaunchedEffect(video.url) {
                            playing = false
                            open()
                        }
                    }
                } else {
                    val picture = preview?.image?.let { rememberDecodedImage(it, maxEdge = 960).bitmap }
                    when {
                        picture != null -> Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        loading -> Skeleton(Modifier.fillMaxSize(), RectangleShape)
                    }
                    PlayDisc()
                }
            }
        }
        Row(Modifier.padding(top = if (playing || pictured) 4.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            if (playing || pictured) CardRow(title, Modifier.weight(1f), detail = about)
            else CardRow(title, Modifier.weight(1f), detail = about, mark = { CardMark(Glyphs.CirclePlay) }, onClickLabel = playWord, onClick = play)
            if (playing) IconButton(Glyphs.X, contentDescription = stringResource(Res.string.rcards_close), onClick = { playing = false }, tint = Theme[colors][textTertiary], iconSize = KEY_GLYPH)
            // Its glyph ends where the words of the reply do.
            IconButton(
                Glyphs.ArrowUpRight,
                contentDescription = stringResource(Res.string.rcards_open),
                onClick = open,
                modifier = Modifier.offset(x = (MinTouchTarget - KEY_GLYPH) / 2),
                tint = Theme[colors][textTertiary],
                iconSize = KEY_GLYPH,
            )
        }
    }
}

private val KEY_GLYPH = 18.dp

/** The sign for Play on a video's picture: light on a dark disc, which reads on a bright frame as on a dark one. */
@Composable
private fun PlayDisc() {
    Box(Modifier.size(56.dp).background(MediaStage.scrim, CircleShape).border(1.dp, MediaStage.rim, CircleShape), contentAlignment = Alignment.Center) {
        UnstyledIcon(videoPlayIcon(playing = false), contentDescription = null, tint = MediaStage.ink, modifier = Modifier.size(32.dp))
    }
}
