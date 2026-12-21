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
    /**
     * Composer drafts follow the user to their other devices through a file on the gateway (B2-3). Off: draft text
     * leaves the device for the gateway's computer. Settings › Sync.
     */
    val syncDrafts: Boolean = false,
)
