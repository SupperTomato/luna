package dev.hermeskotlin.core.sync5

import dev.hermeskotlin.core.backup.BackupInstall
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import org.koin.dsl.module

/** sync5's shared objects (in UiModule's sharedModules): the drafts shared across devices, the stash on this one. */
val sync5Module = module {
    single { Sync5Stash(get()) }
    single { dev.hermeskotlin.core.sync86.Transfers86(get(), get(), get(), get(), get(), get()) }
    single {
        val settings = get<SettingsStore>()
        val connection = get<GatewayConnection>()
        val install = get<BackupInstall>()
        Sync5DraftSync(
            drafts = get(),
            remote = GatewayFilesDraftsRemote(get(), get<SessionsApi>().uploads),
            store = get(),
            installId = install::id,
            enabled = { settings.settings.value?.sync5?.syncDrafts == true },
            enabledFlow = settings.settings.map { it?.sync5?.syncDrafts == true },
            connectedGateway = connection.state.map { (it as? ConnectionState.Connected)?.gateway },
        ).also { it.start(get<CoroutineScope>()) }
    }
}
