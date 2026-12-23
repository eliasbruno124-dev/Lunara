package de.lunara.app.data.repository

import de.lunara.app.data.remote.dto.CycleProfileDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CycleSettingsTest {
    @Test
    fun `reads the profile of the server`() {
        val profile = CycleProfileDto(
            specialMode = "PREGNANCY",
            typicalCycleLengthOptional = 30,
            typicalPeriodLengthOptional = 4,
            predictionPaused = true,
            fertilityPredictionEnabled = true,
        )
        assertEquals(CycleSettings("PREGNANCY", 30, 4, predictionPaused = true, fertilityEstimated = true), CycleSettings.of(profile))
    }

    @Test
    fun `sends only what somebody changed`() {
        val before = CycleSettings(typicalCycleLength = 28, typicalPeriodLength = 5)
        assertEquals(emptyMap<String, Any?>(), before.changesSince(before))
        assertEquals(mapOf("fertilityPredictionEnabled" to true), before.copy(fertilityEstimated = true).changesSince(before))
        assertEquals(
            mapOf("specialMode" to "POSTPARTUM", "predictionPaused" to true),
            before.copy(specialMode = "POSTPARTUM", predictionPaused = true).changesSince(before),
        )
    }

    @Test
    fun `an emptied length is sent as null, so that the server forgets it`() {
        val before = CycleSettings(typicalCycleLength = 28)
        assertEquals(mapOf("typicalCycleLengthOptional" to null), before.copy(typicalCycleLength = null).changesSince(before))
    }

    @Test
    fun `a phase of life and a pause switch the forecast off`() {
        val regular = CycleSettings()
        assertFalse(regular.switchesPredictionsOff())
        assertTrue(regular.copy(predictionPaused = true).switchesPredictionsOff())
        assertTrue(regular.copy(specialMode = "PREGNANCY").switchesPredictionsOff())
    }
}
