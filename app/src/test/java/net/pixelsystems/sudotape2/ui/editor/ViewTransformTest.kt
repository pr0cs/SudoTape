package net.pixelsystems.sudotape2.ui.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Test

class ViewTransformTest {

    private fun assertNear(expected: Offset, actual: Offset) {
        assertEquals(expected.x, actual.x, 0.01f)
        assertEquals(expected.y, actual.y, 0.01f)
    }

    @Test
    fun fitPutsALandscapePhotoAtTheTopOfAPortraitView() {
        val fit = ViewTransform.fit(Size(4000f, 3000f), Size(1000f, 2000f))
        assertEquals(0.25f, fit.scale, 0.0001f)
        assertNear(Offset(0f, 0f), fit.offset)
    }

    @Test
    fun fitCentresAPortraitPhotoAcrossALandscapeView() {
        val fit = ViewTransform.fit(Size(3000f, 4000f), Size(2000f, 1000f))
        assertNear(Offset(625f, 0f), fit.offset)
    }

    @Test
    fun toPhotoUndoesToScreen() {
        val transform = ViewTransform(0.3f, Offset(12f, -40f))
        assertNear(Offset(1234f, 567f), transform.toPhoto(transform.toScreen(Offset(1234f, 567f))))
    }

    @Test
    fun pinchKeepsThePhotoUnderTheFingersInPlace() {
        val transform = ViewTransform.fit(Size(4000f, 3000f), Size(1000f, 2000f))
        val centroid = Offset(300f, 900f)
        val under = transform.toPhoto(centroid)
        val zoomed = transform.pinched(centroid, Offset.Zero, 2f, 0.1f, 10f)
        assertEquals(0.5f, zoomed.scale, 0.0001f)
        assertNear(centroid, zoomed.toScreen(under))
    }

    @Test
    fun pinchStopsAtTheZoomLimit() {
        val zoomed = ViewTransform(1f, Offset.Zero).pinched(Offset.Zero, Offset(5f, 0f), 50f, 0.5f, 4f)
        assertEquals(4f, zoomed.scale, 0.0001f)
        assertNear(Offset(5f, 0f), zoomed.offset)
    }

    @Test
    fun aFittedPhotoIsAlreadyKept() {
        val photo = Size(400f, 300f)
        val view = Size(800f, 600f)
        val fitted = ViewTransform.fit(photo, view)
        assertEquals(fitted, fitted.keptOver(Rect(Offset.Zero, photo), view))
    }

    @Test
    fun aPhotoSlidOffIsBroughtBackHalfway() {
        // At 2x the photo is exactly the view's size; slid 1000 left, it comes back until half of it shows
        val kept = ViewTransform(2f, Offset(-1000f, 0f)).keptOver(Rect(0f, 0f, 400f, 300f), Size(800f, 600f))
        assertNear(Offset(-400f, 0f), kept.offset)
    }

    @Test
    fun zoomedInAnEdgeStopsAtTheViewsMiddle() {
        // At 10x the photo is 4000 wide; its left edge may come no further right than 400, the view's middle
        val kept = ViewTransform(10f, Offset(700f, 0f)).keptOver(Rect(0f, 0f, 400f, 300f), Size(800f, 600f))
        assertNear(Offset(400f, 0f), kept.offset)
    }

    @Test
    fun aFittedOrZoomedOutPhotoIsNotLost() {
        val photo = Size(400f, 300f)
        val view = Size(800f, 600f)
        assertEquals(false, ViewTransform.fit(photo, view).showsLittleOf(photo, view))
        // Zoomed out to a quarter of the view's area, all of the photo still shows
        assertEquals(false, ViewTransform(1f, Offset(200f, 150f)).showsLittleOf(photo, view))
    }

    @Test
    fun aPhotoSlidMostlyOutOfViewIsLost() {
        val photo = Size(400f, 300f)
        val view = Size(800f, 600f)
        // At 2x the photo fills the view; slid up and left so only a 100 x 100 corner shows
        assertEquals(true, ViewTransform(2f, Offset(-700f, -500f)).showsLittleOf(photo, view))
        // Entirely out of view
        assertEquals(true, ViewTransform(2f, Offset(0f, -900f)).showsLittleOf(photo, view))
    }

    @Test
    fun aPointWellInsideTheStripStaysPut() {
        assertEquals(0f, revealShift(y = 300f, strip = 1000f, margin = 100f, minStrip = 400f), 0f)
    }

    @Test
    fun aPointUnderTheSheetIsBroughtToTheStripsMiddle() {
        // The strip is 1000 tall; a point at 1200 is hidden, and moves up 700 to land at 500
        assertEquals(-700f, revealShift(y = 1200f, strip = 1000f, margin = 100f, minStrip = 400f), 0f)
        // Just inside the margin counts as hidden too
        assertEquals(-450f, revealShift(y = 950f, strip = 1000f, margin = 100f, minStrip = 400f), 0f)
    }

    @Test
    fun aStripTooShortMovesNothing() {
        assertEquals(0f, revealShift(y = 1200f, strip = 300f, margin = 100f, minStrip = 400f), 0f)
    }
}
