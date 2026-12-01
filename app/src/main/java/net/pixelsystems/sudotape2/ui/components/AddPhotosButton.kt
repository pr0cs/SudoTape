package net.pixelsystems.sudotape2.ui.components

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.launch
import net.pixelsystems.sudotape2.R
import net.pixelsystems.sudotape2.data.TakenPhotos

/** Takes a photo with the camera. Material Icons' "Photo Camera", Copyright Google, Apache License 2.0. */
val TakePhotoIcon: ImageVector = materialIcon(
    "PhotoCamera",
    "M12,12m-3.2,0a3.2,3.2 0,1 0,6.4 0a3.2,3.2 0,1 0,-6.4 0" +
        "M9,2L7.17,4H4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2h-3.17L15,2H9z" +
        "m3,15c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5 -2.24,5 -5,5z",
)

/** Chooses photos from the gallery. Material Icons' "Photo Library", Copyright Google, Apache License 2.0. */
val ChoosePhotosIcon: ImageVector = materialIcon(
    "PhotoLibrary",
    "M22,16V4c0,-1.1 -0.9,-2 -2,-2H8c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2z" +
        "m-11,-4l2.03,2.71L16,11l4,5H8l3,-4zM2,6v14c0,1.1 0.9,2 2,2h14v-2H4V6H2z",
)

/** Brings a project in from an archive. Material Icons' "Unarchive", Copyright Google, Apache License 2.0. */
val ImportArchiveIcon: ImageVector = materialIcon(
    "Unarchive",
    "M20.55,5.22l-1.39,-1.68C18.88,3.21 18.47,3 18,3H6c-0.47,0 -0.88,0.21 -1.15,0.55L3.46,5.22C3.17,5.57 3,6.01 3,6.5" +
        "V19c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2V6.5c0,-0.49 -0.17,-0.93 -0.45,-1.28z" +
        "M12,9.5l5.5,5.5H14v2h-4v-2H6.5L12,9.5zM5.12,5l0.82,-1h12l0.93,1H5.12z",
)

/**
 * The grids' **+**: tapped, it opens labelled buttons above it, *Take photo* and *Choose photos*, as 2012's did,
 * and on the home grid *Import archive* ([onImportArchive]); tapped again, it closes. [contentDescription] says what
 * **+** is for (a new project, or more photos).
 */
@Composable
fun AddPhotosButton(
    contentDescription: String,
    onTakePhoto: () -> Unit,
    onChoosePhotos: () -> Unit,
    onImportArchive: (() -> Unit)? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AnimatedVisibility(visible = open) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExtendedFloatingActionButton(
                    onClick = {
                        open = false
                        onTakePhoto()
                    },
                    icon = { Icon(TakePhotoIcon, contentDescription = null) },
                    text = { Text(stringResource(R.string.take_photo)) },
                )
                ExtendedFloatingActionButton(
                    onClick = {
                        open = false
                        onChoosePhotos()
                    },
                    icon = { Icon(ChoosePhotosIcon, contentDescription = null) },
                    text = { Text(stringResource(R.string.choose_photos)) },
                )
                if (onImportArchive != null) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            open = false
                            onImportArchive()
                        },
                        icon = { Icon(ImportArchiveIcon, contentDescription = null) },
                        text = { Text(stringResource(R.string.import_archive)) },
                    )
                }
            }
        }
        FloatingActionButton(onClick = { open = !open }, Modifier.padding(top = 4.dp)) {
            if (open) {
                Icon(CloseIcon, contentDescription = stringResource(R.string.close_menu))
            } else {
                Icon(AddIcon, contentDescription = contentDescription)
            }
        }
    }
}

/**
 * *Take photo*: a function that opens the phone's own camera app to take one photo, written to a new place from
 * [takenPhotos]. [onTaken] gets that place once a photo is there; a cancelled camera leaves nothing behind, and
 * [onFailed] hears of a camera that couldn't be opened. The place is kept in saved state, so the photo still
 * arrives if Android closed SudoTape while the camera was open.
 */
@Composable
fun rememberTakePhoto(takenPhotos: TakenPhotos, onTaken: (Uri) -> Unit, onFailed: () -> Unit): () -> Unit {
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val camera = rememberLauncherForActivityResult(TakePicture()) { taken ->
        val uri = target?.let(Uri::parse) ?: return@rememberLauncherForActivityResult
        target = null
        if (taken) onTaken(uri) else scope.launch { takenPhotos.discard(uri) }
    }
    return {
        scope.launch {
            val uri = try {
                takenPhotos.newTarget()
            } catch (e: IOException) {
                onFailed()
                return@launch
            }
            target = uri.toString()
            try {
                camera.launch(uri)
            } catch (e: ActivityNotFoundException) {
                // No camera app on the phone
                target = null
                takenPhotos.discard(uri)
                onFailed()
            }
        }
    }
}
