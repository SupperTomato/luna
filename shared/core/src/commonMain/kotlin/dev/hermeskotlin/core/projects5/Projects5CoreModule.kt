package dev.hermeskotlin.core.projects5

import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

/** The projects5 port's objects: project pinboards, the bots list's order, projects shared with profiles, the chat list's options. */
val projects5CoreModule = module {
    single { dev.hermeskotlin.core.bots.BotsOrder5Store(get()) }
    single { ChatList5PrefsStore(get()) }
    single { ProjectAgents5(get<dev.hermeskotlin.core.connection.GatewayConnection>(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    single { ProjectPinboards5(ProjectPins5Gateway(get(), get()), CoroutineScope(SupervisorJob() + Dispatchers.Default)) { getTimeMillis() } }
}
