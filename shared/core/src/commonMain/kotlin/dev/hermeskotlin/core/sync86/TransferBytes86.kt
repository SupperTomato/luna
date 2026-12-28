package dev.hermeskotlin.core.sync86

import dev.hermeskotlin.core.auth.sha256
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.chat.OutboxEntry
import dev.hermeskotlin.core.network.HermesJson
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64
import kotlin.uuid.Uuid

internal const val MAX_BYTES = 4_000_000
private val MIME = Regex("[A-Za-z0-9][A-Za-z0-9.+_-]{0,62}/[A-Za-z0-9][A-Za-z0-9.+_-]{0,126}")
internal val DIGEST = Regex("[0-9a-f]{64}")
internal val ID = Regex("[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}")
internal fun digest(bytes: ByteArray) = sha256(bytes).toHexString()
internal fun digest(text: String) = digest(text.encodeToByteArray(throwOnInvalidSequence = true))
internal fun transferId() = Uuid.random().toString()

class TransferFailure86(val reason: Reason) : Exception() {
    enum class Reason { Changed, Invalid, Unsupported, Private, Unavailable }
}

internal fun verify(ok: Boolean, reason: TransferFailure86.Reason = TransferFailure86.Reason.Invalid) {
    if (!ok) throw TransferFailure86(reason)
}

/** A snapshot to move, not a reference to a local path. A held outbox entry keeps its own id and timestamp. */
class TransferSource86(
    val text: String,
    val files: List<OutgoingAttachment>,
    val pending: OutboxEntry? = null,
) {
    internal suspend fun pack(now: Long): String {
        validateText(text, files.size)
        if (pending != null) {
            // The transfer payload has no spending-account binding. Never turn a protected hold into plain text.
            verify(pending.spendAccount == null && pending.pausedForTransfer && pending.reviewOnly)
            verify(pending.text == text && files.isEmpty())
            verify(pending.id.startsWith("out-") && ID.matches(pending.id.drop(4)))
        }
        var remaining = MAX_BYTES.toLong()
        for (file in files) {
            validateMeta(file.name, file.mimeType, file.size, remaining)
            remaining -= file.size
        }
        val data = files.map { file ->
            val bytes = file.readExactly()
            TransferFile(file.name, file.mimeType, bytes.size, digest(bytes), Base64.encode(bytes))
        }
        return HermesJson.encodeToString(TransferPayload(
            if (pending == null) "draft" else "pending", text, data, pending?.createdAtMillis ?: now, pending?.id,
        ))
    }
}

private suspend fun OutgoingAttachment.readExactly(): ByteArray {
    val from = source ?: return bytes.copyOf()
    val result = ByteArray(from.size.toInt())
    val buffer = ByteArray(32_768)
    from.open().use { reader ->
        var offset = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = reader.read(buffer)
            if (count == -1) break
            verify(count in 1..buffer.size && offset + count <= result.size)
            buffer.copyInto(result, offset, 0, count)
            offset += count
        }
        verify(offset == result.size)
    }
    return result
}

private fun validateMeta(name: String, mime: String, size: Long, remaining: Long) {
    verify(size in 1..remaining && MIME.matches(mime))
    verify(name.encodeToByteArray().size in 1..255 && name.trim() == name && name != "." && name != "..")
    verify(name.none { it.isISOControl() || it.category == CharCategory.FORMAT || it in "/\\:\"" })
}

private fun validateText(text: String, count: Int) {
    verify(text.length <= 64_000 && text.encodeToByteArray(throwOnInvalidSequence = true).size <= 64_000 && '\u0000' !in text)
    verify(count in 0..OutgoingAttachment.MAX_COUNT && (count > 0 || text.isNotBlank()))
}

@Serializable
private class TransferFile(val name: String, val mime: String, val size: Int, val sha256: String, val data: String)

@Serializable
private class TransferPayload(
    val kind: String, val text: String, val files: List<TransferFile>, val createdAt: Long, val pendingId: String? = null,
)

class TransferAttachment86 internal constructor(val name: String, val mime: String, val size: Int)

/** Deliberately separate from DraftStore, Sync5 and OfflineOutbox. Only [TransferDesk86.send] can submit it. */
class TransferReview86 internal constructor(
    internal val desk: TransferDesk86,
    val item: TransferItem86,
    val text: String,
    val pendingId: String?,
    internal val attachments: List<OutgoingAttachment>,
) {
    val files = attachments.map { TransferAttachment86(it.name, it.mimeType, it.bytes.size) }
}

internal fun unpack(desk: TransferDesk86, item: TransferItem86, payload: String): TransferReview86 {
    verify(digest(payload) == item.revision)
    val input = HermesJson.decodeFromString<TransferPayload>(payload)
    verify(input.kind == item.kind && input.createdAt == item.createdAt && input.files.size == item.files)
    validateText(input.text, input.files.size)
    if (input.kind == "pending") {
        val key = input.pendingId.orEmpty()
        verify(input.files.isEmpty() && key == "out-${item.id}")
    } else verify(input.pendingId == null)
    var left = item.bytes.toLong()
    val files = input.files.map { part ->
        validateMeta(part.name, part.mime, part.size.toLong(), left)
        verify(part.data.length == (part.size + 2) / 3 * 4)
        val bytes = Base64.decode(part.data)
        verify(bytes.size == part.size && digest(bytes) == part.sha256)
        left -= bytes.size
        OutgoingAttachment(transferId(), part.name, part.mime, bytes)
    }
    verify(left == 0L)
    return TransferReview86(desk, item, input.text, input.pendingId, files)
}
