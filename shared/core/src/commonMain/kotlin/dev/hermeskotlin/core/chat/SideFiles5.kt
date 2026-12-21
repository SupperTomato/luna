package dev.hermeskotlin.core.chat

import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Staged files that went up for a `/btw` side question or a correction slipped into the running turn, the way
 * `prompt.submit`'s do: [refs] are the `@file:` references put ahead of the words, [images] the staged pictures named in
 * the request's `attachments` (`{path, mime}`, as hermes-mobile sends them on `prompt.btw` and `session.steer`:
 * https://github.com/Hy4ri/hermes-mobile @0a160df4e, Apache-2.0). [queued] are pictures a legacy gateway also queued for
 * the next prompt, which are taken back once the request is answered.
 */
internal class SideFiles5(val refs: List<String>, val images: List<StagedImage>, val queued: List<String>) {

    /** The words with the references ahead of them, as a prompt's are. */
    fun text(words: String): String = (refs + words).filter { it.isNotEmpty() }.joinToString("\n\n")

    /**
     * `attachments`, always present when files went (even with only references): a gateway that doesn't know the key
     * refuses it before anything runs, so files never go where they'd be ignored.
     */
    fun put(params: JsonObjectBuilder) {
        params.putJsonArray("attachments") {
            images.forEach { image ->
                addJsonObject {
                    put("path", image.path)
                    put("mime", image.mime)
                }
            }
        }
    }
}

/** How a side question with files ended. */
sealed interface SideFiles5Outcome {
    /** It went, files and all. */
    data object Sent : SideFiles5Outcome

    /** This gateway takes no files with it (stock Hermes): nothing went, and the files stay with the user. */
    data object Refused : SideFiles5Outcome

    /** It didn't go: [message] says why; the files stay with the user. */
    data class Failed(val message: String) : SideFiles5Outcome
}
