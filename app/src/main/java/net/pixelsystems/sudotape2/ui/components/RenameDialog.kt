package net.pixelsystems.sudotape2.ui.components

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import net.pixelsystems.sudotape2.R

/**
 * Asks for a new name, under [title], with [current] selected so typing replaces it. [onRename] gets the name
 * as typed when [confirmLabel] (Rename) is tapped; a blank one can't be confirmed. It also names a new project.
 * A name is a short label, at most [MAX_NAME_LENGTH] characters, with a count under the field; a name already
 * longer (from before the limit) can only be shortened, so nothing is cut off unseen.
 */
@Composable
fun RenameDialog(
    title: String,
    current: String,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String = stringResource(R.string.rename),
) {
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(current, selection = TextRange(0, current.length)))
    }
    val focus = remember { FocusRequester() }
    val canRename = text.text.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                // Typing stops at the limit, and a paste is cut to it; shortening is always allowed
                onValueChange = {
                    text = when {
                        it.text.length <= MAX_NAME_LENGTH || it.text.length <= text.text.length -> it
                        // At or past the limit already: nothing more goes in
                        text.text.length >= MAX_NAME_LENGTH -> text
                        // A paste that would overflow: cut to fit
                        else -> it.copy(text = it.text.take(MAX_NAME_LENGTH))
                    }
                },
                modifier = Modifier.focusRequester(focus),
                singleLine = true,
                supportingText = {
                    Text(stringResource(R.string.name_length, text.text.length, MAX_NAME_LENGTH))
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canRename) onRename(text.text) }),
            )
        },
        confirmButton = {
            TextButton(onClick = { onRename(text.text) }, enabled = canRename) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}

/**
 * The longest a project's or photo's name may be: a short label, not a description. An
 * export is named "project - photo", so it stays well inside a file name's limit too.
 */
const val MAX_NAME_LENGTH = 50
