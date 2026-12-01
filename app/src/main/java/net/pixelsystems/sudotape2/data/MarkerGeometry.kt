package net.pixelsystems.sudotape2.data

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** A marker's handles: one on each end, and one in the middle that moves the whole marker. */
enum class MarkerPart { START, END, MIDDLE }

/** The handle a touch landed on. */
data class HandleHit(val marker: Marker, val part: MarkerPart)

/**
 * A cap's size, in line widths: each half of a Tee's bar, an arrow's barb, a dot's or a box's whole width. One
 * size for all six, so they look like one family.
 */
private const val CAP_WIDTHS = 4f

/** The most a cap's size may be, as a fraction of the marker's length (2012's rule for the Tee). */
private const val CAP_MAX_FRACTION = 0.1f

/** An arrow's barbs leave the line at 45°, as 2012's did: this much along it, and this much across, per length. */
private const val BARB_SLANT = 0.70710677f

/** The most of the line a label may span (2012's look). */
private const val LABEL_FRACTION = 0.35f

/** The most room a label leaves for the middle handle, as a fraction of its text size. */
private const val HANDLE_ROOM_FRACTION = 0.5f

/** The marker's length in photo pixels. */
val Marker.length: Float get() = (end - start).getDistance()

/**
 * Whether this marker, read from its start to its end, is the right way up: drawn rightward, or exactly upright
 * and drawn upward, so an upright line reads bottom to top. An upright label on a marker that isn't is read from
 * its end instead.
 */
val Marker.readsAsDrawn: Boolean
    get() = (end - start).let { it.x > 0f || (it.x == 0f && it.y < 0f) }

/** Where [part]'s handle sits on this marker, in photo pixels. */
fun Marker.handlePosition(part: MarkerPart): Offset = when (part) {
    MarkerPart.START -> start
    MarkerPart.END -> end
    MarkerPart.MIDDLE -> (start + end) / 2f
}

/**
 * This marker's two ends as they lie on the photo: the left one first, or the top one when the line is nearer
 * upright than level. The sheet's end pickers are laid out this way, so they need no "start" or "end".
 */
fun Marker.endsLeftToRight(): List<MarkerPart> {
    val line = end - start
    val startFirst = if (abs(line.x) >= abs(line.y)) line.x >= 0f else line.y >= 0f
    return if (startFirst) listOf(MarkerPart.START, MarkerPart.END) else listOf(MarkerPart.END, MarkerPart.START)
}

/** The handle nearest [point] within [reach] photo pixels, on any marker, or null if none is in reach. */
fun List<Marker>.handleAt(point: Offset, reach: Float): HandleHit? =
    flatMap { marker -> MarkerPart.entries.map { HandleHit(marker, it) } }
        .map { it to (point - it.marker.handlePosition(it.part)).getDistance() }
        .filter { (_, distance) -> distance <= reach }
        .minByOrNull { (_, distance) -> distance }
        ?.first

/** What one end cap draws, in photo pixels, in the marker's colour. */
sealed interface CapShape {
    /** A line as thick as the marker's through [points], with sharp joins: a Tee's bar, an arrow's barbs. */
    data class Stroke(val points: List<Offset>) : CapShape

    /** A filled circle: Circle. */
    data class Dot(val centre: Offset, val radius: Float) : CapShape

    /** A filled shape with these [corners]: Square's box, turned with the line. */
    data class Fill(val corners: List<Offset>) : CapShape
}

/**
 * The shape [cap] draws at [at], the end of a line [width] thick that runs from there towards [toward]; null
 * for Flush, which draws nothing, or a line of no length.
 *
 * Every cap is 4 line widths in size, never more than 10% of the line's length, so a short marker keeps 2012's
 * look (2012 used 10% always, which made long markers' caps far too big). The Tee's bar is that each side of the
 * end; the dot and the box are that across, centred on the end. An arrow's barbs are that long at 45°: Concave's
 * angle back along the line, an arrowhead pointing out of the end; Convex's flare outward past it, an arrowhead
 * pointing in. Each arrowhead is one stroke through its point, so a thick one has no notch there.
 */
