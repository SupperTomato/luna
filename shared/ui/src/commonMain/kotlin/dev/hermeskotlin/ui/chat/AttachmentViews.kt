package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledButton
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.AttachmentKind
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.chat.ShownAttachment
import dev.hermeskotlin.core.media.GatewayFileKind
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.SheetSection
import dev.hermeskotlin.designsystem.components.SheetTiles
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.sidewaysScroll
import dev.hermeskotlin.designsystem.icons.Camera
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Image as ImageIcon
import dev.hermeskotlin.designsystem.icons.Paperclip
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.files.filesMarkupTap
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource

/**
 * What goes with the message being written, each with a key to take it out again. [compact], over the chat's composer, a
 * piece is its picture or mark and its name on one soft pane; inside a composer a picture is seen in its own shape, and a
 * file is a row.
 */
@Composable
internal fun ComposerTray(
    attachments: List<OutgoingAttachment>,
    onRemove: (String) -> Unit,
    /** A tap on a picture: drawing on it before it's sent (files/FilesMarkup.kt); null leaves the pictures still. */
    onOpen: ((OutgoingAttachment) -> Unit)? = null,
    compact: Boolean = false,
) {
    Row(
        Modifier.sidewaysScroll().padding(bottom = if (compact) 8.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        attachments.forEach { attachment -> key(attachment.id) {
            val drawable = onOpen != null && attachment.kind == AttachmentKind.Image && attachment.source == null
            val tap = if (drawable) filesMarkupTap(attachment.name) { onOpen?.invoke(attachment) } else Modifier
            val picture = attachment.thumbnail?.let { rememberImageBitmap(it) }
            val remove = stringResource(Res.string.chat_remove_named, attachment.name)
            val style = Theme[typography][if (compact) caption else label]
            val most = with(LocalDensity.current) { style.fontSize.toDp() } * (if (compact) TRAY_NAME_COMPACT else TRAY_NAME)
            val words = @Composable { modifier: Modifier ->
                // Cut in the middle, so a long name still ends in what kind of file it is.
                Text(
                    attachment.name, modifier, style = style,
                    color = Theme[colors][textColor], maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
                )
            }
            when {
                compact -> Row(
                    Modifier.glass(RoundedCornerShape(Theme[radii][radiusMedium])).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(tap.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (picture != null) Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp))
                        else AttachmentMark(attachment.name, attachment.kind, TintedIconSize.Small, Modifier.padding(start = 8.dp))
                        words(Modifier.padding(start = if (picture != null) 8.dp else 4.dp).widthIn(max = most))
                    }
                    BarButton(Glyphs.X, remove, onClick = { onRemove(attachment.id) })
                }
                picture != null -> Box {
                    AttachedPicture(picture, attachment.name, height = 72.dp, least = 1f, modifier = tap)
                    RemoveFromPicture(remove, onClick = { onRemove(attachment.id) }, Modifier.align(Alignment.TopEnd))
                }
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(tap.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        AttachmentMark(attachment.name, attachment.kind, TintedIconSize.Medium)
                        Column(Modifier.padding(start = 12.dp).widthIn(max = most)) {
                            words(Modifier)
                            Text(
                                attachmentFacts(attachment.name, attachment.kind, attachment.size),
                                style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    BarButton(Glyphs.X, remove, onClick = { onRemove(attachment.id) })
                }
            }
        } }
    }
}

/** The most room a file's name gets in the tray, by the size of its letters, so that it holds as many at any text size. */
private const val TRAY_NAME = 12.8f
private const val TRAY_NAME_COMPACT = 9.4f

/**
 * Takes a picture out of the tray: a white cross on a dark disc, to read on any picture, in the middle of a full target
 * that reaches a little over the picture's corner.
 */
@Composable
private fun RemoveFromPicture(description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // Named on hover on the desktop, as an icon button is.
    Tooltip(stringResource(Res.string.common_remove), modifier.offset(x = 6.dp, y = (-6).dp)) {
        UnstyledButton(
            onClick = onClick,
            modifier = Modifier.size(MinTouchTarget).clip(CircleShape),
            indication = rememberHoverIndication(MediaStage.ink, CircleShape),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(26.dp).background(MediaStage.scrim, CircleShape), contentAlignment = Alignment.Center) {
                    UnstyledIcon(Glyphs.X, contentDescription = description, tint = MediaStage.ink, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

/** What went out with a prompt: its pictures side by side, each in its own shape and opening full size, and its files as rows. */
@Composable
internal fun SentAttachments(attachments: List<ShownAttachment>, messageKey: String = "") {
    val load = LocalMediaLoader.current
    val cache = LocalMediaCache.current
    val open = LocalOpenImage.current
    val player = LocalChatMediaPlayer.current
    val sources = LocalMediaSources.current
    // Audio and video play from the message: from the bytes sent from here, or the gateway's copy in history.
    val (clips, tiles) = attachments.partition { attachment ->
        attachment.mediaType != null && player.available && (attachment.original != null || attachment.gatewayPath != null && sources != null)
    }
    if (clips.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { clips.forEach { attachment ->
        val type = attachment.mediaType ?: return@forEach
        val media = remember(attachment.key, attachment.gatewayPath) {
            PlayableMedia(key = "sent|${attachment.key}|${attachment.gatewayPath}", source = attachment.gatewayPath, name = attachment.name, type = type, bytes = attachment.original)
        }
        val save: (suspend () -> ByteArray?)? = attachment.original?.let { bytes -> { bytes } } ?: attachment.gatewayPath?.let { path -> { load(path) } }
        MediaCard(media, save)
    } }
    if (tiles.isEmpty()) return
    val scopeKey = messageKey.ifEmpty { null }
    // A picture by itself is looked at; several are looked over, all of one height and as wide as they are.
    val height = if (tiles.count { it.kind == AttachmentKind.Image } > 1) 112.dp else 168.dp
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(GalleryGap),
        verticalArrangement = Arrangement.spacedBy(GalleryGap),
    ) {
        tiles.forEach { attachment -> key(attachment.key, scopeKey) {
            // History knows only where the gateway keeps an image; fetch it to show the same thumbnail.
            val initial = attachment.thumbnail ?: attachment.gatewayPath?.let { path ->
                cache?.cached(path, scopeKey)
            }
            val bytes by produceState(initial, attachment.thumbnail, attachment.gatewayPath, scopeKey) {
                val path = attachment.gatewayPath
                value = when {
                    attachment.thumbnail != null -> attachment.thumbnail
                    path == null -> null
                    cache != null -> cache.cached(path, scopeKey) ?: cache.load(path, scopeKey)
                    else -> load(path)
                }
            }
            val viewable = attachment.kind == AttachmentKind.Image && bytes != null
            val picture = bytes?.let { rememberImageBitmap(it) }
            Box(
                Modifier.clip(RoundedCornerShape(Theme[radii][radiusMedium])).handCursor(viewable).clickable(enabled = viewable) {
                    open(ViewerImage(attachment.name, source = attachment.gatewayPath, bytes = attachment.original, mediaScope = scopeKey))
                },
            ) {
                if (picture != null) AttachedPicture(picture, attachment.name, height)
                else SentFile(attachment.name, attachment.kind)
            }
        } }
    }
}

/** A sent file, and a picture of which only the name is known: its mark, its name and what it is, on the prompt's own ground. */
@Composable
private fun SentFile(name: String, kind: AttachmentKind) {
    // As wide as its words, for the prompt's bubble is no wider than what it holds.
    Row(Modifier.heightIn(min = 48.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        AttachmentMark(name, kind, TintedIconSize.Medium)
        Column(Modifier.weight(1f, fill = false).padding(start = LunaMarkGap)) {
            Text(name, style = lunaRowWords, color = Theme[colors][textColor], maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(attachmentFacts(name, kind), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * An attached picture [height] tall and as wide as its shape makes it, or lower where that is wider than there is room. One
 * far from square is trimmed, a tall one to no less than [least] of its height in width.
 */
@Composable
private fun AttachedPicture(bitmap: ImageBitmap, name: String, height: Dp, modifier: Modifier = Modifier, least: Float = 1 / MAX_PICTURE_SHAPE) = Image(
    bitmap = bitmap,
    contentDescription = name,
    contentScale = ContentScale.Crop,
    modifier = Modifier.heightIn(max = height)
        .aspectRatio((bitmap.width.toFloat() / bitmap.height).coerceIn(least, MAX_PICTURE_SHAPE))
        .clip(RoundedCornerShape(Theme[radii][radiusMedium])).then(modifier),
)

/** How far from square an attached picture is shown before it's trimmed: a 3:1 strip, or a 1:3 tall one. */
private const val MAX_PICTURE_SHAPE = 3f

/** The mark of something attached: a picture's, a PDF's, or by its name that of any other kind of file. */
@Composable
private fun AttachmentMark(name: String, kind: AttachmentKind, size: TintedIconSize, modifier: Modifier = Modifier) {
    val file = when (kind) {
        AttachmentKind.Image -> GatewayFileKind.Image
        AttachmentKind.Pdf -> GatewayFileKind.Pdf
        AttachmentKind.File -> GatewayFileKind.of(name)
    }
    TintedIcon(kindIcon(file), kindTint(file), modifier, size)
}

/** What something attached is and, where that is known, how big. */
@Composable
private fun attachmentFacts(name: String, kind: AttachmentKind, bytes: Long? = null): String = when (kind) {
    AttachmentKind.File -> fileFacts(name, bytes)
    else -> listOfNotNull(
        stringResource(if (kind == AttachmentKind.Pdf) Res.string.chat_kind_pdf else Res.string.chat_attachment_image),
        bytes?.let(::formatBytes),
    ).joinToString(", ")
}

/**
 * The + button's choices, grouped by what they're for. First what can be attached, as tiles, with the limits under them
 * ([subtitle], or else the chat's own); then the message's tools, [more]: the composer's own buttons that didn't fit
 * beside its field on a narrow phone ([ComposerFoldedTools]); then its drafts. A group with nothing to offer isn't shown.
 */
@Composable
internal fun AttachSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    picker: AttachmentPicker,
    subtitle: String? = null,
    more: List<ComposerTool> = emptyList(),
) {
    fun pick(action: () -> Unit) {
        onDismiss()
        action()
    }
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        val scroll = rememberScrollState()
        Column(Modifier.fadeWhereMore(scroll).verticalScroll(scroll)) {
            SheetHeader(stringResource(Res.string.chat_attach_title))
            SheetSection(
                stringResource(Res.string.obsidian_sheets_attach_media),
                note = subtitle ?: stringResource(Res.string.chat_attach_limits, OutgoingAttachment.MAX_COUNT, OutgoingAttachment.MAX_BYTES / 1_000_000),
            ) {
                // The three that every phone has fill the first row.
                SheetTiles {
                    SheetAction(stringResource(Res.string.chat_attach_photos), Glyphs.ImageIcon, onClick = { pick(picker::pickPhotos) })
                    SheetAction(stringResource(Res.string.chat_attach_camera), Glyphs.Camera, onClick = { pick(picker::takePhoto) })
                    SheetAction(stringResource(Res.string.chat_attach_files), Glyphs.Paperclip, onClick = { pick(picker::pickFiles) })
                    dev.hermeskotlin.ui.composer4.Composer4AttachScan(picker, { pick(it) }) // Scan document (composer4)
                    dev.hermeskotlin.ui.chatextras4.ChatExtras4AttachVideo(picker, { pick(it) }) // Record video (chatextras4)
                }
            }
            SheetSection(stringResource(Res.string.obsidian_sheets_attach_tools)) {
                more.forEach { tool -> SheetAction(tool.label, tool.icon, onClick = { pick(tool.onClick) }) }
            }
            SheetSection(stringResource(Res.string.port4_chatlist4_filter_drafts)) {
                dev.hermeskotlin.ui.sync5.Sync5StashRows({ pick(it) }) // Stash draft, Stashed drafts (sync5)
            }
        }
    }
}
