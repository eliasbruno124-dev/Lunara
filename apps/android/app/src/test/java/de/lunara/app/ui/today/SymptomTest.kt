package de.lunara.app.ui.today

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SymptomTest {
    @Test
    fun `shows common symptoms in the language of the reader`() {
        assertEquals("Krämpfe", Symptom.label("Cramps", inGerman = true))
        assertEquals("Cramps", Symptom.label("krämpfe", inGerman = false))
        assertEquals("Skin changes", Symptom.label("SKIN_CHANGES", inGerman = false))
    }

    @Test
    fun `leaves own words alone`() {
        assertEquals("Kalte Füße", Symptom.label("Kalte Füße", inGerman = false))
    }

    @Test
    fun `an entry counts as empty until something is filled in`() {
        assertTrue(DayLog().isEmpty)
        assertFalse(DayLog(pain = 0).isEmpty)
    }
}
