package net.pixelsystems.sudotape2.ui.photos

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.launch
import net.pixelsystems.sudotape2.R
import net.pixelsystems.sudotape2.data.Project
import net.pixelsystems.sudotape2.data.ProjectRepository
import net.pixelsystems.sudotape2.data.TakenPhotos
import net.pixelsystems.sudotape2.data.toMarker
import net.pixelsystems.sudotape2.ui.components.ExportFor
import net.pixelsystems.sudotape2.ui.components.Exporter

/** What a project's photo grid shows. */
data class PhotosState(
    /** The project, or null until it is read (or if it can't be). */
    val project: Project? = null,
    /** The project is being read, or photos are being added. */
    val busy: Boolean = true,
    /** The project couldn't be read at all; there is nothing to show. */
    val unreadable: Boolean = false,
    /** The file names of the photos selected by long-press; empty when not selecting. */
    val selected: Set<String> = emptySet(),
    /** The project's last photos were deleted, so the project went with them; the screen leaves. */
    val gone: Boolean = false,
    /** Something to tell the user once; the screen then calls [PhotosViewModel.messageShown]. */
    @param:StringRes val message: Int? = null,
    /** What the export of the selected photos under way is for, or null when there is none. */
    val exporting: ExportFor? = null,
    /** How far that export has got, from 0 to 1. */
    val exportProgress: Float = 0f,
    /** How many photos the last Export saved, to say so once; then [PhotosViewModel.messageShown]. */
    val savedCount: Int? = null,
    /** Exports made to share, for the screen to hand to the share sheet; then [PhotosViewModel.shareShown]. */
    val toShare: List<Uri> = emptyList(),
)

/**
 * The logic of project [projectId]'s photo grid: its photos, adding more, renaming the project, and acting on the
 * selected photos.
 */
class PhotosViewModel(
    private val repository: ProjectRepository,
    private val exporter: Exporter,
    private val takenPhotos: TakenPhotos,
    private val projectId: String,
) : ViewModel() {

    var state by mutableStateOf(PhotosState())
        private set

    /** Reads the project again; the screen asks each time it is shown, so it sees what the editor saved. */
    fun refresh() {
        viewModelScope.launch {
            state = try {
                shown(repository.load(projectId)).copy(busy = false)
            } catch (e: IOException) {
                state.copy(busy = false, unreadable = true)
            }
        }
    }

    /**
     * Copies the photos at [uris] into the project, after the ones it has. Just one is opened straight away:
     * [onOneAdded] gets its index, as everywhere a single photo comes in.
     */
    fun addPhotos(uris: List<Uri>, onOneAdded: (Int) -> Unit) {
        state = state.copy(busy = true)
        viewModelScope.launch {
            state = try {
                val project = repository.addPhotos(projectId, uris)
                if (uris.size == 1) onOneAdded(project.content.photos.lastIndex)
                state.copy(project = project, busy = false)
            } catch (e: IOException) {
                state.copy(busy = false, message = R.string.photo_unreadable)
            }
        }
    }

    /**
     * Copies the photo just taken with *Take photo*, at [target], into the project, after the ones it has, then
     * hands [onAdded] its index so the screen can open it.
     */
    fun addTaken(target: Uri, onAdded: (Int) -> Unit) {
        state = state.copy(busy = true)
        viewModelScope.launch {
            state = try {
                val project = repository.addPhotos(projectId, listOf(target), takenPhotos.keepsOnlyHere())
                takenPhotos.release(target)
                onAdded(project.content.photos.lastIndex)
                state.copy(project = project, busy = false)
            } catch (e: IOException) {
                state.copy(busy = false, message = R.string.photo_unreadable)
            }
        }
    }

    /** *Take photo* couldn't open the camera. */
    fun cameraFailed() {
        state = state.copy(message = R.string.camera_failed)
    }

    /** Renames the project to [name]. */
    fun rename(name: String) {
        viewModelScope.launch {
            state = try {
                state.copy(project = repository.rename(projectId, name.trim()))
            } catch (e: IOException) {
                state.copy(message = R.string.save_failed)
            }
        }
    }

    /** Selects photo [file], or unselects it if it was. */
    fun toggleSelected(file: String) {
        val selected = state.selected
        state = state.copy(selected = if (file in selected) selected - file else selected + file)
    }

    /** Stops selecting. */
    fun clearSelection() {
        state = state.copy(selected = emptySet())
    }

    /** Deletes the selected photos; if they were the project's last, the project goes too and [PhotosState.gone] is set. */
    fun deleteSelected() {
        val files = state.selected
        state = state.copy(selected = emptySet())
        viewModelScope.launch {
            state = try {
                val left = repository.deletePhotos(projectId, files)
                if (left == null) state.copy(gone = true) else shown(left)
            } catch (e: IOException) {
                state.copy(message = R.string.delete_failed)
            }
        }
    }

    /** Names the one selected photo [name]. */
    fun renameSelected(name: String) {
        val file = state.selected.singleOrNull() ?: return
        state = state.copy(selected = emptySet())
        viewModelScope.launch {
            state = try {
                shown(repository.renamePhoto(projectId, file, name.trim()))
            } catch (e: IOException) {
                state.copy(message = R.string.save_failed)
            }
        }
    }

    /**
     * Exports the selected photos with their markers, in the grid's order, one at a time ([Exporter]), each named
     * by [names] (one per photo of the project, by index); [purpose] [ExportFor.SHARE] then hands them all to the
     * screen to share as one. The selection stays, so the same photos can be shared after an export. If one
     * fails, the rest are not made; those already made stay in the gallery.
     */
    fun exportSelected(purpose: ExportFor, names: List<String>) {
        val project = state.project ?: return
        if (state.exporting != null) return
        val chosen = project.content.photos.withIndex().filter { (_, photo) -> photo.file in state.selected }
        if (chosen.isEmpty()) return
        state = state.copy(exporting = purpose, exportProgress = 0f)
        viewModelScope.launch {
            val made = mutableListOf<Uri>()
            state = try {
                for ((index, photo) in chosen) {
                    val markers = photo.markers.mapIndexed { id, marker -> marker.toMarker(id = id + 1) }
                    made += exporter.export(project, photo, markers, names[index])
                    state = state.copy(exportProgress = made.size.toFloat() / chosen.size)
                }
                if (purpose == ExportFor.SHARE) {
                    state.copy(exporting = null, toShare = made)
                } else {
                    state.copy(exporting = null, savedCount = made.size)
                }
            } catch (e: IOException) {
                state.copy(exporting = null, message = R.string.export_failed)
            }
        }
    }

    /** The screen has handed [PhotosState.toShare] to the share sheet. */
    fun shareShown() {
        state = state.copy(toShare = emptyList())
    }

    /** The screen has shown [PhotosState.message] or [PhotosState.savedCount]. */
    fun messageShown() {
        state = state.copy(message = null, savedCount = null)
    }

    /** The state showing [project], keeping selected only the photos that are still in it. */
    private fun shown(project: Project): PhotosState {
        val files = project.content.photos.map { it.file }.toSet()
        return state.copy(project = project, selected = state.selected intersect files)
    }
}