fun capShape(cap: EndCap, at: Offset, toward: Offset, width: Float): CapShape? {
    val line = toward - at
    val length = line.getDistance()
    if (length == 0f) return null
    val size = minOf(CAP_WIDTHS * width, CAP_MAX_FRACTION * length)
    // Along the line, into it; and across it, a quarter turn of that, (x, y) -> (-y, x)
    val along = line / length
    val across = Offset(-along.y, along.x)
    return when (cap) {
        EndCap.FLUSH -> null
        EndCap.TEE -> CapShape.Stroke(listOf(at - across * size, at + across * size))
        EndCap.CIRCLE -> CapShape.Dot(at, size / 2f)
        EndCap.SQUARE -> {
            val half = size / 2f
            CapShape.Fill(
                listOf(
                    at - along * half - across * half,
                    at + along * half - across * half,
                    at + along * half + across * half,
                    at - along * half + across * half,
                ),
            )
        }
        EndCap.CONCAVE, EndCap.CONVEX -> {
            val back = if (cap == EndCap.CONCAVE) along else -along
            val barb = size * BARB_SLANT
            CapShape.Stroke(listOf(at + (back + across) * barb, at, at + (back - across) * barb))
        }
    }
}

/** The shapes this marker's two end caps draw, in photo pixels. */
fun Marker.capShapes(): List<CapShape> = listOfNotNull(
    capShape(style.startCap, start, end, width),
    capShape(style.endCap, end, start, width),
)

/**
 * The area this marker's drawing covers, in photo pixels: its line and caps, out to their edges. It allows a
 * whole line width round every point rather than half, since a sharp join reaches a little past its point.
 */
fun Marker.bounds(): Rect {
    val points = listOf(start, end) + capShapes().flatMap { shape ->
        when (shape) {
            is CapShape.Stroke -> shape.points
            is CapShape.Fill -> shape.corners
            is CapShape.Dot -> Offset(shape.radius, shape.radius).let { listOf(shape.centre - it, shape.centre + it) }
        }
    }
    return Rect(
        left = points.minOf { it.x } - width,
        top = points.minOf { it.y } - width,
        right = points.maxOf { it.x } + width,
        bottom = points.maxOf { it.y } + width,
    )
}

/**
 * The part of a photo of [photo] size that a thumbnail of shape [aspect] (width / height) shows, in photo pixels.
 *
 * It is the largest window of that shape that fits in the photo, moved to cover every one of [markers] with
 * [padding] around them; with no markers it is centred. When the markers spread wider than that window, it grows
 * until it holds them all, and the part beyond the photo's edges is shown as bars, so a marker is never cut off.
 */
fun thumbnailWindow(photo: Size, aspect: Float, markers: List<Marker>, padding: Float): Rect {
    val fitting = if (photo.width / photo.height > aspect) {
        Size(photo.height * aspect, photo.height)
    } else {
        Size(photo.width, photo.width / aspect)
    }
    if (markers.isEmpty()) return Rect(photo.center - fitting.center, fitting)

    val all = markers.map { it.bounds() }
    val covered = Rect(all.minOf { it.left }, all.minOf { it.top }, all.maxOf { it.right }, all.maxOf { it.bottom })
        .inflate(padding)
    val width = maxOf(fitting.width, covered.width, covered.height * aspect)
    val height = width / aspect
    val centre = Offset(
        windowCentre(width, photo.width, covered.left, covered.right),
        windowCentre(height, photo.height, covered.top, covered.bottom),
    )
    return Rect(centre - Offset(width / 2f, height / 2f), Size(width, height))
}

