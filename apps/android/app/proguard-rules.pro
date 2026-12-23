# The release build is not shrunk, see build.gradle.kts. These rules are for those who turn
# it on: Gson finds the fields of the following classes by name. With renamed fields the app
# could not read its own session, reminders and backups, and would send unknown names to the
# server.
-keepattributes Signature, *Annotation*

# Requests and answers of the server
-keep class de.lunara.app.data.remote.dto.** { *; }

# The encrypted backup file and the journal of a running import
-keep class de.lunara.app.data.backup.Portable* { *; }
-keep class de.lunara.app.data.backup.PortableBackupCrypto$* { *; }

# What the app keeps for itself, encrypted
-keep class de.lunara.app.data.preferences.LocalSettingsSnapshot { *; }
-keep class de.lunara.app.core.security.StoredCookie { *; }
-keep class de.lunara.app.data.repository.ForecastCache$Record { *; }
-keep class de.lunara.app.data.repository.Relationship { *; }
-keep class de.lunara.app.data.repository.RelationshipSnapshot { *; }
-keep class de.lunara.app.data.repository.SessionSecrets$PersistedAuthentikSession { *; }
-keep class de.lunara.app.notifications.NotificationDeliveryStore$DeliveryState { *; }

-dontwarn javax.annotation.**
