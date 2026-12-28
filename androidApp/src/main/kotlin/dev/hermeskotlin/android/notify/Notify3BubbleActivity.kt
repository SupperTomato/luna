package dev.hermeskotlin.android.notify

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import dev.hermeskotlin.android.LunaActivity
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ChatLinks
import dev.hermeskotlin.core.chat.LastChatStore
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.settings.AppLockTimer
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.ui.AppViewModel
import dev.hermeskotlin.ui.BubbleModels
import dev.hermeskotlin.ui.chat.ChatViewModel
import dev.hermeskotlin.ui.di.CHAT_WINDOW
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named

/** A bot's chat in its own task. Rotation keeps both its link and its open session. */
class Notify3BubbleActivity : LunaActivity(), BubbleModels {
    private val chat by viewModel<Notify3BubbleWindow>()
    override val appModel by viewModel<AppViewModel> { chat.parameters() }
    override val chatModel by viewModel<ChatViewModel>(named(CHAT_WINDOW)) { chat.parameters() }
    private var delivery: Job? = null

    internal fun openBubble(intent: Intent, lock: AppLockTimer, gateways: GatewayRepository, notices: ChatNotifications) {
        delivery?.cancel()
        val window = chat
        delivery = lifecycleScope.launch {
            val bot = intent.getStringExtra(ChatNotifications.EXTRA_OPEN_BOT) ?: return@launch finish()
            val session = intent.getStringExtra(ChatNotifications.EXTRA_OPEN_SESSION) ?: return@launch finish()
            gateways.all()
            lock.locked.first { !it }
            fun owns() = window.current && notices.owns(intent)
            if (!owns()) return@launch finish()
            if (window.delivered != intent.identifier) {
                window.delivered = intent.identifier
                window.links.openOwnedBot(bot, null, session, ::owns)
            }
            // A sign-out, profile change or switch to another gateway retires this task too.
            combine(gateways.list, window.main.ownerVersion) { _, _ -> owns() }.first { !it }
            finish()
        }
    }
}

/** The main host holds just one session. A bubble must not replace it or change what the next launch restores. */
internal class Notify3BubbleWindow(val host: ChatHost, val main: ChatHost, notifier: ChatNotifier) : ViewModel() {
    val links = ChatLinks(mainWindow = false)
    private val lastChats = LastChatStore(InMemoryKeyValueStore())
    private val owner = main.ownerVersion.value
    val current get() = main.ownerVersion.value == owner
    var delivered: String? = null

    init {
        viewModelScope.launch { notifier.trackBubble(host, owner) }
    }

    fun parameters() = parametersOf(host, links, lastChats)

    override fun onCleared() = host.close()
}
