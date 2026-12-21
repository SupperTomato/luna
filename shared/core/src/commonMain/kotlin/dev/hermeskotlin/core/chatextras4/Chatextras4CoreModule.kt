package dev.hermeskotlin.core.chatextras4

import io.ktor.util.date.getTimeMillis
import org.koin.dsl.module

/** The chatextras4 port's objects: the For me lists. */
val chatextras4CoreModule = module {
    single { ForMeTasks(get()) { getTimeMillis() } }
    single { ForMeFiledCalls(get()) }
    // Steps Hermes files while Luna is out of sight, and one notice per batch (core/chatfinish5).
    single { dev.hermeskotlin.core.chatfinish5.ForMeAgentBatches(get(), get()) }
    single { dev.hermeskotlin.core.chatfinish5.ForMeAgentFiler(get(), get(), get(), get(), get(), get()) }
}
