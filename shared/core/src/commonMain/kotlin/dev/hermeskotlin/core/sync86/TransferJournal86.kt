package dev.hermeskotlin.core.sync86

import dev.hermeskotlin.core.chat.DraftStore
import dev.hermeskotlin.core.chat.OfflineOutbox
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.storage.KeyValueStore
import dev.hermeskotlin.core.sync86.TransferFailure86.Reason
import kotlinx.serialization.Serializable

/** Serialized by Transfers86.publication. Only opaque metadata, keyed by the authenticated transfer scope. */
internal class TransferJournal86(private val store: KeyValueStore) {
    @Serializable
    private class Staged(val item: TransferItem86, val proof: String)

    private fun key(scope: String) = "luna.transfer86.$scope"

    // An unsaved composer may still be live if its retirement threw. After a restart only DraftStore survives.
    private val liveDrafts = mutableMapOf<String, String>()

    suspend fun move(scope: String, item: TransferItem86, source: TransferSource86, retire: suspend () -> Boolean) {
        val pending = source.pending
        val proof = pending?.let { OfflineOutbox.transferProof86(it) } ?: digest(source.text)
        val staged = HermesJson.encodeToString(Staged(item, proof))
        val receipt = HermesJson.encodeToString(item)
        if (pending == null) liveDrafts[scope] = item.id
        store.put(key(scope), STAGED + staged)
        if (!retire()) {
            clear(scope, item)
            throw TransferFailure86(Reason.Changed)
        }
        liveDrafts.remove(scope)
        if (pending != null) verify(OfflineOutbox.retiredForTransfer86(store, pending.id, proof), Reason.Changed)
        // If this write fails the staged record still identifies the exact hidden upload and its source.
        store.put(key(scope), receipt)
    }

    suspend fun read(scope: String, gateway: GatewayUrl, profile: String?, session: String?): TransferItem86? {
        val saved = store.get(key(scope)) ?: return null
        // Old preflight markers carried no ID or revision. They cannot authorize an activation.
        if (saved == "staging") return null
        if (!saved.startsWith(STAGED)) return HermesJson.decodeFromString<TransferItem86>(saved).checked()
        val staged = HermesJson.decodeFromString<Staged>(saved.removePrefix(STAGED))
        val item = staged.item.checked()
        verify(item.state == "prepared" && DIGEST.matches(staged.proof))
        val retired = if (item.kind == "pending") {
            OfflineOutbox.retiredForTransfer86(store, "out-${item.id}", staged.proof)
        } else {
            liveDrafts[scope] != item.id && DraftStore(store).get(gateway, session, profile)?.let { digest(it) } != staged.proof
        }
        if (retired) return item // Only Finish may activate it; never do that during Refresh.
        clear(scope, item)
        return null
    }

    suspend fun clear(scope: String, item: TransferItem86) {
        store.remove(key(scope))
        liveDrafts.remove(scope)
        if (item.kind == "pending") OfflineOutbox.clearTransferProof86(store, "out-${item.id}")
    }

    private companion object { const val STAGED = "staging:" }
}
