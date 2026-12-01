package net.pixelsystems.sudotape2.ui.home

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import android.content.res.Configuration
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import net.pixelsystems.sudotape2.R
import net.pixelsystems.sudotape2.data.Project
import net.pixelsystems.sudotape2.data.TakenPhotos
import net.pixelsystems.sudotape2.ui.components.AddPhotosButton
import net.pixelsystems.sudotape2.ui.components.SettingsIcon
import net.pixelsystems.sudotape2.ui.components.ConfirmDeleteDialog
import net.pixelsystems.sudotape2.ui.components.RenameDialog
import net.pixelsystems.sudotape2.ui.components.SelectionTopBar
import net.pixelsystems.sudotape2.ui.components.deleteLossText
import net.pixelsystems.sudotape2.ui.components.ThumbnailTile
import net.pixelsystems.sudotape2.ui.components.Thumbnails
import net.pixelsystems.sudotape2.ui.components.shareFiles
import net.pixelsystems.sudotape2.ui.components.rememberTakePhoto

/**
 * The home screen: every project as a tile, newest first, and **+** to start one from picked photos, named in the
 * name box first ([onCreated] then gets it). A long-press selects projects, and the top bar then renames or
 * deletes them; otherwise it opens Settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    thumbnails: Thumbnails,
    takenPhotos: TakenPhotos,
    onOpen: (Project) -> Unit,
    onCreated: (Project) -> Unit,
    onSettings: () -> Unit,
) {
    val state = viewModel.state
    val selecting = state.selected.isNotEmpty()
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia()) { uris ->
        // An empty list is a cancelled picker: no project is made
        if (uris.isNotEmpty()) viewModel.photosPicked(uris)
    }
    val pickPhotos = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
    val takePhoto = rememberTakePhoto(takenPhotos, onTaken = viewModel::photoTaken, onFailed = viewModel::cameraFailed)
    // A project archive made by Share: Android's file picker, showing ZIP files; the project opens once imported
    val archivePicker = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) viewModel.importArchive(uri, onImported = onOpen)
    }
    val importArchive = { archivePicker.launch(ARCHIVE_TYPES) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }

    // Each time the grid is shown, including on coming back from the editor, and each time the app comes back
    // to it: another SudoTape window, opened by a share from another app, may have added projects or photos
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.refresh() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(context.getString(it))
            viewModel.messageShown()
        }
    }
    // Archives made to share go to one share sheet, whose title (where it shows one) says they are ZIP archives
    LaunchedEffect(state.toShare) {
        if (state.toShare.isNotEmpty()) {
            val count = state.toShare.size
            context.shareFiles(
                state.toShare,
                "application/zip",
                context.resources.getQuantityString(R.plurals.share_archives_title, count, count),
            )
            viewModel.shareShown()
        }
    }
    // Back while selecting stops selecting, rather than leaving the app
    BackHandler(enabled = selecting, onBack = viewModel::clearSelection)

    // The same layout with no projects or many: Jesse Virgil's window art and the logo on one side (above, upright; to the
    // left, in landscape), and the projects or the ways to start in the dark area beside it
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val gridState = rememberLazyGridState()
    // Upright, the art scrolls away with the grid; once it has, the top bar shows the name instead
    val artGone by remember { derivedStateOf { !landscape && gridState.firstVisibleItemIndex > 0 } }
    val content: @Composable (PaddingValues, (@Composable () -> Unit)?) -> Unit = { padding, header ->
        HomeContent(
            state = state,
            gridState = gridState,
            thumbnails = thumbnails,
            padding = padding,
            header = header,
            onTile = { project -> if (selecting) viewModel.toggleSelected(project.id) else onOpen(project) },
            onLongTile = { project -> viewModel.toggleSelected(project.id) },
            onTakePhoto = takePhoto,
            onChoosePhotos = pickPhotos,
            onImportArchive = importArchive,
        )
    }

    Box(Modifier.fillMaxSize().background(Color.Black))
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            if (selecting) {
                SelectionTopBar(
                    count = state.selected.size,
                    onClose = viewModel::clearSelection,
                    onRename = { renaming = true },
                    onDelete = { confirmingDelete = true },
                    sharingArchives = state.sharing,
                    onShareArchives = viewModel::shareSelected,
                )
            } else {
                // See-through over the art, white on its black edge; solid, with the name, once the art is gone
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (artGone) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent,
                        titleContentColor = Color.White,
                        actionIconContentColor = if (artGone) MaterialTheme.colorScheme.onSurface else Color.White,
                    ),
                    title = {
                        if (artGone) {
                            Image(
                                ImageBitmap.imageResource(R.drawable.title_banner),
                                contentDescription = stringResource(R.string.app_name),
                                modifier = Modifier.height(28.dp),
                                filterQuality = FilterQuality.High,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onSettings) {
                            Icon(SettingsIcon, contentDescription = stringResource(R.string.settings))
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            // With no projects, the buttons beside the art do this
            if (!selecting && state.projects.isNotEmpty()) {
                AddPhotosButton(
                    stringResource(R.string.new_project),
                    onTakePhoto = takePhoto,
                    onChoosePhotos = pickPhotos,
                    onImportArchive = importArchive,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                TitlePane()
                Box(Modifier.weight(1f).fillMaxHeight()) { content(padding, null) }
            }
        } else {
            // The art goes up behind the status bar and the top bar, as the grid's first item
            content(PaddingValues(bottom = padding.calculateBottomPadding())) { TitleHeader() }
        }
        // An archive being imported: a bar under the top bar until the project opens
        if (state.importing) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = padding.calculateTopPadding()))
        }
    }

    NewProjectDialog(viewModel, onCreated)
    val renamed = state.projects.find { it.id == state.selected.singleOrNull() }
    if (renaming && renamed != null) {
        RenameDialog(
            title = stringResource(R.string.rename_project),
            current = renamed.content.name,
            onRename = { name ->
                viewModel.renameSelected(name)
                renaming = false
            },
            onDismiss = { renaming = false },
        )
    }
    if (confirmingDelete && selecting) {
        val doomed = state.projects.filter { it.id in state.selected }
        val photos = doomed.flatMap { it.content.photos }
        ConfirmDeleteDialog(
            title = doomed.singleOrNull()?.let { stringResource(R.string.delete_named_title, it.content.name) }
                ?: pluralStringResource(R.plurals.delete_projects_title, doomed.size, doomed.size),
            text = deleteLossText(photos),
            onDelete = {
                viewModel.deleteSelected()
                confirmingDelete = false
            },
            onDismiss = { confirmingDelete = false },
        )
    }
}

/**
 * The name box for a new project of the incoming photos, while [HomeViewModel] asks for one: the date and time to
 * start, selected so typing replaces it. Cancel makes nothing; [onCreated] gets the project made.
 */
