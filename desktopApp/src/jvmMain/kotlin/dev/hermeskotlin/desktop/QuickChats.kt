package dev.hermeskotlin.desktop

import dev.hermeskotlin.core.cache.OfflineCache
import dev.hermeskotlin.core.chats3.matchesAll
import dev.hermeskotlin.core.chats3.searchWords
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.profiles.ProfileStore
import dev.hermeskotlin.core.sessions.SessionListFilter
import kotlinx.coroutines.CancellationException

/**
 * A chat the quick entry can open instead of asking something: its [title], when it was last active ([at], epoch seconds),
 * what its world is picked by ([seed]), and where it lives: its [gateway], and its [profile] there (null, the one the
 * gateway was launched as).
 */
internal data class QuickChat(
    val id: String,
    val title: String,
    val at: Double?,
    val seed: String,
    val gateway: GatewayUrl,
    val profile: String?,
)

/**
 * The chats of [gateway] and the profile picked on it, the last active first, as this computer last saved them. Only the
 * saved copy is read: opening the quick entry asks the gateway nothing. None while nobody is signed in ([gateway] null).
 */
internal suspend fun savedQuickChats(cache: OfflineCache?, profiles: ProfileStore, gateway: GatewayUrl?): List<QuickChat> {
    if (cache == null || gateway == null) return emptyList()
    val profile = try {
        profiles.get(gateway)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // Without knowing whose list it is, there is none to show.
        return emptyList()
    }
    val saved = cache.savedList(gateway, profile, SessionListFilter.Recent)?.sessions.orEmpty()
    return saved
        .filterNot { it.archived || it.isEmptyUntitled }
        .sortedByDescending { it.activityAt ?: 0.0 }
        .map { QuickChat(it.id, it.displayTitle, it.activityAt, it.lineageRootId ?: it.id, gateway, profile) }
}

/**
 * The [chats] whose title holds every word [typed], in their own order and at most [most]. A single letter says too little
 * to go by; a whole question stops matching by itself as it gets longer.
 */
internal fun quickMatches(typed: String, chats: List<QuickChat>, most: Int = QUICK_MATCHES): List<QuickChat> {
    if (typed.trim().length < 2) return emptyList()
    val words = searchWords(typed)
    return chats.asSequence().filter { matchesAll(it.title, words) }.take(most).toList()
}

/** The most chats the quick entry shows under its line. */
internal const val QUICK_MATCHES = 4
