package net.pixelsystems.sudotape2.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import net.pixelsystems.sudotape2.R
import net.pixelsystems.sudotape2.ui.components.BackIcon
import net.pixelsystems.sudotape2.ui.components.Exporter

/**
 * Settings: resetting the marker style new markers are drawn in, which the user sets from a marker's star (enabled
 * only while a default is set); whether photos taken in SudoTape are kept in the gallery too; and Dictation Mode,
 * which asks for the microphone as it is turned on, and stays off if refused.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val state = viewModel.state
    val snackbar = remember { SnackbarHostState() }
    val resetMessage = stringResource(R.string.marker_style_reset)
    LaunchedEffect(state.resets) {
        if (state.resets > 0) snackbar.showSnackbar(resetMessage)
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val needsMicrophone = stringResource(R.string.dictation_needs_microphone)
    val askForMicrophone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.setDictateNewValues(true) else scope.launch { snackbar.showSnackbar(needsMicrophone) }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(BackIcon, contentDescription = stringResource(R.string.back)) }
                },
                title = { Text(stringResource(R.string.settings)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            val enabled = state.hasDefaultStyle
            ListItem(
                headlineContent = { Text(stringResource(R.string.reset_marker_style)) },
                supportingContent = {
                    Text(
                        stringResource(
                            if (enabled) R.string.reset_marker_style_detail else R.string.marker_style_is_built_in,
                        ),
                    )
                },
                modifier = Modifier.clickable(enabled = enabled, onClick = viewModel::resetMarkerStyle),
            )
            // The whole row flips the switch, as Android's own settings do
            ListItem(
                headlineContent = { Text(stringResource(R.string.save_taken_to_gallery)) },
                supportingContent = {
                    Text(
                        stringResource(
                            if (state.saveTakenToGallery) R.string.taken_kept_in_gallery else R.string.taken_kept_here,
                        ),
                    )
                },
                trailingContent = { Switch(checked = state.saveTakenToGallery, onCheckedChange = null) },
                modifier = Modifier.toggleable(
                    value = state.saveTakenToGallery,
                    role = Role.Switch,
                    onValueChange = viewModel::setSaveTakenToGallery,
                ),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.dictate_new_values)) },
                supportingContent = {
                    Text(stringResource(if (state.dictateNewValues) R.string.dictation_on else R.string.dictation_off))
                },
                trailingContent = { Switch(checked = state.dictateNewValues, onCheckedChange = null) },
                modifier = Modifier.toggleable(
                    value = state.dictateNewValues,
                    role = Role.Switch,
                    onValueChange = { on ->
                        val hasMicrophone = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        // Turning it off, or on with the microphone already allowed, needs no question
                        if (!on || hasMicrophone) viewModel.setDictateNewValues(on)
                        else askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
                    },
                ),
            )
            // For information only, not a setting: each Share leaves a copy too, which would otherwise go unexplained
            ListItem(
                headlineContent = { Text(stringResource(R.string.exports_folder)) },
                supportingContent = { Text(stringResource(R.string.exports_folder_detail, Exporter.FOLDER)) },
            )
        }
    }
}
