package dev.hermeskotlin.ui.scratch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.scratch.ScratchChat
import dev.hermeskotlin.core.scratch.ScratchCopy
import dev.hermeskotlin.core.scratch.ScratchDraft
import dev.hermeskotlin.core.scratch.ScratchIssue
import dev.hermeskotlin.core.scratch.ScratchReply
import dev.hermeskotlin.core.scratch.ScratchStorage
import dev.hermeskotlin.core.scratch.scratchTextFits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class ScratchAction { Upload, Use, Delete, Clear, Discard }

/** Belongs to one open editor. The gateway copy and write permission never survive closing it. */
internal class ScratchEditor(
    private val scope: CoroutineScope,
    private val notes: ScratchStorage,
    private val chat: ScratchChat,
    private val prepare: suspend () -> Unit = {},
    private val current: () -> Boolean,
) {
    private var stored: ScratchDraft? = null
    var draft by mutableStateOf<ScratchDraft?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    var localError by mutableStateOf(false)
        private set
    var tooLarge by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var remote by mutableStateOf<ScratchCopy?>(null)
        private set
    var issue by mutableStateOf<ScratchIssue?>(null)
        private set
    var question by mutableStateOf<ScratchAction?>(null)
        private set

    val canLeave get() = !saving && !(localError && draft != null)
    val ready get() = canLeave && draft != null && !busy && question == null

    fun open() {
        if (busy || draft != null || !current()) return
        busy = true
        scope.launch {
            try {
                val load = try {
                    prepare()
                    if (!current()) return@launch
                    notes.local(chat)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (!current()) return@launch
                stored = load
                draft = load
                localError = load == null
            } finally {
                busy = false
            }
        }
    }

    fun edit(value: String) {
        if (busy || question != null || draft == null || !current()) return
        tooLarge = !scratchTextFits(value)
        if (!tooLarge && value != draft?.text) replace(ScratchDraft(value))
    }

    fun retryLocal() {
        if (!localError || busy || !current()) return
        draft?.let(::replace) ?: open()
    }

    // Finish the last accepted edit even on rotation. Only local writes outlive the dialog. While one
    // is on disk, coalesce typing into the newest draft, never a second queue of individual keystrokes.
    private fun replace(value: ScratchDraft) {
        draft = value
        tooLarge = false
        localError = false
        if (saving) return
        saving = true
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                withContext(NonCancellable) {
                    while (stored != draft) {
                        val next = draft ?: break
                        if (!notes.write(chat, stored ?: break, next)) {
                            localError = true
                            break
                        }
                        stored = next
                    }
                }
            } finally {
                saving = false
            }
        }
    }

    /** Explicitly check once. No draft leaves the device, and a failed check revokes previous write permission. */
    fun check() {
        if (!ready || !current()) return
        remote = null
        exchange { notes.check(chat) }
    }

    fun ask(action: ScratchAction) {
        if (!current() || question != null) return
        if (action == ScratchAction.Discard) {
            if (localError && draft != null && !saving) question = action
            return
        }
        if (!ready) return
        val local = draft ?: return
        when (action) {
            ScratchAction.Upload -> if (local.text.isEmpty() || remote == null || local.text == remote?.text) return
            ScratchAction.Use, ScratchAction.Delete -> if (remote?.text == null) return
            ScratchAction.Clear -> if (local.text.isEmpty()) return
            ScratchAction.Discard -> return
        }
        question = action
    }

    fun cancel() { question = null }

    fun confirm() {
        val action = question ?: return
        question = null
        if (!current()) return
        if (action == ScratchAction.Discard) {
            draft = null
            remote = null
            open()
            return
        }
        if (!ready) return
        val seen = remote
        when (action) {
            ScratchAction.Clear -> replace(ScratchDraft())
            ScratchAction.Use -> {
                val text = seen?.text ?: return
                replace(ScratchDraft(text, synced = true))
                remote = ScratchCopy(text, seen.revision)
            }
            ScratchAction.Upload -> {
                val text = draft?.text ?: return
                val revision = seen?.revision ?: return
                exchange(write = true) { notes.save(chat, text, revision) }
            }
            ScratchAction.Delete -> {
                val revision = seen?.revision ?: return
                exchange(write = true) { notes.delete(chat, revision) }
            }
            ScratchAction.Discard -> Unit
        }
    }

    private fun exchange(write: Boolean = false, call: suspend () -> ScratchReply) {
        busy = true
        issue = null
        scope.launch {
            try {
                if (!current()) return@launch
                val result = call()
                if (!current()) return@launch
                issue = result as? ScratchIssue
                remote = result as? ScratchCopy
                // A 409 is a preview, never a retry. Deleting on the gateway keeps the local text.
                val local = draft ?: return@launch
                if (write && result is ScratchCopy && !result.conflict) {
                    replace(local.copy(synced = result.text != null))
                }
            } finally {
                busy = false
            }
        }
    }
}