/**
 * What an exported image of a photo of [photo] size covers, in whole photo pixels: the photo, grown to hold every
 * one of [markers] with [padding] round each, never clipped. [Marker.bounds] leaves the label out, so the padding
 * is room for it. A photo whose padded markers all lie inside it exports at exactly its own size; past its edges,
 * the export is filled in (black).
 */
fun exportExtent(photo: IntSize, markers: List<Marker>, padding: (Marker) -> Float): IntRect {
    val padded = markers.map { it.bounds().inflate(padding(it)) }
    return IntRect(
        left = minOf(0, floor(padded.minOfOrNull { it.left } ?: 0f).toInt()),
        top = minOf(0, floor(padded.minOfOrNull { it.top } ?: 0f).toInt()),
        right = maxOf(photo.width, ceil(padded.maxOfOrNull { it.right } ?: 0f).toInt()),
        bottom = maxOf(photo.height, ceil(padded.maxOfOrNull { it.bottom } ?: 0f).toInt()),
    )
}

/**
 * Where a window [length] long is centred along one side of a photo [photoLength] long, to cover [from]..[to]:
 * on the markers but inside the photo, if it fits in the photo; otherwise as near the photo's middle as covering
 * them allows.
 */
internal fun windowCentre(length: Float, photoLength: Float, from: Float, to: Float): Float =
    if (length <= photoLength) {
        ((from + to) / 2f).coerceBetween(length / 2f, photoLength - length / 2f)
    } else {
        (photoLength / 2f).coerceBetween(to - length / 2f, from + length / 2f)
    }

/**
 * This number kept between [low] and [high]; if rounding has crossed them (a window that exactly fits the markers
 * can come out a hair short of them), the point between the two, which are then a hair apart. `coerceIn` throws
 * on a crossed range, and a thumbnail drawn at the home grid's start took the app down with it.
 */
private fun Float.coerceBetween(low: Float, high: Float): Float =
    if (low <= high) coerceIn(low, high) else (low + high) / 2f

/**
 * The label's text size, chosen as 2012 did: the largest size at which the text spans at most 35% of a line
 * [lineLength] long (and is no taller than that), but never below [minSize], nor above [maxSize], so a long
 * marker's label stops growing. [widthPerUnitSize] is the text's width at size 1.
 */
fun labelTextSize(lineLength: Float, widthPerUnitSize: Float, minSize: Float, maxSize: Float): Float {
    val room = lineLength * LABEL_FRACTION
    val fitting = if (widthPerUnitSize > 0f) minOf(room, room / widthPerUnitSize) else room
    return maxOf(minOf(fitting, maxSize), minSize)
}

/**
 * How far a square handle on this marker reaches across its line, from the line's centre: [halfSide] (the
 * square's centre to each side) when the line is level or upright, up to its corner, √2 times that, at 45°.
 * The square stays upright on the screen however the line turns, since the editor never rotates the photo.
 */
fun Marker.squareReachAcross(halfSide: Float): Float {
    val length = length
    if (length == 0f) return halfSide
    val along = end - start
    return halfSide * (abs(along.x) + abs(along.y)) / length
}

/**
 * The room a label [textSize] big leaves for a middle handle that reaches [reach] across its line: all of it
 * while the label is big (zoomed in), but never more than half the text size. The handle keeps one size on the
 * screen while the label shrinks with the photo, so without the limit a small label (zoomed out) drifts off its
 * line towards its neighbours'.
 */
fun handleRoom(reach: Float, textSize: Float): Float = minOf(reach, textSize * HANDLE_ROOM_FRACTION)

/**
 * How far from a line's centre the bottom of its label sits, in photo pixels: [gap] beyond the line's edge
 * ([width] is the whole line) or beyond [clearance], whichever reaches further. In the editor, [clearance] is
 * how far the middle handle reaches, so the label never sits under it.
 */
fun labelLift(width: Float, clearance: Float, gap: Float): Float = maxOf(width / 2f, clearance) + gap
