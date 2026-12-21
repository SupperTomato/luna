package dev.hermeskotlin.core.projects5

import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

/** The projects5 port's objects: project pinboards. */
val projects5CoreModule = module {
    single { ProjectPinboards5(ProjectPins5Gateway(get(), get()), CoroutineScope(SupervisorJob() + Dispatchers.Default)) { getTimeMillis() } }
}
