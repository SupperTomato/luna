package dev.hermeskotlin.core.backup

import dev.hermeskotlin.core.models.RouteKind86
import dev.hermeskotlin.core.models.RouteRules86
import dev.hermeskotlin.core.models.RouteTarget86
import dev.hermeskotlin.core.settings.AppSettings
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RouteBackup86Test {
    @Test
    fun aBackupNeverExportsOrActivatesComposerRouting() = runTest {
        val install = TestInstall(this)
        install.current()
        val rules = RouteRules86(true, mapOf(RouteKind86.Complex to RouteTarget86("provider", "large")))
        install.settings.update { it.copy(composer4 = it.composer4.copy(routes86 = mapOf("private" to rules))) }
        val section = SettingsSection(install.settings, install.checks, install.gateways)
        assertFalse("composer4" in section.export().jsonObject)
        val localSnapshot = section.snapshot(section.export())
        assertTrue("composer4" in localSnapshot.jsonObject)
        assertTrue(planSettingsRestore(AppSettings(), localSnapshot).settings.composer4.routes86.isEmpty())
        assertEquals(rules, planSettingsRestore(install.current(), section.export()).settings.composer4.routes86["private"])
    }
}
