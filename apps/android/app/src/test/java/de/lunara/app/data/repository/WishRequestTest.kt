package de.lunara.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class WishRequestTest {
    @Test
    fun `line breaks and double spaces become one space, because the server refuses them`() {
        val wish = wishRequest(" Ein ruhiger\nAbend ", "Das  entspannt\t mich.\n", "Bring mir\r\nbitte einen Tee.")
        assertEquals("Ein ruhiger Abend", wish.titleDe)
        assertEquals("Das entspannt mich.", wish.bodyDe)
        assertEquals("Bring mir bitte einen Tee.", wish.callToActionDe)
    }

    @Test
    fun `nobody translates a wish, both languages show the words of the person`() {
        val wish = wishRequest("Mein Wunsch", "Das entspannt mich.", "Bitte bring mir meinen Tee.")
        assertEquals(
            listOf(wish.titleDe, wish.bodyDe, wish.callToActionDe),
            listOf(wish.titleEn, wish.bodyEn, wish.callToActionEn),
        )
    }
}
