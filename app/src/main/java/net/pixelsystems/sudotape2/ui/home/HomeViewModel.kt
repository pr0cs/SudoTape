package net.pixelsystems.sudotape2.ui.home

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import net.pixelsystems.sudotape2.R
import net.pixelsystems.sudotape2.data.Project
import net.pixelsystems.sudotape2.data.ProjectArchives
import net.pixelsystems.sudotape2.data.ArchiveTooBigException
import net.pixelsystems.sudotape2.data.ProjectFileException
import net.pixelsystems.sudotape2.data.ProjectRepository
import net.pixelsystems.sudotape2.data.TakenPhotos

/** What the home screen shows. */
data class HomeState(
    /** Every project, newest first. */
    val projects: List<Project> = emptyList(),
    /** The projects haven't been read yet, or a new one is being made; there is nothing to show yet. */
    val busy: Boolean = true,
    /** The ids of the projects selected by long-press; empty when not selecting. */
    val selected: Set<String> = emptySet(),
    /** Something to tell the user once; the screen then calls [HomeViewModel.messageShown]. */
    @param:StringRes val message: Int? = null,
    /** Photos on their way into a project: picked with **+**, or shared from another app; empty when there are none. */
    val incoming: List<Uri> = emptyList(),
    /** The name a new project of [incoming] starts with in the name box, while it is asked for; else null. */
    val newName: String? = null,
    /** Where the camera wrote [incoming]'s one photo, when it was just taken with *Take photo*; else null. */
    val taken: Uri? = null,
    /** The selected projects' archives are being made to share; Share waits until they are. */
    val sharing: Boolean = false,
    /** Archives made to share, for the screen to hand to the share sheet; then [HomeViewModel.shareShown]. */
    val toShare: List<Uri> = emptyList(),
    /** A project archive is being imported. */
    val importing: Boolean = false,
)

