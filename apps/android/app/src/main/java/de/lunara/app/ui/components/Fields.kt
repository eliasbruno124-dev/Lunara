package de.lunara.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.theme.ControlShape
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType

/** A text field with its name above it. The name stays readable while somebody types. */
@Composable
fun LunaraTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Off where a heading right above already names the field. Screen readers still hear the name. */
    showLabel: Boolean = true,
    help: String? = null,
    error: String? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    maxLength: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    maxLines: Int = minLines,
    style: TextStyle = LunaraType.body,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
) = PrivateKeyboard {
    val colors = LunaraTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    BasicTextField(
        value = value,
        // Cut off instead of refused, so that pasted text is not lost.
        onValueChange = { onValueChange(it.take(maxLength)) },
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) { error?.let { error(it) } },
        enabled = enabled,
        textStyle = style.copy(color = if (enabled) colors.ink else colors.inkFaint),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = maxLines == 1,
        minLines = minLines,
        maxLines = maxLines,
        visualTransformation = visualTransformation,
        interactionSource = interactions,
        cursorBrush = SolidColor(colors.ink),
        decorationBox = { input ->
            FieldFrame(label, help, error, showLabel) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .background(if (enabled) colors.raised else colors.well, ControlShape)
                        .border(
                            width = if (focused) 2.dp else 1.dp,
                            color = when {
                                error != null -> colors.alert
                                focused -> colors.ink
                                enabled -> colors.edge
                                else -> colors.line
                            },
                            shape = ControlShape,
                        )
                        .padding(start = 14.dp, end = if (trailing == null) 14.dp else 2.dp),
                    verticalAlignment = if (maxLines == 1) Alignment.CenterVertically else Alignment.Top,
                ) {
                    Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(placeholder, color = colors.inkFaint, style = LunaraType.body)
                        }
                        input()
                    }
                    trailing?.invoke()
                }
            }
        },
    )
}

/** For passwords and passphrases. They can be shown, because long ones are hard to type blind. */
@Composable
fun SecretField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    help: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    maxLength: Int = 128,
    /** What the keyboard does after the last field. Null leads to the next one. */
    onDone: (() -> Unit)? = null,
) {
    var visible by remember { mutableStateOf(false) }
    LunaraTextField(
        label = label,
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        help = help,
        error = error,
        enabled = enabled,
        maxLength = maxLength,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (onDone == null) ImeAction.Next else ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailing = {
            val action = stringResource(if (visible) R.string.hide_secret else R.string.show_secret)
            UnderlinedText(
                action,
                Modifier
                    .clickable(enabled = enabled, role = Role.Button) { visible = !visible }
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                style = LunaraType.small,
                color = LunaraTheme.colors.inkSoft,
            )
        },
    )
}

/** Names something that can be filled in. Headings over what is only shown are [Label]s. */
@Composable
internal fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = LunaraType.label)
}

@Composable
private fun FieldFrame(label: String, help: String?, error: String?, showLabel: Boolean, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showLabel) FieldLabel(label) else Box(Modifier.semantics { text = AnnotatedString(label) })
        content()
        when {
            error != null -> ErrorText(error)
            help != null -> Muted(help, style = LunaraType.small)
        }
    }
}

@Composable
fun ErrorText(text: String, modifier: Modifier = Modifier) {
    val alert = LunaraTheme.colors.alert
    Row(modifier.announced(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LineIcon(LunaraIcons.Warning, Modifier.padding(top = 2.dp), size = 20.dp, tint = alert)
        Text(text, color = alert, style = LunaraType.label)
    }
}
