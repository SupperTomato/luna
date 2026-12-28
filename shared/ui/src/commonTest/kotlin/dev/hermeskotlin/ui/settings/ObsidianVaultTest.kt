package dev.hermeskotlin.ui.settings

import dev.hermeskotlin.core.vault.VaultSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The letter a saved login is filed under and what a password manager's row says, apart from the page that draws them. */
class ObsidianVaultTest {

    private fun manager(installed: Boolean = true, enabled: Boolean = true, needsUnlock: Boolean = true, unlocked: Boolean = false) = VaultSource(
        name = "bitwarden",
        displayName = "Bitwarden",
        enabled = enabled,
        needsUnlock = needsUnlock,
        unlocked = unlocked,
        installed = installed,
    )

    @Test
    fun aLoginIsFiledUnderTheFirstLetterOrDigitOfItsName() {
        assertEquals("T", loginMonogram("team wiki"))
        assertEquals("1", loginMonogram("1st bank"))
        assertEquals("É", loginMonogram("école"))
        assertEquals("银", loginMonogram("银行"))
    }

    @Test
    fun whatComesBeforeTheFirstLetterIsPassedOver() {
        assertEquals("B", loginMonogram("  “bank”"))
        assertEquals("W", loginMonogram("\r\nwork"))
        // An emoji is two chars and neither is a letter, so half of one is never drawn.
        assertEquals("M", loginMonogram("🔑 mail"))
    }

    @Test
    fun aNameWithoutALetterHasNoMonogram() {
        assertNull(loginMonogram(""))
        assertNull(loginMonogram(" \n"))
        assertNull(loginMonogram("🔑"))
    }

    @Test
    fun aManagerStandsWhereItsSwitchAndItsLockPutIt() {
        assertEquals(VaultStanding.Locked, manager().standing())
        assertEquals(VaultStanding.Unlocked, manager(unlocked = true).standing())
        // One with nothing to unlock is ready as soon as it's on.
        assertEquals(VaultStanding.Unlocked, manager(needsUnlock = false).standing())
    }

    @Test
    fun aManagerThatIsOffOrMissingIsNeverSaidToBeUnlocked() {
        assertEquals(VaultStanding.Off, manager(enabled = false, unlocked = true).standing())
        assertEquals(VaultStanding.Missing, manager(installed = false, enabled = true, unlocked = true).standing())
        assertEquals(VaultStanding.Missing, manager(installed = false, enabled = false).standing())
    }
}