/** The home screen's logic: the list of projects, making a new one, and acting on the selected ones. */
class HomeViewModel(
    private val repository: ProjectRepository,
    private val takenPhotos: TakenPhotos,
    private val archives: ProjectArchives,
) : ViewModel() {

    var state by mutableStateOf(HomeState())
        private set

    /** Reads the projects again; the screen asks each time it is shown, so it sees what the editor saved. */
    fun refresh() {
        viewModelScope.launch { showProjects() }
    }

    /** Photos [uris] were shared from another app; they wait while the user picks a project for them. */
    fun receive(uris: List<Uri>) {
        state = state.copy(incoming = uris)
    }

    /** Photos [uris] were picked with **+** for a new project; the name box opens. */
    fun photosPicked(uris: List<Uri>) {
        state = state.copy(incoming = uris)
        askNewName()
    }

    /** A photo was just taken with *Take photo*, at [target], for a new project; the name box opens. */
    fun photoTaken(target: Uri) {
        state = state.copy(incoming = listOf(target), taken = target)
        askNewName()
    }

    /** *Take photo* couldn't open the camera. */
    fun cameraFailed() {
        state = state.copy(message = R.string.camera_failed)
    }

    /** Opens the name box for a new project of the incoming photos, offering the date and time as its name. */
    fun askNewName() {
        state = state.copy(newName = DATE_NAME.format(Instant.now().atZone(ZoneId.systemDefault())))
    }

    /**
     * The name box was cancelled: no project is made, and no photo is copied. A photo just taken goes: a private one
     * is lost, as the user chose; one saved to the gallery stays there.
     */
    fun cancelNewName() {
        val taken = state.taken
        state = state.copy(newName = null, taken = null)
        if (taken != null) viewModelScope.launch { takenPhotos.release(taken) }
    }

    /**
     * Makes a project called [name] holding copies of the incoming photos, then hands it to [onCreated] so the
     * screen can open it.
     */
    fun createProject(name: String, onCreated: (Project) -> Unit) {
        val uris = state.incoming
        val taken = state.taken
        if (uris.isEmpty()) return
        state = state.copy(busy = true, newName = null)
        viewModelScope.launch {
            try {
                val onlyHere = taken != null && takenPhotos.keepsOnlyHere()
                val project = repository.create(name.trim(), System.currentTimeMillis(), uris, onlyHere)
                if (taken != null) takenPhotos.release(taken)
                onCreated(project)
                state = state.copy(incoming = emptyList(), taken = null)
            } catch (e: IOException) {
                state = state.copy(message = R.string.photo_unreadable)
            }
            state = state.copy(busy = false)
        }
    }

    /**
     * Copies the incoming photos into project [id], after its own, then hands [onAdded] the project and the index
     * of the first photo added, so the screen can open it.
     */
    fun addToProject(id: String, onAdded: (Project, Int) -> Unit) {
        val uris = state.incoming
        if (uris.isEmpty() || state.busy) return
        state = state.copy(busy = true)
        viewModelScope.launch {
            try {
                val project = repository.addPhotos(id, uris)
                onAdded(project, project.content.photos.size - uris.size)
                state = state.copy(incoming = emptyList())
            } catch (e: IOException) {
                state = state.copy(message = R.string.photo_unreadable)
            }
            state = state.copy(busy = false)
        }
    }

    /** Selects project [id], or unselects it if it was. */
    fun toggleSelected(id: String) {
        val selected = state.selected
        state = state.copy(selected = if (id in selected) selected - id else selected + id)
    }

    /** Stops selecting. */
    fun clearSelection() {
        state = state.copy(selected = emptySet())
    }

    /** Deletes the selected projects, with their photos. */
    fun deleteSelected() {
        val ids = state.selected
        state = state.copy(selected = emptySet())
        viewModelScope.launch {
            try {
                repository.delete(ids)
            } catch (e: IOException) {
                state = state.copy(message = R.string.delete_failed)
            }
            showProjects()
        }
    }

    /**
     * Makes a ZIP archive of each selected project, in the grid's order, and hands them to the screen to share as
     * one ([ProjectArchives]). The selection stays.
     */
    fun shareSelected() {
        val chosen = state.projects.filter { it.id in state.selected }
        if (chosen.isEmpty() || state.sharing) return
        state = state.copy(sharing = true)
        viewModelScope.launch {
            state = try {
                state.copy(sharing = false, toShare = archives.forSharing(chosen))
            } catch (e: IOException) {
                state.copy(sharing = false, message = R.string.archive_failed)
            }
        }
    }

    /**
     * Imports the project archive at [uri] as a new project ([ProjectArchives.import]), then hands it to
     * [onImported] so the screen can open it. One at a time. If it can't be imported, [HomeState.message] says why:
     * not a SudoTape project's archive, from a newer SudoTape, too big, or unreadable.
     */
    fun importArchive(uri: Uri, onImported: (Project) -> Unit) {
        if (state.importing) return
        state = state.copy(importing = true)
        viewModelScope.launch {
            state = try {
                onImported(archives.import(uri))
                state.copy(importing = false)
            } catch (e: ProjectFileException) {
                state.copy(importing = false, message = if (e.fromNewerApp) R.string.archive_from_newer else R.string.not_an_archive)
            } catch (e: ArchiveTooBigException) {
                state.copy(importing = false, message = R.string.archive_too_big)
            } catch (e: IOException) {
                state.copy(importing = false, message = R.string.archive_unreadable)
            }
        }
    }

    /** The screen has handed [HomeState.toShare] to the share sheet. */
    fun shareShown() {
        state = state.copy(toShare = emptyList())
    }

    /** Renames the one selected project to [name]. */
    fun renameSelected(name: String) {
        val id = state.selected.singleOrNull() ?: return
        state = state.copy(selected = emptySet())
        viewModelScope.launch {
            try {
                repository.rename(id, name.trim())
            } catch (e: IOException) {
                state = state.copy(message = R.string.save_failed)
            }
            showProjects()
        }
    }

    /** The screen has shown [HomeState.message]. */
    fun messageShown() {
        state = state.copy(message = null)
    }

    /** Reads the projects and shows them, keeping selected only those that are still there. */
    private suspend fun showProjects() {
        val projects = repository.list()
        val ids = projects.map { it.id }.toSet()
        state = state.copy(projects = projects, busy = false, selected = state.selected intersect ids)
    }

    private companion object {
        /** The name a new project starts with: the date and time, which the user can replace. */
        val DATE_NAME: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm")
    }
}
