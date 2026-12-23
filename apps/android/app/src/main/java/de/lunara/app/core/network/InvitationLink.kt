package de.lunara.app.core.network

import java.net.URI
import java.util.Locale

/**
 * An invitation as a link or QR code: `https://server/invite#invite=CODE`. It names the server and
 * the code, so one scan is enough to join. The code stands behind the `#`, which browsers never send.
 */
internal data class InvitationLink(val server: String, val code: String) {
    override fun toString(): String = "$server$PATH#$PARAMETER$code"

    companion object {
        private const val PATH = "/invite"
        private const val PARAMETER = "invite="

        /** Without the letters and digits that are easily mistaken for each other. */
        private val CODE = Regex("[A-HJ-NP-Z2-9]{8,12}")

        fun parse(text: String): InvitationLink? {
            val uri = secureUri(text) ?: return null
            if (uri.path != PATH) return null
            val code = uri.fragment?.takeIf { it.startsWith(PARAMETER) }?.let { typedCode(it.removePrefix(PARAMETER)) }
            return code?.let { InvitationLink(origin(uri), it) }
        }

        fun of(server: String?, code: String): InvitationLink? {
            val uri = secureUri(server.orEmpty())?.takeIf { it.fragment == null } ?: return null
            return typedCode(code)?.let { InvitationLink(origin(uri), it) }
        }

        /** The code in what somebody typed or scanned. Links to another server than [server] do not count. */
        fun codeFor(server: String?, text: String?): String? {
            val entered = text?.trim().orEmpty()
            typedCode(entered)?.let { return it }
            val expected = secureUri(server.orEmpty())?.let(::origin) ?: return null
            return parse(entered)?.takeIf { it.server == expected }?.code
        }

        private fun typedCode(text: String): String? = text.trim().uppercase(Locale.ROOT).takeIf(CODE::matches)

        private fun secureUri(text: String): URI? = runCatching { URI(text.trim()) }.getOrNull()?.takeIf {
            it.scheme.equals("https", ignoreCase = true) && !it.host.isNullOrBlank() && it.userInfo == null && it.query == null
        }

        private fun origin(uri: URI): String =
            "https://${uri.host.lowercase(Locale.ROOT)}" + if (uri.port == -1 || uri.port == 443) "" else ":${uri.port}"
    }
}