@Composable
internal fun NewProjectDialog(viewModel: HomeViewModel, onCreated: (Project) -> Unit) {
    val name = viewModel.state.newName ?: return
    RenameDialog(
        title = stringResource(R.string.new_project),
        current = name,
        onRename = { viewModel.createProject(it, onCreated) },
        onDismiss = viewModel::cancelNewName,
        confirmLabel = stringResource(R.string.create),
    )
}

/**
 * The projects, or with none the ways to start, as one grid: below [header] (the art, upright), or on their own
 * (in landscape, beside the art). [padding] keeps them clear of the bars; there is room at the end for **+**.
 */
@Composable
private fun HomeContent(
    state: HomeState,
    gridState: LazyGridState,
    thumbnails: Thumbnails,
    padding: PaddingValues,
    header: (@Composable () -> Unit)?,
    onTile: (Project) -> Unit,
    onLongTile: (Project) -> Unit,
    onTakePhoto: () -> Unit,
    onChoosePhotos: () -> Unit,
    onImportArchive: () -> Unit,
) {
    val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        state = gridState,
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + if (header == null) 16.dp else 0.dp,
            bottom = padding.calculateBottomPadding() + FAB_ROOM,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Edge to edge, past the grid's side margins
        if (header != null) item(key = "art", span = full) { Box(Modifier.bleed(16.dp)) { header() } }
        when {
            state.busy && state.projects.isEmpty() -> item(key = "busy", span = full) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            state.projects.isEmpty() -> item(key = "start", span = full) {
                StartButtons(onTakePhoto, onChoosePhotos, onImportArchive)
            }
            else -> items(state.projects, key = { it.id }) { project ->
                ProjectTile(
                    project,
                    thumbnails,
                    selected = project.id in state.selected,
                    // While selecting, a tap adds or removes; otherwise it opens
                    onClick = { onTile(project) },
                    onLongClick = { onLongTile(project) },
                )
            }
        }
    }
}

