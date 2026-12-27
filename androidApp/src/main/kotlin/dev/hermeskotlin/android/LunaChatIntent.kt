package dev.hermeskotlin.android

import android.content.Context
import android.content.Intent
import dev.hermeskotlin.android.notify.ChatNotifications
import dev.hermeskotlin.core.chat.ChatLink

/** Open Luna without a target unless the chat is stored. An empty profile explicitly selects the launch profile. */
internal fun Context.lunaChatIntent(link: ChatLink?): Intent {
    val intent = Intent(this, LunaActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    val id = link?.storedSessionId ?: return intent
    intent.putExtra(ChatNotifications.EXTRA_OPEN_SESSION, id)
    link.profile?.let { intent.putExtra(ChatNotifications.EXTRA_OPEN_PROFILE, it) }
    return intent
}
