package net.pixelsystems.sudotape2.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import kotlinx.serialization.Serializable
import net.pixelsystems.sudotape2.data.DefaultStyle
import net.pixelsystems.sudotape2.data.Dictation
import net.pixelsystems.sudotape2.data.PhotoDecoder
import net.pixelsystems.sudotape2.data.ProjectArchives
import net.pixelsystems.sudotape2.data.ProjectRepository
import net.pixelsystems.sudotape2.data.TakenPhotos
import net.pixelsystems.sudotape2.ui.components.Exporter
import net.pixelsystems.sudotape2.ui.components.Thumbnails
import net.pixelsystems.sudotape2.ui.editor.EditorScreen
import net.pixelsystems.sudotape2.ui.editor.EditorViewModel
import net.pixelsystems.sudotape2.ui.home.HomeScreen
import net.pixelsystems.sudotape2.ui.home.HomeViewModel
import net.pixelsystems.sudotape2.ui.home.ImportScreen
import net.pixelsystems.sudotape2.ui.home.ReceiveScreen
import net.pixelsystems.sudotape2.ui.photos.PhotosScreen
import net.pixelsystems.sudotape2.ui.photos.PhotosViewModel
import net.pixelsystems.sudotape2.ui.settings.SettingsScreen
import net.pixelsystems.sudotape2.ui.settings.SettingsViewModel

/** The home grid of projects. */
@Serializable
data object Home : NavKey

/** Settings. */
@Serializable
data object Settings : NavKey

/** Project [projectId]'s photos, as a grid. */
@Serializable
data class Photos(val projectId: String) : NavKey

/** The editor, on photo [photoIndex] of project [projectId]. */
@Serializable
data class Editor(val projectId: String, val photoIndex: Int) : NavKey

/** A project archive at [uri], opened from another app or shared to SudoTape, being imported; the app starts here. */
@Serializable
data class Import(val uri: String) : NavKey

/** Photos shared from another app, at [uris], waiting for a project; the app starts here when shared to. */
@Serializable
data class Receive(val uris: List<String>) : NavKey

/**
 * The app's screens. The back stack is a list of the keys above, newest last: going to a screen adds its key,
 * Back removes the last. It is saved with the app, so it survives Android stopping the process. Opened by a share
 * of [shared] photos, the app starts on [Receive] instead of Home; given a project [archive], on [Import]. Back from
 * its first screen goes back to the app that shared or opened them ([onFinish]).
 */
@Composable
fun SudoTapeApp(
    repository: ProjectRepository,
    thumbnails: Thumbnails,
    exporter: Exporter,
    defaultStyle: DefaultStyle,
    takenPhotos: TakenPhotos,
    archives: ProjectArchives,
    dictation: Dictation,
    shared: List<Uri>,
    archive: Uri?,
    onFinish: () -> Unit,
) {
    val backStack = rememberNavBackStack(
        when {
            archive != null -> Import(archive.toString())
            shared.isNotEmpty() -> Receive(shared.map { it.toString() })
            else -> Home
        },
    )

    // Photos just added to a project: its grid, and over it the editor when there is one photo to mark up. With
    // several, the grid, to choose from
    fun openAdded(projectId: String, firstAdded: Int, count: Int) {
        backStack.add(Photos(projectId))
        if (count == 1) backStack.add(Editor(projectId, firstAdded))
    }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators = listOf(
            // Each screen keeps its remembered state, and its ViewModel lives while it is on the stack
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<Home> {
                HomeScreen(
                    viewModel { HomeViewModel(repository, takenPhotos, archives) },
                    thumbnails,
                    takenPhotos,
                    // Every project opens on its photos, even a project of one
                    onOpen = { project -> backStack.add(Photos(project.id)) },
                    onCreated = { project -> openAdded(project.id, 0, project.content.photos.size) },
                    onSettings = { backStack.add(Settings) },
                )
            }
            entry<Receive> { key ->
                // Once the photos are in, Receive leaves the stack: the project's screens take its place, and
                // Back from the first of them returns to the app that shared
                fun replaceWith(projectId: String, firstAdded: Int) {
                    backStack.removeAll { it is Receive }
                    openAdded(projectId, firstAdded, key.uris.size)
                }
                ReceiveScreen(
                    viewModel { HomeViewModel(repository, takenPhotos, archives) },
                    thumbnails,
                    incoming = key.uris.map(Uri::parse),
                    onAdded = { project, firstAdded -> replaceWith(project.id, firstAdded) },
                    onCreated = { project -> replaceWith(project.id, 0) },
                    onBack = onFinish,
                )
            }
            entry<Import> { key ->
                // Once imported, the project's grid takes Import's place; Back from it returns to the app it came from
                ImportScreen(
                    viewModel { HomeViewModel(repository, takenPhotos, archives) },
                    archive = Uri.parse(key.uri),
                    onImported = { project ->
                        backStack.removeAll { it is Import }
                        backStack.add(Photos(project.id))
                    },
                    onBack = onFinish,
                )
            }
            entry<Settings> {
                SettingsScreen(
                    viewModel { SettingsViewModel(defaultStyle, takenPhotos, dictation) },
                    onBack = { backStack.removeLastOrNull() },
                )
            }
            entry<Photos> { key ->
                PhotosScreen(
                    viewModel { PhotosViewModel(repository, exporter, takenPhotos, key.projectId) },
                    thumbnails,
                    takenPhotos,
                    onOpenPhoto = { index -> backStack.add(Editor(key.projectId, index)) },
                    onBack = { backStack.removeLastOrNull() },
                )
            }
            entry<Editor> { key ->
                EditorScreen(
                    viewModel {
                        EditorViewModel(
                            PhotoDecoder()::decode, repository, exporter::export, defaultStyle, dictation,
                            key.projectId, key.photoIndex,
                        )
                    },
                    onBack = { backStack.removeLastOrNull() },
                )
            }
        },
    )
}
