package net.pixelsystems.sudotape2.ui.home

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import net.pixelsystems.sudotape2.R
import net.pixelsystems.sudotape2.data.Project
import net.pixelsystems.sudotape2.ui.components.AddIcon
import net.pixelsystems.sudotape2.ui.components.BackIcon
import net.pixelsystems.sudotape2.ui.components.Thumbnails

/**
 * Where photos shared from another app go: "Add 3 photos to…", the projects as on the home grid, and **New
 * project**, which asks for a name first; a line above the projects says the photos are copied. Tapping a project copies [incoming] into it; [onAdded] then gets the
 * project and the index of the first photo added, and [onCreated] a project made new. Nothing is copied until
 * then: [onBack] (the arrow, or Back) returns to the app that shared them, empty-handed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiveScreen(
    viewModel: HomeViewModel,
    thumbnails: Thumbnails,
    incoming: List<Uri>,
    onAdded: (Project, Int) -> Unit,
    onCreated: (Project) -> Unit,
    onBack: () -> Unit,
) {
    val state = viewModel.state
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.receive(incoming)
        viewModel.refresh()
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(context.getString(it))
            viewModel.messageShown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(BackIcon, contentDescription = stringResource(R.string.back)) }
                },
                title = { Text(pluralStringResource(R.plurals.add_photos_to, incoming.size, incoming.size)) },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { if (!state.busy) viewModel.askNewName() },
                icon = { Icon(AddIcon, contentDescription = null) },
                text = { Text(stringResource(R.string.new_project)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.busy && state.projects.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.projects.isEmpty() -> Text(
                    stringResource(R.string.no_projects_to_add_to),
                    Modifier.align(Alignment.Center).padding(16.dp),
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Above the projects, across the grid: the photos are copied, so their originals are untouched
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            stringResource(R.string.photos_are_copied),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(state.projects, key = { it.id }) { project ->
                        ProjectTile(
                            project,
                            thumbnails,
                            selected = false,
                            onClick = { viewModel.addToProject(project.id, onAdded) },
                            onLongClick = {},
                        )
                    }
                }
            }
            // Copying the photos in can take a moment
            if (state.busy && state.projects.isNotEmpty()) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
        }
    }

    NewProjectDialog(viewModel, onCreated)
}
