package de.lunara.app.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics

/** Tells password managers what belongs in a field. */
internal enum class Credential(internal val type: ContentType) {
    USERNAME(ContentType.Username),
    PASSWORD(ContentType.Password),
    NEW_USERNAME(ContentType.NewUsername),
    NEW_PASSWORD(ContentType.NewPassword),
}

internal fun Modifier.holds(credential: Credential): Modifier = semantics { contentType = credential.type }
