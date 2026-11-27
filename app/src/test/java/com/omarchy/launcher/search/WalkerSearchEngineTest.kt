package com.omarchy.launcher.search

import com.omarchy.launcher.data.AppEntry
import com.omarchy.launcher.theme.OmarchyPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkerSearchEngineTest {

    private val sampleApps = listOf(
        AppEntry("com.whatsapp", "Main", "WhatsApp", 'W'),
        AppEntry("org.mozilla.firefox", "Main", "Firefox", 'F'),
        AppEntry("com.termux", "Main", "Termux", 'T'),
        AppEntry("com.android.settings", "Main", "Settings", 'S')
    )

    @Test
    fun fuzzyMatchRanksExactAndPrefixHighest() {
        val results = WalkerSearchEngine.filterApps("ter", sampleApps)
        assertEquals("Termux", results.first().app.label)

        val subseq = WalkerSearchEngine.filterApps("wapp", sampleApps)
        assertEquals("WhatsApp", subseq.first().app.label)
    }

    @Test
    fun evaluatesArithmeticExpressions() {
        assertEquals("42", WalkerSearchEngine.evaluateMath("6 * 7"))
        assertEquals("14", WalkerSearchEngine.evaluateMath("2 + 3 * 4"))
        assertEquals("20", WalkerSearchEngine.evaluateMath("(2 + 3) * 4"))
    }

    @Test
    fun evaluatesThemeCommands() {
        val cmds = WalkerSearchEngine.evaluateCommands(
            ":theme tokyo",
            listOf(OmarchyPalette.FallbackTokyoNight)
        )
        assertTrue(cmds.any { it is WalkerCommand.SwitchTheme && it.theme.id == "tokyo-night" })
        assertNotNull(cmds.firstOrNull { it is WalkerCommand.OpenThemePicker })
    }
}
