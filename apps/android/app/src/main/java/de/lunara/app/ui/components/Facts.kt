package de.lunara.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** What is known, line by line: the name on the left, the value on the right. */
@Composable
internal fun FactRows(facts: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val stacked = hasLargeText()
    Column(modifier) {
        facts.forEachIndexed { index, (name, value) ->
            if (index > 0) Rule()
            val row = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 10.dp)
            if (stacked) {
                Column(row) {
                    Muted(name)
                    Text(value)
                }
            } else {
                Row(row, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Muted(name, Modifier.weight(0.38f))
                    Text(value, Modifier.weight(0.62f))
                }
            }
        }
    }
}
