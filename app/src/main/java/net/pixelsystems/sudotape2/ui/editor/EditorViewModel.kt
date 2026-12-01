package net.pixelsystems.sudotape2.ui.editor

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.pixelsystems.sudotape2.data.DefaultStyle
import net.pixelsystems.sudotape2.data.Dictation
import net.pixelsystems.sudotape2.data.HandleHit
import net.pixelsystems.sudotape2.data.Marker
import net.pixelsystems.sudotape2.data.MarkerDefaults
import net.pixelsystems.sudotape2.data.MarkerPart
import net.pixelsystems.sudotape2.data.MarkerStyle
import net.pixelsystems.sudotape2.data.Photo
import net.pixelsystems.sudotape2.data.PhotoDecoder
import net.pixelsystems.sudotape2.data.Project
import net.pixelsystems.sudotape2.data.ProjectRepository
import net.pixelsystems.sudotape2.data.StoredPhoto
import net.pixelsystems.sudotape2.data.handleAt
import net.pixelsystems.sudotape2.data.handlePosition
import net.pixelsystems.sudotape2.data.length
import net.pixelsystems.sudotape2.data.markerUnit
import net.pixelsystems.sudotape2.data.toMarker
import net.pixelsystems.sudotape2.data.toStored
import net.pixelsystems.sudotape2.ui.components.ExportFor
import net.pixelsystems.sudotape2.ui.components.Exporter

/** What the editor shows. Markers are in photo pixels; [transform] puts them and the photo on screen. */
data class EditorState(
    /** The open project as last saved or renamed. The open photo's markers live in [markers] while editing. */
    val project: Project? = null,
    val photo: Photo? = null,
    val transform: ViewTransform = ViewTransform(1f, Offset.Zero),
    val markers: List<Marker> = emptyList(),
    /** The marker being drawn, until the finger lifts. */
    val draft: Marker? = null,
    /** Every marker shows its handles, and they can be dragged; off is a clean preview. */
    val handlesShown: Boolean = true,
    /** There is a change to the markers to undo, or an undone one to redo. */
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    /** The id of the marker the settings sheet is open on, or null while the sheet is closed. */
    val editing: Int? = null,
    /** The group of settings the sheet shows. */
    val sheetGroup: SheetGroup = SheetGroup.VALUE,
    /** The end of the open marker whose cap picker is open, its handle filled on the photo; else null. */
    val pickingEnd: MarkerPart? = null,
    /** The project is being loaded and its photo decoded; there is nothing to show yet. */
    val opening: Boolean = false,
    /** The project or its photo couldn't be read. */
    val photoFailed: Boolean = false,
    /** The last save failed; the screen says so once, then calls [EditorViewModel.saveFailureShown]. */
    val saveFailed: Boolean = false,
    /** How many times a marker's style has been made the default; each one, the screen says so, offering Undo. */
    val defaultsMade: Int = 0,
    /** What the export under way is for, or null when there is none; Export and Share wait until it is done. */
    val exporting: ExportFor? = null,
    /** An export made to share, for the screen to hand to the share sheet; then [EditorViewModel.shareShown]. */
    val toShare: Uri? = null,
    /** How many exports have finished; each one, the screen says so. */
    val exportsDone: Int = 0,
    /** The last export failed; the screen says so once, then calls [EditorViewModel.exportFailureShown]. */
    val exportFailed: Boolean = false,
    /** Dictation Mode: the id of the new marker whose value is being listened for, or null while not listening. */
    val listeningFor: Int? = null,
    /** How many times listening heard nothing; each one, the screen says so. */
    val notHeard: Int = 0,
)

/** The marker sheet's groups of settings, shown one at a time so the sheet stays short. */
enum class SheetGroup { VALUE, COLOUR, WIDTH, LINE, ENDS, LABEL }

