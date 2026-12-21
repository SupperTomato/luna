package dev.hermeskotlin.core.settings

import kotlinx.serialization.Serializable

/**
 * How tool calls and places look in a reply (round 5, replyviews5). Each changes only what is drawn: nothing is sent,
 * and nothing is fetched from the web without a tap (or the link-preview switch, for a tool's web picture).
 */
@Serializable
data class ReplyViews5Settings(
    /**
     * A tool's result drawn as what it is: web_search's sources (and a row of them under the reply), the pages it
     * opened as cards, read_file and write_file as numbered code, a list of records as a table; the raw output a tap
     * away. Also links a file name in a reply to the one file the turn read or changed.
     */
    val toolViews: Boolean = true,
    /**
     * Thumbnails of the pictures a tool is looking at or made, on its row (up to four): gateway files through the
     * gateway's file API; a web picture only with link previews on, or on a tap.
     */
    val toolPictures: Boolean = true,
    /**
     * A ```places card (drawn with reply-cards' drawn blocks) offers Show map, which loads OpenStreetMap tiles for the
     * area only when tapped. Off, the card is a list only.
     */
    val placesMap: Boolean = true,
)
