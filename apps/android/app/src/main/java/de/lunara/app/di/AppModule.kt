package de.lunara.app.di

import android.content.Context
import com.google.gson.Gson
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.lunara.app.core.security.KeystoreSecretStore
import de.lunara.app.core.security.DatabaseSecrets
import de.lunara.app.core.security.SecretStore
import de.lunara.app.data.local.LunaraDatabase
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SecurityModule {
    @Binds
    @Singleton
    abstract fun bindSecretStore(implementation: KeystoreSecretStore): SecretStore
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun gson(): Gson = Gson()

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context, secretStore: SecretStore): LunaraDatabase {
        // Without its key nobody can open a file that is left, for example after erasing was interrupted.
        if (!secretStore.contains(DatabaseSecrets.PASSPHRASE_KEY)) context.deleteDatabase(DATABASE)
        return LunaraDatabase.open(context, DATABASE, DatabaseSecrets.passphrase(secretStore))
    }

    private const val DATABASE = "lunara-encrypted.db"
}
