package net.pixelsystems.sudotape2.data

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color

/**
 * A marker: a line between two points on the photo, labelled with a value the user typed.
 *
 * Its points are in the original photo's pixels, so a marker belongs to the picture and is drawn through the
 * same view transform as the photo. Its look is a [style] measured in its [unit]: how many photo pixels one dp
 * covers with the photo fitted into a square of the screen's shorter side ([markerUnit]), on the screen it was
 * drawn on. So a width of 2.7 means the same on any photo, any screen and either way up, and [width] turns it into
 * photo pixels. The app never computes a measurement; [value] is free text.
 */
data class Marker(
    val id: Int,
    val start: Offset,
    val end: Offset,
    val unit: Float,
    val style: MarkerStyle = MarkerStyle(),
    val value: String = MarkerDefaults.VALUE,
) {
    /** The line's width in photo pixels. */
    val width: Float get() = style.width * unit

    val color: Color get() = style.color

    /** This marker shifted by [delta] photo pixels. */
    fun movedBy(delta: Offset): Marker = copy(start = start + delta, end = end + delta)

    /** This marker with a line [width] photo pixels wide. */
    fun withWidth(width: Float): Marker = copy(style = style.copy(width = width / unit))
}

/**
 * How a marker looks. Sizes are in the marker's unit, not photo pixels, so a style means the same on any photo.
 */
data class MarkerStyle(
    val color: Color = MarkerDefaults.COLOR,
    /** The line's width, in units. */
    val width: Float = MarkerDefaults.WIDTH,
    val line: LineStyle = LineStyle.SOLID,
    val startCap: EndCap = EndCap.TEE,
    val endCap: EndCap = EndCap.TEE,
    val labelSide: LabelSide = LabelSide.ABOVE,
    val labelDirection: LabelDirection = LabelDirection.UPRIGHT,
)

/** The cap on end [part] of the line; the middle has none, so it reads as the start's. */
fun MarkerStyle.cap(part: MarkerPart): EndCap = if (part == MarkerPart.END) endCap else startCap

/** This style with [cap] on end [part]. */
fun MarkerStyle.withCap(part: MarkerPart, cap: EndCap): MarkerStyle =
    if (part == MarkerPart.END) copy(endCap = cap) else copy(startCap = cap)

/** Which side of the line a label sits on, as seen on the photo; an upright line's "above" is its left. */
enum class LabelSide { ABOVE, BELOW }

/**
 * Which way a label reads: always the right way up (bottom to top on an upright line); or along the line, from
 * where it was drawn from to where it was drawn to, so a line drawn right to left has its label upside down,
 * which shows the line's direction.
 */
enum class LabelDirection { UPRIGHT, ALONG_LINE }

/** How a marker's line is drawn. */
enum class LineStyle { SOLID, DASHED }

/**
 * What a marker's line ends in: 2012's six. Its Concave barbs angle back along the line, an arrowhead pointing
 * out of the end; its Convex barbs flare outward past the end, an arrowhead pointing in.
 */
enum class EndCap { FLUSH, CIRCLE, SQUARE, CONVEX, CONCAVE, TEE }

/**
 * A new marker's unit on a photo of [photo] size: the photo pixels one dp covers with the photo fitted into a square
 * as wide as the screen's shorter side, [screenShortSideDp]. The photo's longer side then spans that side, so the
 * unit is the one over the other. Not the photo fitted to the view: the view changes shape when the phone turns, and
 * a marker drawn in landscape came out twice as thick as one drawn upright.
 */
fun markerUnit(photo: Size, screenShortSideDp: Float): Float = maxOf(photo.width, photo.height) / screenShortSideDp

/** What a new marker starts as. */
object MarkerDefaults {
    /** A lighter red (Material Red A200); 2012's yellow got lost on today's photos. */
    val COLOR = Color(0xFFFF5252)

    /**
     * The default width, in units (dp). 2.7 dp is the 6 screen pixels markers were drawn at before the unit
     * existed, on a Pixel 10 (356 dpi, so a dp is 2.225 pixels): three times 2012's 2. Then it was measured
     * with the photo fitted to the view; on the screen's shorter side, a portrait photo's lines come out about a
     * third thicker at the same 2.7, a landscape photo's the same.
     */
    const val WIDTH = 2.7f

    /** The label until the user types one, as in 2012. */
    const val VALUE = "<Value>"
}
