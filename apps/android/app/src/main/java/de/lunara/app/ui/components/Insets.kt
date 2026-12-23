package de.lunara.app.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The app draws behind the system bars. These keep its own parts clear of them. */
@Composable
internal fun Modifier.topBarInsets(): Modifier =
    windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))

/** The keyboard covers a bar at the bottom instead of lifting it. */
@Composable
internal fun Modifier.bottomBarInsets(): Modifier =
    windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))

/** What lies between the bars makes room for the part of the keyboard that is higher than the bar below. */
@Composable
internal fun Modifier.contentInsets(bars: PaddingValues): Modifier =
    consumeWindowInsets(bars).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).imePadding()

/** A page without bars, clear of everything including the keyboard. */
@Composable
internal fun Modifier.pageInsets(): Modifier = windowInsetsPadding(WindowInsets.safeDrawing)
