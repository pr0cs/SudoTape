package net.pixelsystems.sudotape2.ui.home

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.pixelsystems.sudotape2.R
import net.pixelsystems.sudotape2.data.Project
import net.pixelsystems.sudotape2.ui.components.BackIcon

/**
 * A project [archive] another app opened with SudoTape, or shared to it, being imported: "Importing the project…"
 * until [onImported] gets the new project, or why it couldn't be imported (not a SudoTape project's archive, from a
 * newer SudoTape, unreadable), with nothing kept. [onBack] (the arrow, or Back) returns to the app it came from.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(viewModel: HomeViewModel, archive: Uri, onImported: (Project) -> Unit, onBack: () -> Unit) {
    val state = viewModel.state
    // Once only: turning the phone doesn't import it again
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!started) {
            started = true
            viewModel.importArchive(archive, onImported)
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(BackIcon, contentDescription = stringResource(R.string.back)) }
                },
                title = { Text(stringResource(R.string.import_archive)) },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            val failure = state.message
            if (failure != null) {
                Text(stringResource(failure), textAlign = TextAlign.Center)
            } else {
                CircularProgressIndicator()
                Text(stringResource(R.string.importing_archive))
            }
        }
    }
}
