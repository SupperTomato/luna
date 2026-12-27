package dev.hermeskotlin.ui.chat

/**
 * Whether something covers the open chat without stopping or leaving it, so the chat is off screen
 * ([ChatViewModel.onCovered]): a phone's Home ([homeOver]: the Sessions button and Back show it over the chat, which
 * stays composed under it), or Settings, a plugin page or the bot editor drawn over the whole app. A list docked beside
 * the chat (a tablet, an unfolded phone, a desktop window) covers nothing, so [homeOver] is false there. A page, room
 * or desktop room in the chat's place isn't here: it replaces the chat, whose disposal already takes it off screen.
 *
 * Without this, a reply that ended while the phone's Sessions list covered its chat was read on the gateway at once.
 */
internal fun chatCovered5(homeOver: Boolean, settingsOpen: Boolean, pluginOpen: Boolean, editorOpen: Boolean): Boolean =
    homeOver || settingsOpen || pluginOpen || editorOpen
