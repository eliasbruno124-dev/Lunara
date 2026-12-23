package de.lunara.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.components.BackLink
import de.lunara.app.ui.components.Gutter
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.PageWidth
import de.lunara.app.ui.theme.LunaraType

/** The licenses of everything the app is built from, as they were published. */
@Composable
internal fun LicensesPage(text: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val paragraphs = remember(text) { licenseParagraphs(text) }
    Box(modifier.fillMaxSize().testTag("licenses"), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = PageWidth).fillMaxWidth(),
            contentPadding = PaddingValues(start = Gutter, top = 24.dp, end = Gutter, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column {
                    BackLink(stringResource(R.string.settings_about), onBack)
                    Text(
                        stringResource(R.string.licenses),
                        Modifier.padding(top = 12.dp, bottom = 8.dp).semantics { heading() },
                        style = LunaraType.value,
                    )
                }
            }
            items(paragraphs) { paragraph -> Muted(paragraph, style = LunaraType.small) }
        }
    }
}

/** License texts are wrapped and ruled for terminals. Within a paragraph the screen decides where lines end. */
internal fun licenseParagraphs(text: String): List<String> = text
    .lines()
    .filterNot { it.startsWith("---") }
    .joinToString("\n") { it.trim() }
    .split(Regex("\\n{2,}"))
    .map { paragraph -> if (paragraph.startsWith("- ")) paragraph else paragraph.replace('\n', ' ') }
    .filter { it.isNotBlank() }
