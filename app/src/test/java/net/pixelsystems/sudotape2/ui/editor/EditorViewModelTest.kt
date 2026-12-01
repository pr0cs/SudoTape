package net.pixelsystems.sudotape2.ui.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.unit.IntSize
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import net.pixelsystems.sudotape2.data.DefaultStyle
import net.pixelsystems.sudotape2.data.Dictation
import net.pixelsystems.sudotape2.data.MarkerDefaults
import net.pixelsystems.sudotape2.data.Photo
import net.pixelsystems.sudotape2.data.Project
import net.pixelsystems.sudotape2.data.ProjectFile
import net.pixelsystems.sudotape2.data.ProjectRepository
import net.pixelsystems.sudotape2.data.StoredPhoto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The editor's rules, driven the way the screen drives them: strokes, taps, the sheet, Undo, and Dictation Mode's
 * results. The photo is a 1000 px square stand-in in a 1000 px square view, so screen and photo pixels are the same.
 * Nothing here decodes, exports or listens: those are Android's, and checked on the phone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Before
    fun runCoroutinesHere() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun giveBackTheMainThread() = Dispatchers.resetMain()

    @Test
    fun aDrawnMarkerIsOneUndoStep() {
        val editor = editor()
        editor.draw(from = Offset(100f, 100f), to = Offset(400f, 100f))
        assertEquals(1, editor.state.markers.size)
        assertEquals(MarkerDefaults.VALUE, editor.state.markers[0].value)
        assertTrue(editor.state.canUndo)

        editor.undo()
        assertTrue(editor.state.markers.isEmpty())
        editor.redo()
        assertEquals(1, editor.state.markers.size)
    }

    @Test
    fun aShortDragLeavesNothingBehind() {
        val editor = editor()
        editor.draw(from = Offset(100f, 100f), to = Offset(110f, 100f))
        assertTrue(editor.state.markers.isEmpty())
        assertFalse(editor.state.canUndo)
    }

    @Test
    fun aVisitToTheSheetIsOneUndoStep() {
        val editor = editor()
        editor.draw(from = Offset(100f, 100f), to = Offset(400f, 100f))
        editor.tap(MIDDLE)
        assertEquals(editor.state.markers[0].id, editor.state.editing)
        editor.setValue("3")
        editor.setValue("30 cm")
        editor.closeSheet()
        assertEquals("30 cm", editor.state.markers[0].value)

        // The whole visit goes back at once; the next Undo takes the drawing back
        editor.undo()
        assertEquals(MarkerDefaults.VALUE, editor.state.markers[0].value)
        editor.undo()
        assertTrue(editor.state.markers.isEmpty())
    }

    @Test
    fun aValueLeftBlankGoesBackWhenTheSheetCloses() {
        val editor = editor()
        editor.draw(from = Offset(100f, 100f), to = Offset(400f, 100f))
        editor.tap(MIDDLE)
        editor.setValue("")
        editor.closeSheet()
        assertEquals(MarkerDefaults.VALUE, editor.state.markers[0].value)

        // Nothing changed, so there is no step for the visit: one Undo takes the marker back
        editor.undo()
        assertTrue(editor.state.markers.isEmpty())
    }

    @Test
    fun drawingAnotherMarkerClosesTheSheet() {
        val editor = editor()
        editor.draw(from = Offset(100f, 100f), to = Offset(400f, 100f))
        editor.tap(MIDDLE)
        editor.draw(from = Offset(100f, 500f), to = Offset(400f, 500f))
        assertNull(editor.state.editing)
        assertEquals(2, editor.state.markers.size)
    }

    @Test
    fun withDictationOffNothingIsListenedFor() {
        val editor = editor(dictating = false)
        editor.draw(from = Offset(100f, 100f), to = Offset(400f, 100f))
        assertNull(editor.state.listeningFor)
    }

    @Test
    fun withDictationOnANewMarkerIsListenedForButAMoveIsNot() {
        val editor = editor(dictating = true)
        editor.draw(from = Offset(100f, 100f), to = Offset(400f, 100f))
        val marker = editor.state.markers[0]
        assertEquals(marker.id, editor.state.listeningFor)

        editor.stopListening()
        // Dragging the marker's middle moves it
        editor.draw(from = MIDDLE, to = Offset(250f, 300f))
        assertNull(editor.state.listeningFor)
    }

    @Test
    fun whatIsHeardBecomesTheValueAndOneUndoTakesBackBoth() {
        val editor = editor(dictating = true)
        editor.draw(from = Offset(100f, 100f), to = Offset(400f, 100f))
        editor.heard(editor.state.markers[0].id, "30 cm")
        assertEquals("30 cm", editor.state.markers[0].value)
        assertNull(editor.state.listeningFor)

        editor.undo()
        assertTrue(editor.state.markers.isEmpty())
        editor.redo()
        assertEquals("30 cm", editor.state.markers[0].value)
    }

    @Test
    fun nothingHeardKeepsTheValueAndSaysSo() {
        val editor = editor(dictating = true)
        editor.draw(from = Offset(100f, 100f), to = Offset(400f, 100f))
        editor.heard(editor.state.markers[0].id, null)
        assertEquals(MarkerDefaults.VALUE, editor.state.markers[0].value)
        assertEquals(1, editor.state.notHeard)
        assertNull(editor.state.listeningFor)
    }

    @Test
    fun aNewTouchStopsListeningAndALateResultIsIgnored() {
        val editor = editor(dictating = true)
        editor.draw(from = Offset(100f, 100f), to = Offset(400f, 100f))
        val first = editor.state.markers[0].id
        editor.draw(from = Offset(100f, 500f), to = Offset(400f, 500f))
        val second = editor.state.markers[1].id
        assertEquals(second, editor.state.listeningFor)

        // The first marker's hearing was stopped by the second stroke; a result for it arriving now changes nothing
        editor.heard(first, "too late")
        assertEquals(MarkerDefaults.VALUE, editor.state.markers[0].value)
        assertEquals(second, editor.state.listeningFor)

        editor.tap(Offset(900f, 900f))
        assertNull(editor.state.listeningFor)
    }

    /** An editor open on a project with one photo and no markers, sized and ready for touches. */
    private fun editor(dictating: Boolean = false): EditorViewModel {
        val root = temp.newFolder("projects")
        val repository = ProjectRepository(root) { _, _, _ -> error("No photos are copied in these tests.") }
        val project = Project("p", ProjectFile(name = "Test", createdAt = 0L, photos = listOf(StoredPhoto("1.jpg"))))
        File(root, project.id).mkdir()
        val settings = FakeSettings()
        val dictation = Dictation(settings)
        runBlocking {
            repository.save(project)
            dictation.set(dictating)
        }
        val editor = EditorViewModel(
            decode = { Photo(StandInImage(SIDE, SIDE), IntSize(SIDE, SIDE)) },
            repository = repository,
            exportImage = { _, _, _, _ -> error("Nothing is exported in these tests.") },
            defaultStyle = DefaultStyle(settings),
            dictation = dictation,
            projectId = project.id,
            photoIndex = 0,
        )
        // The project is read on the repository's own thread; wait for it, but never long
        runBlocking { withTimeout(1_000) { while (editor.state.opening) delay(1) } }
        editor.onViewChanged(Size(SIDE.toFloat(), SIDE.toFloat()), TouchSizes(28f, 32f, 400f))
        return editor
    }

    /** One finger down at [from], dragged to [to], and lifted, as the screen's gestures report it. */
    private fun EditorViewModel.draw(from: Offset, to: Offset) {
        startStroke(from)
        moveStroke(to)
        endStroke()
    }

    private companion object {
        const val SIDE = 1000

        /** The middle handle of the first marker the tests draw, from (100, 100) to (400, 100). */
        val MIDDLE = Offset(250f, 100f)
    }
}

/** The app's settings, in memory: what DataStore keeps in a file on the phone. */
private class FakeSettings : DataStore<Preferences> {
    private val current = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = current

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        transform(current.value).also { current.value = it }
}

/** A photo's pixels, which the editor never reads: only the size matters to it. */
private class StandInImage(override val width: Int, override val height: Int) : ImageBitmap {
    override val colorSpace: ColorSpace = ColorSpaces.Srgb
    override val hasAlpha = false
    override val config = ImageBitmapConfig.Argb8888

    override fun readPixels(
        buffer: IntArray,
        startX: Int,
        startY: Int,
        width: Int,
        height: Int,
        bufferOffset: Int,
        stride: Int,
    ) = Unit

    override fun prepareToDraw() = Unit
}
