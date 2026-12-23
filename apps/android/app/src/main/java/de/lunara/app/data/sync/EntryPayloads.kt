package de.lunara.app.data.sync

import com.google.gson.Gson
import de.lunara.app.data.local.DailyLogEntity
import de.lunara.app.data.local.PeriodEntity
import de.lunara.app.data.repository.toEntry

/**
 * An entry the way the server takes it: always all of it, with null for what is empty. Otherwise a
 * value that was removed here would stay there. Without a [version][of] the entry is new to the server.
 */
internal class EntryPayloads(private val gson: Gson) {
    private val withNulls = gson.newBuilder().serializeNulls().create()

    fun of(period: PeriodEntity, version: Long): String = json(version) {
        put("id", period.id)
        put("startDate", period.startDate)
        put("endDate", period.endDate)
        if (version == 0L) put(SOURCE, period.source)
    }

    fun of(log: DailyLogEntity, version: Long): String = json(version) {
        put("id", log.id)
        put("localDate", log.localDate)
        put("flowLevel", log.flowLevel)
        put("painLevel", log.painLevel)
        put("mood", log.mood)
        put("energy", log.energy)
        put("sleepQuality", log.sleepQuality)
        put("bodyTemperature", log.bodyTemperature)
        put("customSymptoms", log.toEntry(gson).symptoms)
        put("note", log.encryptedNote)
    }

    private fun json(version: Long, fields: MutableMap<String, Any?>.() -> Unit): String =
        withNulls.toJson(buildMap { fields(); if (version > 0L) put(VERSION, version) })

    companion object {
        const val VERSION = "version"

        /** Where an entry comes from. The server only takes it with a new one. */
        const val SOURCE = "source"
    }
}
