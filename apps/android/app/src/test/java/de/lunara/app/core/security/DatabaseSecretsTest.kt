package de.lunara.app.core.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DatabaseSecretsTest {
    private val secrets = Secrets()

    @Test
    fun `a new passphrase is kept and used from then on`() {
        val first = DatabaseSecrets.passphrase(secrets)

        assertEquals(32, first.size)
        assertArrayEquals(first, DatabaseSecrets.passphrase(secrets))
    }

    @Test
    fun `a passphrase that cannot be read is never replaced`() {
        val passphrase = DatabaseSecrets.passphrase(secrets)

        secrets.readable = false
        assertThrows(IllegalStateException::class.java) { DatabaseSecrets.passphrase(secrets) }

        secrets.readable = true
        assertArrayEquals(passphrase, DatabaseSecrets.passphrase(secrets))
    }

    private class Secrets : SecretStore {
        private val values = mutableMapOf<String, ByteArray>()
        var readable = true

        override fun contains(key: String) = key in values
        override fun putString(key: String, value: String?) = putBytes(key, value?.encodeToByteArray())
        override fun getString(key: String) = getBytes(key)?.decodeToString()
        override fun getBytes(key: String) = values[key]?.copyOf()?.takeIf { readable }
        override fun clear() = values.clear()

        override fun putBytes(key: String, value: ByteArray?) {
            if (value == null) values -= key else values[key] = value.copyOf()
            // The real store wipes what it was given, too.
            value?.fill(0)
        }
    }
}
