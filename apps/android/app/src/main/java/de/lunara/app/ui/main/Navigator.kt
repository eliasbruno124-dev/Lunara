package de.lunara.app.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import de.lunara.app.ui.settings.SettingsSection
import de.lunara.app.ui.shell.Tab
import java.time.LocalDate

internal object Route {
    /** The four tabs with the bars around them. */
    const val TABS = "tabs"

    /** A day has the whole screen to itself. Nobody should leave a form by accident. */
    const val LOG = "log/{date}"
    const val DATE = "date"

    const val SECTION = "settings/{section}"
    const val NAME = "section"
    const val LICENSES = "settings/about/licenses"

    fun of(tab: Tab): String = tab.name.lowercase()
    fun of(section: SettingsSection): String = "settings/${section.name}"
    fun of(day: LocalDate): String = "log/$day"

    /** Every page behind a tab belongs to it. */
    fun tab(route: String?): Tab = Tab.entries.find { route?.substringBefore('/') == of(it) } ?: Tab.TODAY
}

/**
 * The way from one screen to another. A second tap on the same button never leads any further than the first.
 *
 * @param pages what lies between the bars.
 * @param screens what fills the whole screen.
 */
@Stable
internal class Navigator(val pages: NavHostController, val screens: NavHostController) {
    val tab: Tab
        @Composable get() {
            val entry by pages.currentBackStackEntryAsState()
            return Route.tab(entry?.destination?.route)
        }

    /** Every tab keeps its place. Choosing it again leads back to its beginning. */
    fun show(tab: Tab) {
        if (Route.tab(pages.currentBackStackEntry?.destination?.route) == tab) {
            pages.popBackStack(Route.of(tab), inclusive = false)
            return
        }
        pages.navigate(Route.of(tab)) {
            popUpTo(pages.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    /** Going back always leads to the list, no matter where somebody came from. */
    fun show(section: SettingsSection) {
        show(Tab.SETTINGS)
        backToSettings()
        pages.navigate(Route.of(section)) { launchSingleTop = true }
    }

    fun showLicenses() = pages.navigate(Route.LICENSES) { launchSingleTop = true }
    fun backToAbout() = pages.popBackStack(Route.SECTION, inclusive = false)
    fun backToSettings() = pages.popBackStack(Route.of(Tab.SETTINGS), inclusive = false)

    fun showLog(day: LocalDate) = screens.navigate(Route.of(day)) { launchSingleTop = true }
    fun closeLog() = screens.popBackStack(Route.TABS, inclusive = false)
}

@Composable
internal fun rememberNavigator(): Navigator {
    val pages = rememberNavController()
    val screens = rememberNavController()
    return remember(pages, screens) { Navigator(pages, screens) }
}
