package de.lunara.app.ui.today

import java.net.URI
import java.net.URISyntaxException

/** Health institutions, consumer advice and journals the built-in tips refer to. */
private val TRUSTED_HOSTS = setOf(
    "blogs.extension.iastate.edu",
    "cbtrust.org.uk",
    "dash.harvard.edu",
    "doi.org",
    "pmc.ncbi.nlm.nih.gov",
    "pubmed.ncbi.nlm.nih.gov",
    "womenshealth.gov",
    "www.aponet.de",
    "www.ccw.org.uk",
    "www.familienplanung.de",
    "www.gesundheit.gv.at",
    "www.gesundheitsinformation.de",
    "www.informedhealth.org",
    "www.nhs.uk",
    "www.verbraucherzentrale.de",
    "www.vzhh.de",
)

/**
 * The address behind a tip's source, or null if the app should not open it.
 * Whatever a server sends, it cannot turn a tip into a link to somewhere else.
 * The web app follows the same list, see `apps/web/src/tip-source.ts`.
 */
internal fun tipSourceLink(address: String): String? {
    val uri = try {
        URI(address)
    } catch (_: URISyntaxException) {
        return null
    }
    val plain = uri.scheme == "https" && uri.userInfo == null && uri.port == -1 && uri.fragment == null
    return uri.toASCIIString().takeIf { plain && uri.host in TRUSTED_HOSTS }
}
