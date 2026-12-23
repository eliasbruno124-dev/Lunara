package de.lunara.app.ui.shell

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.lunara.app.R
import de.lunara.app.ui.components.Brand
import de.lunara.app.ui.components.BrandMark
import de.lunara.app.ui.components.Gutter
import de.lunara.app.ui.components.LineIcon
import de.lunara.app.ui.components.LunaraIcons
import de.lunara.app.ui.components.PageWidth
import de.lunara.app.ui.components.Rule
import de.lunara.app.ui.components.Toasts
import de.lunara.app.ui.components.bottomBarInsets
import de.lunara.app.ui.components.contentInsets
import de.lunara.app.ui.components.fitting
import de.lunara.app.ui.components.hasLargeText
import de.lunara.app.ui.components.topBarInsets
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType

enum class Tab(@param:StringRes val label: Int, val icon: ImageVector) {
    TODAY(R.string.today, LunaraIcons.Today),
    CALENDAR(R.string.calendar, LunaraIcons.Calendar),
    HISTORY(R.string.history, LunaraIcons.History),
    SETTINGS(R.string.settings, LunaraIcons.Settings);

    val tag: String get() = "tab-${name.lowercase()}"
}

private val TabLabel = LunaraType.small.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)

/** From here on the tabs fit beside the name, and a phone on its side keeps its height for the content. */
private val TabsOnTop = 720.dp

/**
 * The name of the app and where the entries are on top, the four screens at the thumb.
 *
 * @param notice stays above every screen until its cause is gone.
 */
@Composable
internal fun AppFrame(
    tab: Tab,
    onTab: (Tab) -> Unit,
    toasts: SnackbarHostState,
    modifier: Modifier = Modifier,
    status: @Composable () -> Unit = {},
    notice: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier) {
        val tabsOnTop = maxWidth >= TabsOnTop && !hasLargeText()
        Scaffold(
            topBar = { TopBar(status, tabs = if (tabsOnTop) ({ TopTabs(tab, onTab) }) else null) },
            bottomBar = { if (!tabsOnTop) TabBar(tab, onTab) },
            snackbarHost = { Toasts(toasts, if (tabsOnTop) Modifier.bottomBarInsets() else Modifier) },
            containerColor = LunaraTheme.colors.paper,
            contentColor = LunaraTheme.colors.ink,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { bars ->
            Column(Modifier.padding(bars).contentInsets(bars)) {
                notice()
                Box(Modifier.weight(1f)) { content() }
            }
        }
    }
}

@Composable
private fun TopBar(status: @Composable () -> Unit, tabs: (@Composable () -> Unit)?) {
    Column(Modifier.background(LunaraTheme.colors.paper).topBarInsets(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier
                .widthIn(max = if (tabs == null) PageWidth + Gutter * 2 else Dp.Infinity)
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = Gutter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasLargeText()) BrandMark(Modifier.padding(end = 12.dp)) else Brand(Modifier.padding(end = 12.dp))
            tabs?.invoke()
            status()
        }
        Rule()
    }
}

@Composable
private fun TopTabs(selected: Tab, onSelect: (Tab) -> Unit) {
    val ink = LunaraTheme.colors.ink
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tab.entries.forEach { tab ->
            val active = tab == selected
            Box(
                Modifier
                    .testTag(tab.tag)
                    .selectable(active, role = Role.Tab, onClick = { onSelect(tab) })
                    .heightIn(min = 56.dp)
                    .drawBehind {
                        if (active) drawRect(ink, Offset(12.dp.toPx(), size.height - 1.dp.toPx()), Size(size.width - 24.dp.toPx(), 2.dp.toPx()))
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(tab.label), color = tabColor(active), style = LunaraType.label, maxLines = 1)
            }
        }
    }
}

@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val ink = LunaraTheme.colors.ink
    Column(Modifier.background(LunaraTheme.colors.paper).bottomBarInsets(), horizontalAlignment = Alignment.CenterHorizontally) {
        Rule()
        BoxWithConstraints(Modifier.widthIn(max = PageWidth + Gutter * 2)) {
            val labels = Tab.entries.map { stringResource(it.label) }
            val style = fitting(labels, TabLabel, maxWidth / labels.size - 8.dp)
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                Tab.entries.forEachIndexed { index, tab ->
                    val active = tab == selected
                    Column(
                        Modifier
                            .weight(1f)
                            .testTag(tab.tag)
                            .selectable(active, role = Role.Tab, onClick = { onSelect(tab) })
                            .heightIn(min = 60.dp)
                            .drawBehind {
                                // Sits on the line above, like the marker of a register.
                                if (active) drawRect(ink, Offset(center.x - 20.dp.toPx(), -1.dp.toPx()), Size(40.dp.toPx(), 2.dp.toPx()))
                            }
                            .padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LineIcon(tab.icon, tint = tabColor(active))
                        Text(labels[index], color = tabColor(active), style = style, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun tabColor(active: Boolean): Color = if (active) LunaraTheme.colors.ink else LunaraTheme.colors.inkSoft