/**
 * How far a touch reaches, in screen pixels; set by the screen from its density. With the screen's shorter side in
 * dp, [screenShortSideDp], the same whichever way up the phone is, which new markers' units are measured against.
 */
data class TouchSizes(val handleReach: Float, val minDrawLength: Float, val screenShortSideDp: Float)

/**
 * The editor's logic. The screen reports touches in screen pixels; this turns them into photo pixels and
 * changes the markers. It edits one photo of a project and saves the project when told to. Reading the photo and
 * exporting it are passed in as functions, so unit tests can stand in for them without Android.
 */
class EditorViewModel(
    /** Reads a photo's file: [PhotoDecoder.decode]. */
    private val decode: (File) -> Photo,
    private val repository: ProjectRepository,
    /** Exports a photo with markers as an image named the last argument, giving its address: [Exporter.export]. */
    private val exportImage: suspend (Project, StoredPhoto, List<Marker>, String) -> Uri,
    private val defaultStyle: DefaultStyle,
    dictation: Dictation,
    projectId: String,
    /** Which of the project's photos is open. */
    val photoIndex: Int,
) : ViewModel() {

    var state by mutableStateOf(EditorState(opening = true))
        private set

    /** What the current one-finger drag is doing, if one is under way. */
    private sealed interface Stroke {
        data object Drawing : Stroke
        data class Moving(val original: Marker, val part: MarkerPart, val grabbedAt: Offset) : Stroke
    }

    private var stroke: Stroke? = null

    /** The markers' changes since the photo was opened; it lives as long as this ViewModel, so leaving clears it. */
    private val history = UndoHistory<List<Marker>>()

    /**
     * The markers as they were when the sheet's current Undo step began, or null while the sheet is closed. A
     * visit to the sheet is one step; anything else done meanwhile (a drag, Undo) ends it first: [commitSheet].
     * Compose state, so the sheet's field sees [revertValue] change.
     */
    private var sheetStart: List<Marker>? by mutableStateOf(null)

    /** What a value left blank goes back to when the sheet's step ends: the value the step began with. */
    val revertValue: String
        get() = sheetStart?.find { it.id == state.editing }?.value ?: MarkerDefaults.VALUE

    /** Never reused, not even after an Undo, so a Redo brings a marker back with its own id. */
    private var nextId = 1
    private var viewSize = Size.Zero
    private var touch = TouchSizes(0f, 0f, 400f)

    /** The scale at which the photo fits the view; zoom limits are relative to it (new markers' units are not). */
    private var fitScale = 1f

    /** The default style the user set, or null while new markers use the built-in one. Compose state. */
    private var storedDefault: MarkerStyle? by mutableStateOf(null)

    /** The default before the last "make default", for its Undo. */
    private var previousDefault: MarkerStyle? = null

    /** The style new markers are drawn in: the user's default, or the built-in one. */
    val newMarkerStyle: MarkerStyle get() = storedDefault ?: MarkerStyle()

    /** Dictation Mode is on: each new marker kept is listened for ([EditorState.listeningFor]). */
    private var dictating = false

    init {
        open(projectId)
        viewModelScope.launch { defaultStyle.stored.collect { storedDefault = it } }
        viewModelScope.launch { dictation.on.collect { dictating = it } }
    }

    /** Names the open photo [name] and saves the project. */
    fun renamePhoto(name: String) {
        val project = state.project ?: return
        val photos = project.content.photos.toMutableList()
        photos[photoIndex] = photos[photoIndex].copy(name = name.trim())
        state = state.copy(project = project.copy(content = project.content.copy(photos = photos)))
        save()
    }

    /**
     * Saves the open photo, its name and its markers as they are now, into the project as saved, leaving its other
     * photos as they are there ([ProjectRepository.savePhoto]); the save finishes even if the editor closes.
     */
    fun save() {
        val project = projectAsEdited() ?: return
        state = state.copy(project = project)
        viewModelScope.launch {
            try {
                repository.savePhoto(project.id, project.content.photos[photoIndex])
            } catch (e: IOException) {
                state = state.copy(saveFailed = true)
            }
        }
    }

    /**
     * Exports the open photo with its markers as they are now, saved or not, as an image named [name] in the
     * gallery ([Exporter]); [purpose] [ExportFor.SHARE] then hands it to the screen to share. One at a time: a
     * second tap while one is under way does nothing.
     */
    fun export(name: String, purpose: ExportFor) {
        val project = state.project ?: return
        val photo = project.content.photos.getOrNull(photoIndex) ?: return
        if (state.photo == null || state.exporting != null) return
        val markers = state.markers
        state = state.copy(exporting = purpose)
        viewModelScope.launch {
            state = try {
                val uri = exportImage(project, photo, markers, name)
                if (purpose == ExportFor.SHARE) {
                    state.copy(exporting = null, toShare = uri)
                } else {
                    state.copy(exporting = null, exportsDone = state.exportsDone + 1)
                }
            } catch (e: IOException) {
                state.copy(exporting = null, exportFailed = true)
            }
        }
    }

    /** The screen has handed the export to the share sheet. */
    fun shareShown() {
        state = state.copy(toShare = null)
    }

    /** The screen has told the user that an export failed. */
    fun exportFailureShown() {
        state = state.copy(exportFailed = false)
    }

    /** The screen has told the user that a save failed. */
    fun saveFailureShown() {
        state = state.copy(saveFailed = false)
    }

    /** Loads project [projectId] and decodes its photo at [photoIndex] off the main thread, fitted, with its markers. */
    private fun open(projectId: String) {
        viewModelScope.launch {
            val opened = try {
                val project = repository.load(projectId)
                val stored = project.content.photos.getOrNull(photoIndex)
                    ?: throw IOException("Project $projectId has no photo $photoIndex.")
                val photo = withContext(Dispatchers.IO) { decode(repository.photoFile(project, stored)) }
                val markers = stored.markers.mapIndexed { index, marker -> marker.toMarker(id = index + 1) }
                EditorState(project = project, photo = photo, transform = fitted(photo), markers = markers)
            } catch (e: IOException) {
                EditorState(photoFailed = true)
            }
            nextId = opened.markers.size + 1
            state = opened
        }
    }

    /** The open project with the open photo's markers as they are now, or null if no photo is open. */
    private fun projectAsEdited(): Project? {
        val project = state.project ?: return null
        if (state.photo == null) return null
        val photos = project.content.photos.toMutableList()
        photos[photoIndex] = photos[photoIndex].copy(markers = state.markers.map { it.toStored() })
        return project.copy(content = project.content.copy(photos = photos))
    }

    /** The editor's view is [size] screen pixels; a new size fits the photo again. */
    fun onViewChanged(size: Size, touchSizes: TouchSizes) {
        touch = touchSizes
        if (size == viewSize) return
        viewSize = size
        state.photo?.let { state = state.copy(transform = fitted(it)) }
    }

    /** Two fingers moved: zoom by [zoom] about [centroid] and move by [pan], in screen pixels. */
    fun pinch(centroid: Offset, pan: Offset, zoom: Float) {
        if (state.photo == null) return
        stopListening()
        val pinched = state.transform.pinched(centroid, pan, zoom, fitScale * MIN_ZOOM, fitScale * MAX_ZOOM)
        // The photo can't be pushed out of sight. Not while the sheet is open: the slide into view may have
        // taken the photo past the limit, and a pinch shouldn't snap it back; closing the sheet eases it back
        val transform = if (state.editing == null) pinched.keptOver(contentBounds(), viewSize) else pinched
        state = state.copy(transform = transform)
    }

    /** Where the view eases back to if it is past the limit pinches keep to (after the sheet closes); else null. */
    fun keptTarget(): ViewTransform? {
        if (state.photo == null) return null
        return state.transform.keptOver(contentBounds(), viewSize).takeIf { it != state.transform }
    }

    /**
     * What the view is kept over, in photo pixels: the photo, and any marker reaching past it, so a marker
     * drawn off the photo (allowed, by design) can always be scrolled to.
     */
    private fun contentBounds(): Rect {
        val size = state.photo?.size?.toSize() ?: Size.Zero
        val points = state.markers.flatMap { listOf(it.start, it.end) }
        return Rect(
            left = minOf(0f, points.minOfOrNull { it.x } ?: 0f),
            top = minOf(0f, points.minOfOrNull { it.y } ?: 0f),
            right = maxOf(size.width, points.maxOfOrNull { it.x } ?: 0f),
            bottom = maxOf(size.height, points.maxOfOrNull { it.y } ?: 0f),
        )
    }

    /** Moves the photo by [delta] screen pixels, at the same zoom. */
    fun panBy(delta: Offset) {
        if (state.photo == null) return
        state = state.copy(transform = state.transform.pannedBy(delta))
    }

    /** Shows the photo through [transform]: one step of an animated move. */
    fun setTransform(transform: ViewTransform) {
        if (state.photo == null) return
        state = state.copy(transform = transform)
    }

    /**
     * The whole photo, fitted, if too little of it is in view to tell where you are; else null. Deleting the
     * marker the view was slid or zoomed to can leave it looking at nothing.
     */
    fun refitTarget(): ViewTransform? {
        val photo = state.photo ?: return null
        if (!state.transform.showsLittleOf(photo.size.toSize(), viewSize)) return null
        return fitted(photo)
    }

    /** Where the middle of the marker the sheet is open on is, in screen pixels; null while the sheet is closed. */
    fun editingMiddleOnScreen(): Offset? {
        val marker = state.markers.find { it.id == state.editing } ?: return null
        return state.transform.toScreen(marker.handlePosition(MarkerPart.MIDDLE))
    }

    /** Shows or hides every marker's handles. */
    fun toggleHandles() {
        state = state.copy(handlesShown = !state.handlesShown)
    }

    /**
     * A tap at [screen]: on a middle handle it opens the sheet on that marker; on an end handle it does nothing.
     * On empty photo it closes the sheet if it is open, or else toggles the handles.
     */
    fun tap(screen: Offset) {
        stopListening()
        val hit = handleAt(screen)
        when {
            hit?.part == MarkerPart.MIDDLE -> openSheet(hit.marker.id)
            hit != null -> Unit
            state.editing != null -> closeSheet()
            else -> toggleHandles()
        }
    }

    /**
     * Opens the sheet on marker [id], on its Value group; if it was open on another marker, that visit is one Undo
     * step, and the sheet keeps the group it was showing, so several markers can be recoloured in a row.
     */
    private fun openSheet(id: Int) {
        val group = if (state.editing == null) SheetGroup.VALUE else state.sheetGroup
        commitSheet()
        sheetStart = state.markers
        state = state.copy(editing = id, sheetGroup = group, pickingEnd = null)
        showHistory()
    }

    /**
     * New markers will look like the one the sheet is open on: its whole style, not its value. Only this changes the
     * default; the screen offers Undo.
     */
    fun makeDefault() {
        val marker = state.markers.find { it.id == state.editing } ?: return
        previousDefault = storedDefault
        storedDefault = marker.style
        viewModelScope.launch { defaultStyle.set(marker.style) }
        state = state.copy(defaultsMade = state.defaultsMade + 1)
    }

    /** Puts back the default the last [makeDefault] replaced: the user's previous one, or the built-in style. */
    fun undoMakeDefault() {
        val previous = previousDefault
        storedDefault = previous
        viewModelScope.launch { if (previous == null) defaultStyle.reset() else defaultStyle.set(previous) }
    }

    /** The cap picker for end [part] of the open marker opened, or (null) closed. */
    fun pickEnd(part: MarkerPart?) {
        state = state.copy(pickingEnd = part)
    }

    /** The sheet now shows [group]. */
    fun showGroup(group: SheetGroup) {
        state = state.copy(sheetGroup = group)
    }

    /** Closes the sheet; what changed while it was open is one Undo step. */
    fun closeSheet() {
        commitSheet()
        sheetStart = null
        state = state.copy(editing = null, pickingEnd = null)
        showHistory()
    }

    /** The sheet's value field now reads [value]; the label follows as it is typed. */
    fun setValue(value: String) {
        val marker = state.markers.find { it.id == state.editing } ?: return
        replace(marker.copy(value = value))
        showHistory()
    }

    /** The marker the sheet is open on now looks like [style]. */
    fun setStyle(style: MarkerStyle) {
        val marker = state.markers.find { it.id == state.editing } ?: return
        replace(marker.copy(style = style))
        showHistory()
    }

    /** Deletes the marker the sheet is open on, with no confirmation (Undo brings it back), and closes the sheet. */
    fun deleteMarker() {
        val id = state.editing ?: return
        state = state.copy(markers = state.markers.filterNot { it.id == id })
        closeSheet()
    }

    /**
     * Ends the sheet's Undo step so far, and starts the next from here. A value left blank goes back to the value
     * the step began with, so clearing the field works as a cancel; then, if anything changed, it is one step.
     */
    private fun commitSheet() {
        val start = sheetStart ?: return
        val marker = state.markers.find { it.id == state.editing }
        if (marker != null && marker.value.isBlank()) replace(marker.copy(value = revertValue))
        if (state.markers != start) history.record(start)
        sheetStart = state.markers
    }

    /**
     * One finger started dragging from [screen]: on a showing handle it moves that end, or the whole marker
     * from the middle; anywhere else it draws a new marker.
     */
    fun startStroke(screen: Offset) {
        val photo = state.photo ?: return
        stopListening()
        // The sheet's changes so far come before this stroke on the Undo stack
        commitSheet()
        val point = toPhoto(screen)
        val hit = handleAt(screen)
        if (hit != null) {
            stroke = Stroke.Moving(hit.marker, hit.part, point)
        } else {
            stroke = Stroke.Drawing
            val unit = markerUnit(photo.size.toSize(), touch.screenShortSideDp)
            state = state.copy(draft = Marker(id = 0, start = point, end = point, unit = unit, style = newMarkerStyle))
        }
    }

    /** The dragging finger is now at [screen]. */
    fun moveStroke(screen: Offset) {
        val point = toPhoto(screen)
        when (val current = stroke) {
            Stroke.Drawing -> state = state.copy(draft = state.draft?.copy(end = point))
            is Stroke.Moving -> {
                val delta = point - current.grabbedAt
                val original = current.original
                replace(
                    when (current.part) {
                        MarkerPart.START -> original.copy(start = original.start + delta)
                        MarkerPart.END -> original.copy(end = original.end + delta)
                        MarkerPart.MIDDLE -> original.movedBy(delta)
                    }
                )
            }
            null -> Unit
        }
    }

    /**
     * The finger lifted: a drawn line long enough on screen becomes a marker; a move stays as it is. Each is one
     * Undo step. A line too short (dragged back to its start, say) is dropped and leaves no step behind, nor does
     * a move that ends where it began. A marker drawn or moved closes the sheet, so the sheet never goes on
     * editing a marker the user has moved on from. With Dictation Mode on, a new marker kept is listened for.
     */
    fun endStroke() {
        var changed = false
        when (val current = stroke) {
            Stroke.Drawing -> {
                val draft = state.draft
                state = if (draft != null && draft.length * state.transform.scale >= touch.minDrawLength) {
                    history.record(state.markers)
                    changed = true
                    val id = nextId++
                    state.copy(
                        markers = state.markers + draft.copy(id = id),
                        draft = null,
                        listeningFor = if (dictating) id else null,
                    )
                } else {
                    state.copy(draft = null)
                }
            }
            is Stroke.Moving -> {
                val original = current.original
                if (state.markers.find { it.id == original.id } != original) {
                    history.record(state.markers.map { if (it.id == original.id) original else it })
                    changed = true
                }
            }
            null -> Unit
        }
        stroke = null
        // An open sheet's next step starts after this stroke
        if (sheetStart != null) sheetStart = state.markers
        if (changed && state.editing != null) closeSheet()
        showHistory()
    }

    /** Takes the markers back to before the last change; not while a finger is drawing or moving. */
    fun undo() {
        if (stroke != null) return
        stopListening()
        commitSheet()
        history.undo(state.markers)?.let { state = state.copy(markers = it) }
        afterHistoryMove()
    }

    /** Puts back the change the last Undo took away; not while a finger is drawing or moving. */
    fun redo() {
        if (stroke != null) return
        stopListening()
        commitSheet()
        history.redo(state.markers)?.let { state = state.copy(markers = it) }
        afterHistoryMove()
    }

    /** After an Undo or Redo, an open sheet starts its next step from here, or closes if its marker is gone. */
    private fun afterHistoryMove() {
        if (sheetStart != null) {
            if (state.markers.none { it.id == state.editing }) {
                sheetStart = null
                state = state.copy(editing = null, pickingEnd = null)
            } else {
                sheetStart = state.markers
            }
        }
        showHistory()
    }

    /**
     * Tells the screen whether Undo and Redo have anything to do. Changes made in the open sheet count as a step
     * not yet recorded: there is something to undo, and nothing left to redo.
     */
    private fun showHistory() {
        val sheetChanged = sheetStart.let { it != null && it != state.markers }
        state = state.copy(canUndo = history.canUndo || sheetChanged, canRedo = history.canRedo && !sheetChanged)
    }

    /**
     * Listening for marker [id] ended: [value] is what was heard, or null for nothing. What was heard becomes the
     * marker's value, as part of the Undo step that drew it, so one Undo takes back the marker and what was heard.
     * Nothing heard leaves the value as it was. Ignored if listening for [id] was already stopped.
     */
    fun heard(id: Int, value: String?) {
        if (state.listeningFor != id) return
        state = state.copy(listeningFor = null)
        val marker = state.markers.find { it.id == id }
        if (value == null || marker == null) {
            state = state.copy(notHeard = state.notHeard + 1)
        } else {
            replace(marker.copy(value = value))
        }
    }

    /** Stops listening for a new marker's value, keeping the value it has. A new touch does this, as does leaving. */
    fun stopListening() {
        if (state.listeningFor != null) state = state.copy(listeningFor = null)
    }

    /** A second finger arrived, or the touch was taken away: undo the drag in progress. */
    fun cancelStroke() {
        when (val current = stroke) {
            Stroke.Drawing -> state = state.copy(draft = null)
            is Stroke.Moving -> replace(current.original)
            null -> Unit
        }
        stroke = null
    }

    private fun replace(marker: Marker) {
        state = state.copy(markers = state.markers.map { if (it.id == marker.id) marker else it })
    }

    private fun toPhoto(screen: Offset): Offset = state.transform.toPhoto(screen)

    /** The showing handle under [screen], or null if the handles are hidden or none is in reach. */
    private fun handleAt(screen: Offset): HandleHit? {
        if (!state.handlesShown) return null
        return state.markers.handleAt(toPhoto(screen), touch.handleReach / state.transform.scale)
    }

    private fun fitted(photo: Photo): ViewTransform {
        if (viewSize == Size.Zero) return state.transform
        return ViewTransform.fit(photo.size.toSize(), viewSize).also { fitScale = it.scale }
    }

    private companion object {
        /** How far out and in the photo zooms, relative to fitting the view. */
        const val MIN_ZOOM = 0.5f
        const val MAX_ZOOM = 20f
    }
}