/**
 * Jesse Virgil's title art from the 2012 app, the window with its yellow measurements, drawn for SudoTape after a
 * call on the XDA forums for help with art; with the SUDO TAPE logo, also by Jesse, over its black lower band, as on
 * 2012's home screen. Upright, it heads the grid and scrolls away with it. Both are shown as made, only enlarged and
 * smoothed.
 */
@Composable
private fun TitleHeader() {
    Box(Modifier.fillMaxWidth()) {
        Image(
            ImageBitmap.imageResource(R.drawable.title_art),
            contentDescription = null,
            modifier = Modifier.fillMaxWidth(),
            contentScale = ContentScale.FillWidth,
            filterQuality = FilterQuality.High,
        )
        Image(
            ImageBitmap.imageResource(R.drawable.title_logo),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(LOGO_WIDTH).padding(bottom = 8.dp),
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.High,
        )
    }
}

/**
 * The art in landscape: the same upright window, the screen's full height, at the left; 2012's long logo across its
 * black lower band. It stays put while the projects beside it scroll.
 */
@Composable
private fun TitlePane() {
    Box(Modifier.fillMaxHeight().aspectRatio(ART_ASPECT)) {
        Image(
            ImageBitmap.imageResource(R.drawable.title_art),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.High,
        )
        Image(
            ImageBitmap.imageResource(R.drawable.title_banner),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(BANNER_WIDTH).padding(bottom = 24.dp),
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.High,
        )
    }
}

/** With no projects yet: what to do, and the ways to start, in the dark area beside the art. */
@Composable
private fun StartButtons(onTakePhoto: () -> Unit, onChoosePhotos: () -> Unit, onImportArchive: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // White: it sits on black
        Text(stringResource(R.string.no_projects), color = Color.White, textAlign = TextAlign.Center)
        Button(onClick = onTakePhoto) { Text(stringResource(R.string.take_photo)) }
        Button(onClick = onChoosePhotos) { Text(stringResource(R.string.choose_photos)) }
        Button(onClick = onImportArchive) { Text(stringResource(R.string.import_archive)) }
    }
}

/** This, measured [horizontal] wider on each side than its slot, so it reaches past a grid's side margins. */
private fun Modifier.bleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    val extra = (horizontal * 2).roundToPx()
    val placeable = measurable.measure(
        constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra),
    )
    layout(placeable.width - extra, placeable.height) { placeable.place(-extra / 2, 0) }
}

/** The title art's shape, width over height: 2012's upright 480 by 800. */
private const val ART_ASPECT = 480f / 800f

/** How much of the art's width the logo spans: the big upright logo, and the long one in landscape's pane. */
private const val LOGO_WIDTH = 0.75f
private const val BANNER_WIDTH = 0.9f

/** What *Import archive*'s file picker shows: ZIP files, by the names apps give them. */
internal val ARCHIVE_TYPES = arrayOf("application/zip", "application/x-zip-compressed")

/** The room left below the last row, so **+** doesn't cover it. */
private val FAB_ROOM = 96.dp

/** One project in the grid: its first photo's thumbnail, its name and the day it was made. */
@Composable
internal fun ProjectTile(
    project: Project,
    thumbnails: Thumbnails,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    ThumbnailTile(project, project.content.photos.firstOrNull(), thumbnails, selected, onClick, onLongClick) {
        Text(
            project.content.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            DAY.format(Instant.ofEpochMilli(project.content.createdAt).atZone(ZoneId.systemDefault())),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The day a project was made, written the phone's way. */
private val DAY: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
