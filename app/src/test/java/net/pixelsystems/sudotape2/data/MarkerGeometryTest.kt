package net.pixelsystems.sudotape2.data

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class MarkerGeometryTest {

    private val horizontal = Marker(id = 1, start = Offset(0f, 0f), end = Offset(100f, 0f), unit = 1f, style = MarkerStyle(width = 2f))

    @Test
    fun handleAtFindsEndsAndTheMiddle() {
        val markers = listOf(horizontal)
        assertEquals(HandleHit(horizontal, MarkerPart.START), markers.handleAt(Offset(3f, 4f), reach = 10f))
        assertEquals(HandleHit(horizontal, MarkerPart.MIDDLE), markers.handleAt(Offset(52f, -3f), reach = 10f))
        // On the line, but away from every handle
        assertNull(markers.handleAt(Offset(25f, 0f), reach = 10f))
    }

    @Test
    fun handleAtPicksTheNearestHandleAcrossMarkers() {
        val lower = horizontal.copy(id = 2, start = Offset(0f, 12f), end = Offset(100f, 12f))
        assertEquals(HandleHit(lower, MarkerPart.END), listOf(horizontal, lower).handleAt(Offset(98f, 8f), reach = 10f))
    }

    @Test
    fun endsAreListedAsTheyLieLeftToRightOrTopToBottom() {
        val leftToRight = listOf(MarkerPart.START, MarkerPart.END)
        val rightToLeft = listOf(MarkerPart.END, MarkerPart.START)
        assertEquals(leftToRight, horizontal.endsLeftToRight())
        // Drawn right to left, its end is on the left
        assertEquals(rightToLeft, horizontal.copy(start = Offset(100f, 0f), end = Offset(0f, 0f)).endsLeftToRight())
        // Nearer upright than level: the top end first, drawn upwards here
        assertEquals(rightToLeft, horizontal.copy(start = Offset(10f, 100f), end = Offset(0f, 0f)).endsLeftToRight())
    }

    /** A portrait photo, and the 4:3 thumbnail window that fits inside it: its full width, 2250 tall. */
    private val portrait = Size(3000f, 4000f)
    private val aspect = 4f / 3f

    private fun Rect.covers(other: Rect) =
        left <= other.left && top <= other.top && right >= other.right && bottom >= other.bottom

    @Test
    fun withNoMarkersTheThumbnailIsTheMiddleOfThePhoto() {
        assertEquals(Rect(0f, 875f, 3000f, 3125f), thumbnailWindow(portrait, aspect, emptyList(), padding = 50f))
    }

    @Test
    fun aMarkerAtTheTopOfAPortraitPhotoIsInTheThumbnail() {
        val top = Marker(id = 1, start = Offset(300f, 150f), end = Offset(1500f, 150f), unit = 1f, style = MarkerStyle(width = 6f))
        val window = thumbnailWindow(portrait, aspect, listOf(top), padding = 50f)
        assertEquals(Rect(0f, 0f, 3000f, 2250f), window)
        assertTrue(window.covers(top.bounds()))
    }

    @Test
    fun markersTooFarApartWidenTheThumbnailPastThePhoto() {
        val top = Marker(id = 1, start = Offset(300f, 200f), end = Offset(1500f, 200f), unit = 1f, style = MarkerStyle(width = 6f))
        val bottom = top.copy(id = 2, start = Offset(300f, 3800f), end = Offset(1500f, 3800f))
        val window = thumbnailWindow(portrait, aspect, listOf(top, bottom), padding = 50f)
        assertTrue(window.covers(top.bounds()) && window.covers(bottom.bounds()))
        assertEquals(aspect, window.width / window.height, 0.001f)
        // Wider than the photo, and centred on it across, so the bars are even
        assertTrue(window.left < 0f && window.right > portrait.width)
        assertEquals(portrait.width / 2f, window.center.x, 0.01f)
    }

    @Test
    fun anExportWithMarkersInsideThePhotoIsThePhoto() {
        val photo = IntSize(4000, 3000)
        assertEquals(IntRect(0, 0, 4000, 3000), exportExtent(photo, emptyList()) { 50f })
        val inside = Marker(id = 1, start = Offset(1000f, 1000f), end = Offset(2000f, 1000f), unit = 1f)
        assertEquals(IntRect(0, 0, 4000, 3000), exportExtent(photo, listOf(inside)) { 50f })
    }

    @Test
    fun anExportGrowsToHoldMarkersPastEachEdgeWithTheirPadding() {
        val photo = IntSize(4000, 3000)
        // 2 wide, so its bounds reach 2 past each end and each side; Flush ends add nothing
        val flush = MarkerStyle(width = 2f, startCap = EndCap.FLUSH, endCap = EndCap.FLUSH)
        val pastTopLeft = Marker(id = 1, start = Offset(-100f, -20f), end = Offset(500f, -20f), unit = 1f, style = flush)
        val pastBottomRight = pastTopLeft.copy(id = 2, start = Offset(3500f, 3100.5f), end = Offset(4100.5f, 3100.5f))
        val extent = exportExtent(photo, listOf(pastTopLeft, pastBottomRight)) { 10f }
        assertEquals(IntRect(-112, -32, 4113, 3113), extent)
    }

    /** A long level line from the origin, 2 thick: its caps are their full 4 widths, 8. */
    private fun capAtOrigin(cap: EndCap) = capShape(cap, at = Offset(0f, 0f), toward = Offset(1000f, 0f), width = 2f)

    private fun assertNear(expected: Offset, actual: Offset) {
        assertEquals(expected.x, actual.x, 0.001f)
        assertEquals(expected.y, actual.y, 0.001f)
    }

    @Test
    fun aMarkersUnitIsThePhotosLongerSideOverTheScreensShorterSide() {
        // A 3000 x 4000 photo on a screen 400 dp across its shorter side: 10 photo pixels to a dp
        assertEquals(10f, markerUnit(Size(3000f, 4000f), screenShortSideDp = 400f), 0.001f)
        // The same photo turned, or the phone turned (the shorter side doesn't change): the same unit
        assertEquals(10f, markerUnit(Size(4000f, 3000f), screenShortSideDp = 400f), 0.001f)
        // A tablet twice as wide shows the photo twice as big: half the photo pixels to a dp
        assertEquals(5f, markerUnit(Size(3000f, 4000f), screenShortSideDp = 800f), 0.001f)
    }

    @Test
    fun aWindowThatRoundsAHairShortOfTheMarkersStillFindsItsCentre() {
        // Once a crash: a window grown to exactly fit the markers came out 0.0001 short of them, so
        // the range its centre had to lie in was crossed. Both ends of it are a hair apart; either will do
        val centre = windowCentre(length = 2164.993f, photoLength = 2000f, from = 0f, to = 2164.9932f)
        assertEquals(2164.993f / 2f, centre, 0.01f)
    }

    @Test
    fun aTeeIsFourWidthsEachSide() {
        assertEquals(CapShape.Stroke(listOf(Offset(0f, -8f), Offset(0f, 8f))), capAtOrigin(EndCap.TEE))
    }

    @Test
    fun capsOnAShortMarkerStopAtTenPercentOfItsLength() {
        val tee = capShape(EndCap.TEE, Offset(0f, 0f), Offset(50f, 0f), width = 2f)
        assertEquals(CapShape.Stroke(listOf(Offset(0f, -5f), Offset(0f, 5f))), tee)
        assertEquals(CapShape.Dot(Offset(0f, 0f), 2.5f), capShape(EndCap.CIRCLE, Offset(0f, 0f), Offset(50f, 0f), 2f))
    }

    @Test
    fun aCircleAndASquareAreFourWidthsAcross() {
        assertEquals(CapShape.Dot(Offset(0f, 0f), 4f), capAtOrigin(EndCap.CIRCLE))
        val square = capAtOrigin(EndCap.SQUARE) as CapShape.Fill
        listOf(Offset(-4f, -4f), Offset(4f, -4f), Offset(4f, 4f), Offset(-4f, 4f))
            .zip(square.corners)
            .forEach { (expected, actual) -> assertNear(expected, actual) }
    }

    @Test
    fun concaveBarbsAngleBackAlongTheLineAndConvexBarbsFlarePastItsEnd() {
        // The line runs right from the origin: Concave's barbs lie over it (x > 0), Convex's beyond its end (x < 0)
        val concave = (capAtOrigin(EndCap.CONCAVE) as CapShape.Stroke).points
        val convex = (capAtOrigin(EndCap.CONVEX) as CapShape.Stroke).points
        // One stroke each, through the point at the line's end
        assertEquals(Offset(0f, 0f), concave[1])
        assertEquals(Offset(0f, 0f), convex[1])
        val slant = 8f / sqrt(2f)
        assertNear(Offset(slant, slant), concave[0])
        assertNear(Offset(slant, -slant), concave[2])
        assertNear(Offset(-slant, slant), convex[0])
        assertNear(Offset(-slant, -slant), convex[2])
        // Each barb is the caps' 4 widths long
        assertEquals(8f, concave[0].getDistance(), 0.001f)
    }

    @Test
    fun flushAndALineOfNoLengthDrawNoCap() {
        assertNull(capAtOrigin(EndCap.FLUSH))
        assertNull(capShape(EndCap.TEE, Offset(5f, 5f), Offset(5f, 5f), width = 2f))
    }

    @Test
    fun aMarkersBoundsTakeInItsCaps() {
        val dots = horizontal.copy(style = horizontal.style.copy(startCap = EndCap.CIRCLE, endCap = EndCap.CONVEX))
        val bounds = dots.bounds()
        // The start's dot, 8 across, reaches 4 left of the line's start; the end's barbs about 5.7 right of its end;
        // and a whole width more round both
        assertEquals(-4f - 2f, bounds.left, 0.001f)
        assertEquals(100f + 8f / sqrt(2f) + 2f, bounds.right, 0.001f)
    }

    @Test
    fun labelTextSizeFitsThirtyFivePercentOfTheLineBetweenTheMinimumAndMaximum() {
        // Text 3.5 units wide per unit of size: 35% of 1000 is 350, so size 100
        assertEquals(100f, labelTextSize(1000f, 3.5f, 12f, 500f), 0.001f)
        // A narrow text is held to the line's 35% in height too
        assertEquals(350f, labelTextSize(1000f, 0.5f, 12f, 500f), 0.001f)
        assertEquals(12f, labelTextSize(50f, 3.5f, 12f, 500f), 0.001f)
        // A long line's label stops at the maximum
        assertEquals(40f, labelTextSize(1000f, 3.5f, 12f, 40f), 0.001f)
    }

    @Test
    fun aMarkerReadsAsDrawnWhenDrawnRightwardOrStraightUp() {
        assertTrue(horizontal.readsAsDrawn)
        assertFalse(horizontal.copy(start = Offset(100f, 0f), end = Offset(0f, 0f)).readsAsDrawn)
        // Exactly upright: drawn upward reads bottom to top, as drawn; drawn downward doesn't
        assertTrue(horizontal.copy(start = Offset(0f, 100f), end = Offset(0f, 0f)).readsAsDrawn)
        assertFalse(horizontal.copy(start = Offset(0f, 0f), end = Offset(0f, 100f)).readsAsDrawn)
        // Leaning a little right of upright, drawn downward, it still runs rightward
        assertTrue(horizontal.copy(start = Offset(0f, 0f), end = Offset(1f, 100f)).readsAsDrawn)
    }

    @Test
    fun aSquareHandleReachesFurthestAcrossADiagonalLine() {
        assertEquals(5f, horizontal.squareReachAcross(5f), 0.001f)
        val upright = horizontal.copy(end = Offset(0f, 100f))
        assertEquals(5f, upright.squareReachAcross(5f), 0.001f)
        // At 45° its corner points across the line
        val diagonal = horizontal.copy(end = Offset(100f, 100f))
        assertEquals(5f * sqrt(2f), diagonal.squareReachAcross(5f), 0.001f)
    }

    @Test
    fun aSmallLabelLeavesOnlyPartOfTheHandlesRoom() {
        // Zoomed in, the label is big: the whole handle is cleared
        assertEquals(7f, handleRoom(reach = 7f, textSize = 40f), 0.001f)
        // Zoomed out, the label is small: half its size, not the handle's whole reach
        assertEquals(3f, handleRoom(reach = 7f, textSize = 6f), 0.001f)
    }

    @Test
    fun labelLiftClearsTheHandleOrAWideLineWhicheverReachesFurther() {
        // A thin line: the handle reaches further than the line's edge
        assertEquals(12f, labelLift(width = 4f, clearance = 10f, gap = 2f), 0.001f)
        // Zoomed in, the line is wider than the handle
        assertEquals(17f, labelLift(width = 30f, clearance = 10f, gap = 2f), 0.001f)
    }
}
