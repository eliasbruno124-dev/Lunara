package de.lunara.app.data.repository

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import de.lunara.app.data.remote.dto.CarePreferencesDto
import de.lunara.app.data.remote.dto.SharingSettingsDto
import de.lunara.app.data.remote.dto.UpdateCarePreferencesRequest
import de.lunara.app.data.remote.dto.UpdateSharingRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/** A switch shows its new position before the server has answered. A forgotten field would jump back for a moment. */
class ChangesInAdvanceTest {
    private val gson = Gson()

    @Test
    fun `every sharing switch shows its new position at once`() =
        assertEveryFieldArrives(SharingSettingsDto(), UpdateSharingRequest::class.java) { settings, change -> settings.with(change) }

    @Test
    fun `every answer about support shows at once`() =
        assertEveryFieldArrives(CarePreferencesDto(), UpdateCarePreferencesRequest::class.java) { answers, change -> answers.with(change) }

    private fun <T : Any, C> assertEveryFieldArrives(before: T, request: Class<C>, with: (T, C) -> T) {
        val fields = request.declaredFields.filterNot { it.isSynthetic || Modifier.isStatic(it.modifiers) }.map { it.name }
        assertTrue(fields.isNotEmpty())
        fields.forEach { field ->
            val expected = json(before)
            val change = JsonObject().apply { add(field, JsonPrimitive(!expected.get(field).asBoolean)) }
            expected.add(field, change.get(field))
            assertEquals(field, expected, json(with(before, gson.fromJson(change, request))))
        }
    }

    private fun json(value: Any): JsonObject = gson.toJsonTree(value).asJsonObject
}
