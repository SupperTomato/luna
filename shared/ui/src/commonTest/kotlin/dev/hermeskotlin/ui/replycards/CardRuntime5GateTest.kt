package dev.hermeskotlin.ui.replycards

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CardRuntime5GateTest {
    @Test
    fun onlyAProviderTheWidgetsTrustRunsCards() {
        assertTrue(cardRuntime5Usable { "152.0.7977.0" })
        assertTrue(cardRuntime5Usable { "155.0.8059.43" })
        listOf(null, "", "unknown", "151.0.0.0").forEach { assertFalse(cardRuntime5Usable { it }, "$it") }
    }

    @Test
    fun aMissingOrBrokenProviderIsNoneNotACrash() {
        // WebView.getCurrentWebViewPackage() throws when the provider is missing or broken (upstream #751).
        assertFalse(cardRuntime5Usable { throw IllegalStateException("no WebView provider") })
        assertFalse(cardRuntime5Usable { throw UnsupportedOperationException("broken provider") })
    }

    @Test
    fun theIsolationMustHaveTakenEveryPart() {
        assertTrue(cardSandbox5Isolated(blockNetworkLoads = true, allowFileAccess = false, allowContentAccess = false, domStorageEnabled = false))
        assertFalse(cardSandbox5Isolated(blockNetworkLoads = false, allowFileAccess = false, allowContentAccess = false, domStorageEnabled = false))
        assertFalse(cardSandbox5Isolated(blockNetworkLoads = true, allowFileAccess = true, allowContentAccess = false, domStorageEnabled = false))
        assertFalse(cardSandbox5Isolated(blockNetworkLoads = true, allowFileAccess = false, allowContentAccess = true, domStorageEnabled = false))
        assertFalse(cardSandbox5Isolated(blockNetworkLoads = true, allowFileAccess = false, allowContentAccess = false, domStorageEnabled = true))
    }
}
