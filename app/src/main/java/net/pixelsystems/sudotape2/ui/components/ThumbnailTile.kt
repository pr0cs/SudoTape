package net.pixelsystems.sudotape2.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import net.pixelsystems.sudotape2.data.Project
import net.pixelsystems.sudotape2.data.StoredPhoto

/**
 * A tile in a grid: [photo]'s thumbnail with [text] below it. The home grid shows a project's first photo this
 * way, and a project's grid each of its photos. A [selected] tile is outlined and ticked; [onLongClick] is how
 * selection starts.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ThumbnailTile(
    project: Project,
    photo: StoredPhoto?,
    thumbnails: Thumbnails,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    text: @Composable ColumnScope.() -> Unit,
) {
    // Drawn again whenever the photo changes, which is when its markers may have
    val thumbnail by produceState<ImageBitmap?>(initialValue = null, project.id, photo) {
        value = photo?.let { thumbnails.of(project, it) }
    }
    Card(
        Modifier.clip(CardDefaults.shape).combinedClickable(onClick = onClick, onLongClick = onLongClick),
        border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        // A plain panel until the thumbnail arrives, or if the photo can't be read
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            // The thumbnail is already the tile's shape, cropped around its markers
            thumbnail?.let { Image(it, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            if (selected) {
                Icon(
                    CheckIcon,
                    contentDescription = null,
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(24.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .padding(3.dp),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
        Column(Modifier.padding(12.dp), content = text)
    }
}
