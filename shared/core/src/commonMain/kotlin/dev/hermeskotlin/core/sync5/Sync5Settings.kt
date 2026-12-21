package dev.hermeskotlin.core.sync5

import kotlinx.serialization.Serializable

/** sync5's switches: the same read state, drafts and stash on every device. This device's own. */
@Serializable
data class Sync5Settings(
    /**
     * Notifications for a chat read, or an approval or question answered, on another device go here too: on each push,
     * on reconnect, and at once with herald-push's clear message. Off until it has run on a phone: a wrong clear would
     * hide a reply the user hasn't seen. Settings › Notifications.
     */
    val clearReadElsewhere: Boolean = false,
)
