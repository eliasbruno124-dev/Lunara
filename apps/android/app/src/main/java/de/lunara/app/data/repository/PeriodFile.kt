package de.lunara.app.data.repository

enum class PeriodFileFormat(val mimeType: String, val extension: String) {
    CSV("text/csv", "csv"),
    JSON("application/json", "json"),
}

/** What an import would do. Nothing is written before somebody has seen this. */
data class PeriodImportSummary(val newCount: Int, val duplicateCount: Int, val conflictCount: Int) {
    val canImport: Boolean get() = newCount > 0 && conflictCount == 0
}

enum class PeriodFileProblem { INVALID_FORMAT, INVALID_DATE, AMBIGUOUS_DATE, TOO_LARGE, TOO_MANY, CHANGED, ACCOUNT_CHANGED }
