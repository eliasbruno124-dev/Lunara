package de.lunara.app.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InvitationLinkTest {
    private val server = "https://lunara.example"

    @Test
    fun `a scanned invitation names the server and the code`() {
        assertEquals(
            InvitationLink("https://lunara.example:8443", "ABCDEFGH2345"),
            InvitationLink.parse(" https://Lunara.example:8443/invite#invite=abcdefgh2345\n"),
        )
        assertEquals(server, InvitationLink.parse("https://lunara.example:443/invite#invite=ABCDEFGH")?.server)
    }

    @Test
    fun `other links are no invitation`() {
        listOf(
            "http://lunara.example/invite#invite=ABCDEFGH2345",
            "https://user@lunara.example/invite#invite=ABCDEFGH2345",
            "https://lunara.example/invite?code=ABCDEFGH2345",
            "https://lunara.example/invite?x=1#invite=ABCDEFGH2345",
            "https://lunara.example/invite#invite=ABCDEFGH2345&other=x",
            "https://lunara.example/invite/ABCDEFGH2345",
            "https://lunara.example/#invite=ABCDEFGH2345",
            "ABCDEFGH2345",
            "",
        ).forEach { assertNull(it, InvitationLink.parse(it)) }
    }

    @Test
    fun `the code stands behind the hash, which browsers never send`() {
        assertEquals("$server/invite#invite=ABCDEFGH2345", InvitationLink.of("$server/", "abcdefgh2345").toString())
        assertNull(InvitationLink.of("http://lunara.example", "ABCDEFGH2345"))
        assertNull(InvitationLink.of("https://user@lunara.example", "ABCDEFGH2345"))
        assertNull(InvitationLink.of(null, "ABCDEFGH2345"))
        assertNull(InvitationLink.of(server, "ABC"))
    }

    @Test
    fun `a typed code may have spaces around it and small letters`() {
        assertEquals("ABCDEFGH2345", InvitationLink.codeFor(null, "  abcdefgh2345\n"))
        assertEquals("ABCDEFGH", InvitationLink.codeFor(server, "abcdefgh"))
    }

    @Test
    fun `codes with a wrong length or letters that look alike do not count`() {
        listOf(null, "", "ABCDEFG", "ABCDEFGH23456", "ABCD1FGH", "ABCD0FGH", "ABCDIFGH", "ABCDOFGH", "ABCD FGH")
            .forEach { assertNull(it, InvitationLink.codeFor(server, it)) }
    }

    @Test
    fun `a link only counts for the server it belongs to`() {
        assertEquals("ABCDEFGH2345", InvitationLink.codeFor("$server/", "$server/invite#invite=abcdefgh2345"))
        assertNull(InvitationLink.codeFor(server, "https://other.example/invite#invite=ABCDEFGH2345"))
        assertNull(InvitationLink.codeFor(null, "$server/invite#invite=ABCDEFGH2345"))
    }
}
