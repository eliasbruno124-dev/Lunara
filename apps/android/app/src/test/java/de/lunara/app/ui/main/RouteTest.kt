package de.lunara.app.ui.main

import de.lunara.app.ui.settings.SettingsSection
import de.lunara.app.ui.shell.Tab
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteTest {
    @Test
    fun `every page belongs to its tab`() {
        Tab.entries.forEach { assertEquals(it, Route.tab(Route.of(it))) }
        SettingsSection.entries.forEach { assertEquals(Tab.SETTINGS, Route.tab(Route.of(it))) }
        assertEquals(Tab.SETTINGS, Route.tab(Route.SECTION))
        assertEquals(Tab.SETTINGS, Route.tab(Route.LICENSES))
        assertEquals(Tab.TODAY, Route.tab(null))
    }

    @Test
    fun `no section takes the address of another page`() {
        val routes = Tab.entries.map(Route::of) + SettingsSection.entries.map(Route::of) + Route.LICENSES
        assertEquals(routes.size, routes.toSet().size)
    }
}
