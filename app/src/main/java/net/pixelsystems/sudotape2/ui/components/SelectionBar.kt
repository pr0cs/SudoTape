package net.pixelsystems.sudotape2.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import net.pixelsystems.sudotape2.R
import net.pixelsystems.sudotape2.data.StoredPhoto

/**
 * The top bar while tiles are selected: X to stop, how many are selected, and the actions, in pills as in the
 * editor. Rename is offered only when [count] is one, since it names a single item. With [onExport], Export and
 * Share come first ([ExportSharePill]); [exporting] is the export under way, if any. With [onShareArchives] (the
 * home grid's projects), Share joins Rename and Delete, sending each project as a ZIP archive; it spins while
 * [sharingArchives].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionTopBar(
    count: Int,
    onClose: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    exporting: ExportFor? = null,
    onExport: ((ExportFor) -> Unit)? = null,
    sharingArchives: Boolean = false,
    onShareArchives: (() -> Unit)? = null,
) {
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) { Icon(CloseIcon, contentDescription = stringResource(R.string.close_selection)) }
        },
        title = { Text(stringResource(R.string.selected_count, count)) },
        actions = {
            if (onExport != null) ExportSharePill(exporting, onExport)
            TopBarPill {
                if (onShareArchives != null) {
                    IconButton(onClick = onShareArchives, enabled = !sharingArchives) {
                        if (sharingArchives) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(ShareIcon, contentDescription = stringResource(R.string.share_as_archive))
                        }
                    }
                }
                if (count == 1) {
                    IconButton(onClick = onRename) { Icon(EditIcon, contentDescription = stringResource(R.string.rename)) }
                }
                IconButton(onClick = onDelete) { Icon(DeleteIcon, contentDescription = stringResource(R.string.delete)) }
            }
        },
    )
}

/**
 * Asks before deleting, and looks like it matters, since a delete can't be undone: a delete icon and a filled
 * Delete button in the theme's error colour, beside a plain Cancel. [title] names what goes; [text] says what is
 * lost, and that the originals in the gallery are not.
 */
@Composable
fun ConfirmDeleteDialog(title: String, text: String, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(DeleteIcon, contentDescription = null) },
        iconContentColor = colors.error,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            Button(
                onClick = onDelete,
                colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
            ) { Text(stringResource(R.string.delete)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * The body of a delete confirmation for [photos]: how many photos and markers will be permanently deleted (or that
 * the photos have no markers, so nothing done to them is lost), that it can't be undone, then [extra] if given (such as the project going too). Last, that the gallery's originals are
 * unaffected, but only when every photo has one: a photo taken in SudoTape with *Save to the gallery* off
 * ([StoredPhoto.onlyHere]) exists nowhere else, and the warning must not suggest a copy is safe.
 */
@Composable
fun deleteLossText(photos: List<StoredPhoto>, extra: String? = null): String {
    val markers = photos.sumOf { it.markers.size }
    val photoCount = pluralStringResource(R.plurals.photos_count, photos.size, photos.size)
    return listOfNotNull(
        // No markers means no work is lost, which is worth saying
        if (markers == 0) {
            stringResource(R.string.delete_loss_unmarked, photoCount)
        } else {
            stringResource(R.string.delete_loss, photoCount, pluralStringResource(R.plurals.markers_count, markers, markers))
        },
        stringResource(R.string.delete_cannot_be_undone),
        extra,
        if (photos.none { it.onlyHere }) stringResource(R.string.delete_originals_safe) else null,
    ).joinToString("\n\n")
}
