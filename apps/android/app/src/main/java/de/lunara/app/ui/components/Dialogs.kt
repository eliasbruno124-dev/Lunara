package de.lunara.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.theme.DialogShape
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType

internal val SheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
internal val DialogWidth = 448.dp

/** A sheet from below on phones, centred on larger screens. */
@Composable
fun LunaraDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** What somebody has written in it must not be lost by a tap beside it. */
    hasInput: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    DialogWindow(onDismiss, closesOutside = !hasInput) { sheet, safeArea ->
        DialogCard(title, onDismiss, modifier, if (sheet) SheetShape else DialogShape, safeArea, content)
    }
}

@Composable
internal fun DialogCard(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = SheetShape,
    safeArea: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .widthIn(max = DialogWidth)
            .fillMaxWidth()
            .background(LunaraTheme.colors.raised, shape)
            // A tap beside a button must not reach the area behind, which closes the dialog.
            .pointerInput(Unit) { detectTapGestures {} }
            .semantics { paneTitle = title }
            .then(safeArea)
            .verticalScroll(rememberScrollState())
            .padding(start = Gutter, top = 24.dp, end = Gutter, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(title, Modifier.weight(1f).semantics { heading() }, style = LunaraType.value)
            IconAction(
                LunaraIcons.Close,
                stringResource(R.string.close),
                onDismiss,
                Modifier.offset(x = 12.dp).tighten(8.dp),
            )
        }
        content()
    }
}

/** Asks before something is lost. */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismiss: String = stringResource(R.string.cancel),
    kind: ButtonKind = ButtonKind.DANGER,
    enabled: Boolean = true,
    problem: String? = null,
) {
    LunaraDialog(title, onDismiss, modifier) {
        Muted(text)
        problem?.let { ErrorText(it) }
        Actions {
            LunaraButton(confirm, onConfirm, kind = kind, enabled = enabled)
            LunaraButton(dismiss, onDismiss, kind = ButtonKind.QUIET)
        }
    }
}
