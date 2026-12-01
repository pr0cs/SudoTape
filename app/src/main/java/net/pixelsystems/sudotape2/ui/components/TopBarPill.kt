package net.pixelsystems.sudotape2.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import net.pixelsystems.sudotape2.R

/** A rounded group of related top-bar buttons, set apart from its neighbours, like the marker sheet's pill. */
@Composable
fun TopBarPill(content: @Composable RowScope.() -> Unit) {
    Surface(
        Modifier.padding(start = 8.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(content = content)
    }
}

/**
 * The pill of Export and Share, in the editor and while photos are selected; [onExport] is told which was tapped.
 * While an export is [under way][exporting], both wait, and the one that started it spins.
 */
@Composable
fun ExportSharePill(exporting: ExportFor?, onExport: (ExportFor) -> Unit) {
    TopBarPill {
        ExportButton(ExportIcon, R.string.export, ExportFor.GALLERY, exporting, onExport)
        ExportButton(ShareIcon, R.string.share, ExportFor.SHARE, exporting, onExport)
    }
}

@Composable
private fun ExportButton(
    icon: ImageVector,
    @StringRes label: Int,
    purpose: ExportFor,
    exporting: ExportFor?,
    onExport: (ExportFor) -> Unit,
) {
    IconButton(onClick = { onExport(purpose) }, enabled = exporting == null) {
        if (exporting == purpose) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            Icon(icon, contentDescription = stringResource(label))
        }
    }
}
