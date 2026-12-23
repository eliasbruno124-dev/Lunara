package de.lunara.app.ui

import de.lunara.app.data.remote.dto.FertilityEstimateDto
import de.lunara.app.data.remote.dto.PredictionDto
import de.lunara.app.ui.cycle.RecordedPeriod
import de.lunara.app.ui.today.CheckIn
import de.lunara.app.ui.today.DayLog
import de.lunara.app.ui.today.FlowLevel
import de.lunara.app.ui.today.Tip
import java.time.Instant
import java.time.LocalDate

/** All of it is made up. Real entries have no place in tests and pictures. */
internal val TODAY: LocalDate = LocalDate.parse("2026-12-22")

internal fun period(start: String, end: String?) = RecordedPeriod(start, LocalDate.parse(start), end?.let(LocalDate::parse))

internal val PERIODS = listOf(
    period("2026-12-07", "2026-12-11"),
    period("2026-11-07", "2026-11-11"),
    period("2026-10-09", "2026-10-14"),
    period("2026-09-12", "2026-09-16"),
    period("2026-08-14", "2026-08-18"),
    period("2026-07-16", "2026-07-20"),
)

internal val PREDICTION = PredictionDto(
    available = true,
    confidence = "MEDIUM",
    basedOnCycleCount = 5,
    predictedStartFrom = "2027-01-04",
    predictedStartTo = "2027-01-08",
    predictedEndFrom = "2027-01-08",
    predictedEndTo = "2027-01-12",
    fertileWindowFrom = "2026-12-15",
    fertileWindowTo = "2026-12-24",
    fertilityEstimate = FertilityEstimateDto(
        enabled = true, available = true, estimated = true, reason = "AVAILABLE",
        basedOnCycleCount = 5, notContraception = true, doesNotConfirmOvulation = true,
    ),
)

internal val LOG = DayLog(FlowLevel.LIGHT, pain = 4, mood = "Calm", energy = 6, sleep = 7, symptoms = listOf("CRAMPS"), note = "Went for a walk.")

internal fun question(received: Boolean, response: String? = null, hoursAgo: Long = 1) = Instant.now().let { now ->
    CheckIn(
        id = "question",
        received = received,
        prompt = "Do you need anything from the shop?",
        response = response,
        createdAt = now.minusSeconds(hoursAgo * 3600),
        expiresAt = now.plusSeconds(3600),
        answeredAt = now.takeIf { response != null },
    )
}

internal val TIP = Tip(
    id = "tip",
    title = "Ask before you advise",
    body = "Advice nobody asked for often sounds like criticism.",
    action = "Ask: “Shall I bring you something, or would you rather have some quiet?”",
    personal = false,
    source = Tip.Source("Period pain (NHS)", "https://www.nhs.uk/symptoms/period-pain/"),
)
