package dev.hermeskotlin.ui.sessions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SidebarPollingTest {
    @Test
    fun pollsOnlyWhileTheOwnerIsStartedAndTheListIsShown() = runComposeUiTest {
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.CREATED }
        }
        val events = mutableListOf<Boolean>()
        val report: (Boolean) -> Unit = { events += it }
        val visible = mutableStateOf(true)
        val mounted = mutableStateOf(true)
        setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                if (mounted.value) SidebarPollingEffect(visible.value, report)
            }
        }
        runOnIdle {
            assertEquals(emptyList(), events)
            owner.lifecycle.currentState = Lifecycle.State.STARTED
            owner.lifecycle.currentState = Lifecycle.State.CREATED
        }
        runOnIdle {
            assertEquals(listOf(true, false), events)
            visible.value = false
        }
        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.STARTED }
        runOnIdle {
            assertEquals(listOf(true, false), events)
            visible.value = true
        }
        runOnIdle { visible.value = false }
        runOnIdle { visible.value = true }
        runOnIdle { mounted.value = false }
        runOnIdle { assertEquals(listOf(true, false, true, false, true, false), events) }
    }
}
