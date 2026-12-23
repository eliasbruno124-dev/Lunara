package de.lunara.app.data.backup

/** Counts characters the way people do, so that an emoji is one and not two. The web app follows the same rule. */
object PortableBackupPassphrasePolicy {
    const val MIN_CODE_POINTS = 12
    const val MAX_CODE_POINTS = 128
    const val MAX_UTF16_CODE_UNITS = MAX_CODE_POINTS * 2

    fun isValid(passphrase: CharArray): Boolean = isValid(java.nio.CharBuffer.wrap(passphrase))

    fun isValid(passphrase: CharSequence): Boolean {
        var index = 0
        var count = 0
        while (index < passphrase.length) {
            val current = passphrase[index]
            if (Character.isHighSurrogate(current)) {
                if (index + 1 >= passphrase.length || !Character.isLowSurrogate(passphrase[index + 1])) return false
                index += 2
            } else {
                if (Character.isLowSurrogate(current)) return false
                index += 1
            }
            count += 1
            if (count > MAX_CODE_POINTS) return false
        }
        return count >= MIN_CODE_POINTS
    }
}
