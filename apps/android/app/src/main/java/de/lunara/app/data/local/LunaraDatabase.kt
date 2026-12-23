package de.lunara.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Database(
    entities = [
        PeriodEntity::class,
        DailyLogEntity::class,
        MutationEntity::class,
        SyncMetadataEntity::class,
        PartnerDashboardEntity::class,
        PortableImportJournalEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class LunaraDatabase : RoomDatabase() {
    abstract fun periodDao(): PeriodDao
    abstract fun dailyLogDao(): DailyLogDao
    abstract fun mutationDao(): MutationDao
    abstract fun syncMetadataDao(): SyncMetadataDao
    abstract fun partnerDashboardDao(): PartnerDashboardDao
    abstract fun portableImportJournalDao(): PortableImportJournalDao

    /**
     * Encrypts the file anew. SQLCipher keeps the array itself for the next time it has to open the file,
     * so [passphrase] must stay as it is.
     */
    suspend fun changePassphrase(passphrase: ByteArray) {
        val file = openHelper.writableDatabase as SQLiteDatabase
        withTimeout(10.seconds) {
            while (true) {
                try {
                    return@withTimeout file.changePassword(passphrase)
                } catch (_: NullPointerException) {
                    // SQLCipher says it this way when a query is still using the connection.
                    delay(20.milliseconds)
                }
            }
        }
    }

    companion object {
        /** The file is encrypted. Without its [passphrase] nobody can read it, Lunara included. */
        fun open(context: Context, name: String, passphrase: ByteArray): LunaraDatabase {
            System.loadLibrary("sqlcipher")
            return Room.databaseBuilder(context, LunaraDatabase::class.java, name)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                // One connection for everything. Of several, only one would learn about a new passphrase.
                .setJournalMode(JournalMode.TRUNCATE)
                .addMigrations(MIGRATION_1_2)
                .build()
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `portable_import_journal` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `settingsJson` TEXT NOT NULL,
                        `createdAt` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}
