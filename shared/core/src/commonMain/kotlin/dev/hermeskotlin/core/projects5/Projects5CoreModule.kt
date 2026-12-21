package dev.hermeskotlin.core.projects5

import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

/** The projects5 port's objects: project pinboards, the bots list's order, projects shared with profiles, the chat list's options, bots from other gateways in rooms. */
val projects5CoreModule = module {
    single { dev.hermeskotlin.core.bots.BotsOrder5Store(get()) }
    single { ChatList5PrefsStore(get()) }
    single {
        val connection = get<dev.hermeskotlin.core.connection.GatewayConnection>()
        val repo = get<dev.hermeskotlin.core.gateway.GatewayRepository>()
        val auth = get<dev.hermeskotlin.core.auth.AuthApi>()
        RoomPeers5(
            home = { method, params ->
                val client = (connection.state.value as? dev.hermeskotlin.core.connection.ConnectionState.Connected)?.client
                    ?: throw dev.hermeskotlin.core.rpc.RpcException(0, "Not connected to the gateway.")
                client.request(method, params, timeoutMs = 60_000L)
            },
            links = get<dev.hermeskotlin.core.chatlist4.GatewayLinks>(),
            others = {
                val all = repo.all()
                val here = all.current
                val same = here?.let { all.sameMachine(it.url).map { g -> g.url }.toSet() + it.url }.orEmpty()
                all.ordered.filter { it.url !in same && auth.hasStoredSession(it.gatewayUrl) }
            },
        )
    }
    single { ProjectAgents5(get<dev.hermeskotlin.core.connection.GatewayConnection>(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    single { ProjectPinboards5(ProjectPins5Gateway(get(), get()), CoroutineScope(SupervisorJob() + Dispatchers.Default)) { getTimeMillis() } }
}
