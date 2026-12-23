package de.lunara.app.core.model

enum class UserRole { TRACKER, PARTNER }

data class AppSession(
    val userId: String,
    val displayName: String,
    val role: UserRole,
    val serverName: String,
    val serverVersion: String,
    val username: String = "",
)
