package dev.hermeskotlin.ui.replycards

import dev.hermeskotlin.ui.chat.supportsWidgetIsolation

/**
 * Whether live cards may run here: the WebView provider's version ([version], read by the caller) is one the inline
 * widgets trust to isolate a page. A provider that is missing or broken throws when read (upstream #751), which counts
 * as none: false, never a crash. Once merged with the inline widgets' `currentWebViewPackageOrNull()` the Android
 * caller can read it through that.
 */
internal fun cardRuntime5Usable(version: () -> String?): Boolean =
    try {
        supportsWidgetIsolation(version())
    } catch (_: RuntimeException) {
        false
    }

/**
 * Whether the sandbox WebView took the isolation it was given, as read back from its settings: network loads
 * blocked, no file or content access, no DOM storage. Any other answer means no card program runs in it.
 */
internal fun cardSandbox5Isolated(blockNetworkLoads: Boolean, allowFileAccess: Boolean, allowContentAccess: Boolean, domStorageEnabled: Boolean): Boolean =
    blockNetworkLoads && !allowFileAccess && !allowContentAccess && !domStorageEnabled
