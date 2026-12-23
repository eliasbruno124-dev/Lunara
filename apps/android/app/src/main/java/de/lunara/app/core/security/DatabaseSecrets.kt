package de.lunara.app.core.security

import java.security.SecureRandom

/** The key that opens the database. It is made once and kept in the [SecretStore]. */
object DatabaseSecrets {
    const val PASSPHRASE_KEY = "database.passphrase.v1"

    fun newPassphrase(): ByteArray = ByteArray(32).also(SecureRandom()::nextBytes)

    /**
     * Fails when there is a passphrase that cannot be read, because the Keystore of some phones does not
     * always answer. Replacing it would lock away everything somebody wrote. The next start tries again.
     */
    fun passphrase(secrets: SecretStore): ByteArray {
        secrets.getBytes(PASSPHRASE_KEY)?.let { return it }
        check(!secrets.contains(PASSPHRASE_KEY)) { "The key of the database cannot be read" }
        return newPassphrase().also { secrets.putBytes(PASSPHRASE_KEY, it.copyOf()) }
    }
}
