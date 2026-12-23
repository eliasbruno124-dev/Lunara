package de.lunara.app.ui.today

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TipSourceTest {
    @Test
    fun `opens known publishers`() {
        for (address in listOf(
            "https://www.nhs.uk/symptoms/period-pain/",
            "https://pubmed.ncbi.nlm.nih.gov/12345678/",
            "https://www.gesundheitsinformation.de/was-hilft-bei-regelschmerzen.html?part=1",
        )) assertEquals(address, tipSourceLink(address))
    }

    @Test
    fun `leaves everything else as plain text`() {
        for (address in listOf(
            "",
            "not an address",
            "http://www.nhs.uk/",
            "https://nhs.uk.example.org/",
            "https://www.nhs.uk.example.org/",
            "https://www.nhs.uk@example.org/",
            "https://example.org@www.nhs.uk/",
            "https://www.nhs.uk:8443/",
            "https://www.nhs.uk/#fragment",
            "https://www.nhs.uk\\@example.org/",
            "intent://www.nhs.uk/#Intent;end",
            "javascript:alert(1)",
        )) assertNull(address, tipSourceLink(address))
    }
}
