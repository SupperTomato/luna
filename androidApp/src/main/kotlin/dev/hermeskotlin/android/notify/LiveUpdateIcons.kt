package dev.hermeskotlin.android.notify

import android.content.Context
import android.graphics.Bitmap
import dev.hermeskotlin.android.widget.WidgetPhase

/**
 * The picture beside a Live Update, for the system template's large icon: the face of the chat it tells of, [chats]' first,
 * with a small moon at its side, in copper while it waits for the user and half lit while it works; or, with several at work,
 * up to three of them on one orbit. A bot has its own face, any other chat the Moon's.
 */
internal fun liveUpdateIcon(context: Context, chats: List<String>, working: Boolean, needsYou: Boolean, bots: BotNotifier): Bitmap {
    val faces = chats.map { chat -> bots.botWithChat(chat)?.let { BotIcons.face(context, it, bots.picture(it)) } ?: WorldIcons.moon(context) }
    return when {
        needsYou -> WorldIcons.marked(context, faces.first(), WidgetPhase.NeedsYou)
        faces.size > 1 -> WorldIcons.orbit(context, faces)
        working -> WorldIcons.marked(context, faces.first(), WidgetPhase.Working)
        else -> faces.first()
    }
}
