package dev.hermeskotlin.core.push4

import org.koin.dsl.module

/** push4's core objects: the connector's pairing, its keys, the push log, luna-approvals. In UiModule.kt's sharedModules. */
val push4CoreModule = module {
    single { Push4ConnectorPairApi(get()) }
    single { Push4ConnectorStore(get()) }
    single { Push4ConnectorSetup(get(), get()) }
    single { Push4PushLog(get()) }
    single { Push4ApprovalsApi(get()) }
    // push5: replies sent from notifications off-network; the phone's storage when its module provides one.
    single { dev.hermeskotlin.core.push5.Push5ReplyBook(getOrNull<dev.hermeskotlin.core.push5.Push5ReplyPersistence>() ?: dev.hermeskotlin.core.push5.Push5MemoryPersistence()) }
}

/** A forgotten gateway's push log entries and connector keys go with its Inbox (one line in AppViewModel). */
suspend fun push4ForgetGateway(gateway: String) {
    val koin = org.koin.mp.KoinPlatform.getKoinOrNull() ?: return
    runCatching { koin.getOrNull<Push4PushLog>()?.forget(gateway) }
    runCatching { koin.getOrNull<Push4ConnectorStore>()?.forget(gateway) }
}

/**
 * Where Luna's relay should hand the connector's pushes on this device: its UnifiedPush endpoint, or the ntfy topic
 * Notifications anywhere listens on. Android's only; null elsewhere (the desktop has no push channel of this kind).
 */
fun interface Push4RelayTarget {
    fun target(): String?
}
