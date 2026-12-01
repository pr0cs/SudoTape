package net.pixelsystems.sudotape2.ui.photos

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import net.pixelsystems.sudotape2.R
import net.pixelsystems.sudotape2.data.TakenPhotos
import net.pixelsystems.sudotape2.ui.components.AddPhotosButton
import net.pixelsystems.sudotape2.ui.components.BackIcon
import net.pixelsystems.sudotape2.ui.components.ConfirmDeleteDialog
import net.pixelsystems.sudotape2.ui.components.Exporter
import net.pixelsystems.sudotape2.ui.components.RenameDialog
import net.pixelsystems.sudotape2.ui.components.SelectionTopBar
import net.pixelsystems.sudotape2.ui.components.ThumbnailTile
import net.pixelsystems.sudotape2.ui.components.Thumbnails
import net.pixelsystems.sudotape2.ui.components.deleteLossText
import net.pixelsystems.sudotape2.ui.components.photoLabel
import net.pixelsystems.sudotape2.ui.components.rememberTakePhoto
import net.pixelsystems.sudotape2.ui.components.shareImages

/**
 * A project's photos as a grid; tapping one opens it in the editor ([onOpenPhoto] gets its index). The title is
 * the project's name, and tapping it renames the project; **+** adds photos after the ones there. A long-press
 * selects photos, and the top bar then renames or deletes them; deleting the last leaves via [onBack].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotosScreen(
    viewModel: PhotosViewModel,
    thumbnails: Thumbnails,
    takenPhotos: TakenPhotos,
    onOpenPhoto: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val state = viewModel.state
    val project = state.project
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia()) { uris ->
        // An empty list is a cancelled picker. One photo opens in the editor, as everywhere; several stay here
        if (uris.isNotEmpty()) viewModel.addPhotos(uris, onOneAdded = onOpenPhoto)
    }
    // A photo taken here opens in the editor straight away, ready to mark up
    val takePhoto = rememberTakePhoto(
        takenPhotos,
        onTaken = { target -> viewModel.addTaken(target, onAdded = onOpenPhoto) },
        onFailed = viewModel::cameraFailed,
    )
    val selecting = state.selected.isNotEmpty()
    var renaming by rememberSaveable { mutableStateOf(false) }
    var renamingPhoto by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    // Each time the grid is shown, including on coming back from the editor, and each time the app comes back
    // to it: another SudoTape window, opened by a share from another app, may have added projects or photos
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.refresh() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(context.getString(it))
            viewModel.messageShown()
        }
    }
    // An Export of several says once how many it saved; a Share hands them all to one share sheet
    LaunchedEffect(state.savedCount) {
        state.savedCount?.let { count ->
            snackbar.showSnackbar(context.resources.getQuantityString(R.plurals.images_saved, count, count, Exporter.FOLDER))
            viewModel.messageShown()
        }
    }
    LaunchedEffect(state.toShare) {
        if (state.toShare.isNotEmpty()) {
            context.shareImages(state.toShare)
            viewModel.shareShown()
        }
    }
    // The project went with its last photo: nothing left to show here
    LaunchedEffect(state.gone) { if (state.gone) onBack() }
    // Back while selecting stops selecting, rather than leaving the project
    BackHandler(enabled = selecting, onBack = viewModel::clearSelection)

    Scaffold(
        topBar = {
            if (selecting && project != null) {
                // Each photo's export is named as the editor names it: "blue room - Photo 2"
                val exportNames = project.content.photos.mapIndexed { index, photo ->
                    stringResource(R.string.export_name, project.content.name, photoLabel(photo, index))
                }
                SelectionTopBar(
                    count = state.selected.size,
                    onClose = viewModel::clearSelection,
                    onRename = { renamingPhoto = true },
                    onDelete = { confirmingDelete = true },
                    exporting = state.exporting,
                    onExport = { purpose -> viewModel.exportSelected(purpose, exportNames) },
                )
            } else {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(BackIcon, contentDescription = stringResource(R.string.back)) }
                    },
                    title = {
                        if (project != null) {
                            Text(
                                project.content.name,
                                Modifier.clickable(onClickLabel = stringResource(R.string.rename_project)) { renaming = true },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (project != null && !selecting) {
                AddPhotosButton(
                    stringResource(R.string.add_photos),
                    onTakePhoto = takePhoto,
                    onChoosePhotos = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                project != null -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(project.content.photos, key = { _, photo -> photo.file }) { index, photo ->
                            ThumbnailTile(
                                project,
                                photo,
                                thumbnails,
                                selected = photo.file in state.selected,
                                // While selecting, a tap adds or removes; otherwise it opens
                                onClick = { if (selecting) viewModel.toggleSelected(photo.file) else onOpenPhoto(index) },
                                onLongClick = { viewModel.toggleSelected(photo.file) },
                            ) {
                                Text(
                                    photoLabel(photo, index),
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    // Adding photos copies them, which can take a moment; the grid stays usable meanwhile. An export
                    // of several shows how far it has got
                    if (state.exporting != null) {
                        LinearProgressIndicator(
                            progress = { state.exportProgress },
                            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                        )
                    } else if (state.busy) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                    }
                }
                state.unreadable -> Text(
                    stringResource(R.string.project_unreadable),
                    Modifier.align(Alignment.Center).padding(16.dp),
                )
                else -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
        }
    }

    if (renaming && project != null) {
        RenameDialog(
            title = stringResource(R.string.rename_project),
            current = project.content.name,
            onRename = { name ->
                viewModel.rename(name)
                renaming = false
            },
            onDismiss = { renaming = false },
        )
    }
    val photos = project?.content?.photos.orEmpty()
    val renamedIndex = photos.indexOfFirst { it.file == state.selected.singleOrNull() }
    if (renamingPhoto && renamedIndex >= 0) {
        RenameDialog(
            title = stringResource(R.string.rename_photo),
            current = photoLabel(photos[renamedIndex], renamedIndex),
            onRename = { name ->
                viewModel.renameSelected(name)
                renamingPhoto = false
            },
            onDismiss = { renamingPhoto = false },
        )
    }
    if (confirmingDelete && selecting && project != null) {
        val doomed = photos.withIndex().filter { (_, photo) -> photo.file in state.selected }
        val lastPhotos = doomed.size == photos.size
        ConfirmDeleteDialog(
            title = doomed.singleOrNull()?.let { (index, photo) ->
                stringResource(R.string.delete_named_title, photoLabel(photo, index))
            } ?: pluralStringResource(R.plurals.delete_photos_title, doomed.size, doomed.size),
            text = deleteLossText(
                photos = doomed.map { (_, photo) -> photo },
                extra = if (lastPhotos) stringResource(R.string.delete_last_photos, project.content.name) else null,
            ),
            onDelete = {
                viewModel.deleteSelected()
                confirmingDelete = false
            },
            onDismiss = { confirmingDelete = false },
        )
    }
}
