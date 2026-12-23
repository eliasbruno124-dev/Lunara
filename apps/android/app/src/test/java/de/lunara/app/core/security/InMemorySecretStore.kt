package de.lunara.app.core.security

/** Keeps what the key store of a phone would encrypt, for as long as the test runs. */
internal class InMemorySecretStore : SecretStore {
    private val values = mutableMapOf<String, ByteArray>()

    override fun contains(key: String): Boolean = values.containsKey(key)

    override fun putString(key: String, value: String?) = putBytes(key, value?.encodeToByteArray())

    override fun getString(key: String): String? = getBytes(key)?.decodeToString()

    override fun putBytes(key: String, value: ByteArray?) {
        if (value == null) values.remove(key) else values[key] = value.copyOf()
        value?.fill(0)
    }

    override fun getBytes(key: String): ByteArray? = values[key]?.copyOf()

    override fun clear() = values.clear()
}
