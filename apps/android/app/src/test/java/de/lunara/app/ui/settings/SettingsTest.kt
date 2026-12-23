package de.lunara.app.ui.settings

import de.lunara.app.core.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsTest {
    @Test
    fun `without a server nothing points to a partner or an account`() {
        val sections = SettingsSection.available(UserRole.TRACKER, withServer = false)
        assertTrue(sections.none { it in setOf(SettingsSection.PARTNER, SettingsSection.WISHES, SettingsSection.ACCOUNT, SettingsSection.DATA) })
        assertTrue(SettingsSection.DATA_ON_DEVICE in sections)
    }

    @Test
    fun `a partner cannot reach the settings of the cycle`() {
        val sections = SettingsSection.available(UserRole.PARTNER, withServer = true)
        assertTrue(sections.none { it in setOf(SettingsSection.CYCLE, SettingsSection.PARTNER, SettingsSection.WISHES, SettingsSection.DATA) })
        assertTrue(SettingsSection.SHARED_WITH_ME in sections)
    }

    @Test
    fun `no two entries of a list have the same name`() {
        for (role in listOf(UserRole.TRACKER, UserRole.PARTNER)) for (withServer in listOf(true, false)) {
            val titles = SettingsSection.available(role, withServer).map { it.title }
            assertEquals(titles.size, titles.toSet().size)
        }
    }

    @Test
    fun `license texts lose their line ends but not their paragraphs`() {
        val text = """
            |Apache License
            |Version 2.0
            |
            |-----------
            |
            |   1. Definitions.
            |      "License" shall mean
            |      the terms.
            |
            |- library one
            |- library two
        """.trimMargin()

        assertEquals(
            listOf("Apache License Version 2.0", "1. Definitions. \"License\" shall mean the terms.", "- library one\n- library two"),
            licenseParagraphs(text),
        )
    }

    @Test
    fun `the licenses of the libraries are complete`() {
        val text = File("src/main/res/raw/licenses.txt").readText()
        listOf("Apache License", "END OF TERMS AND CONDITIONS", "Zetetic", "SIL OPEN FONT LICENSE").forEach { part ->
            assertTrue(part, text.contains(part, ignoreCase = true))
        }
        assertFalse(licenseParagraphs(text).any { it.startsWith("---") })
    }
}
