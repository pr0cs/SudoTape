package net.pixelsystems.sudotape2.ui.components

import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
// android.graphics.Path draws the label along its line; this one draws the caps
import androidx.compose.ui.graphics.Path as CapPath
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import net.pixelsystems.sudotape2.data.CapShape
import net.pixelsystems.sudotape2.data.LabelDirection
import net.pixelsystems.sudotape2.data.LabelSide
import net.pixelsystems.sudotape2.data.LineStyle
import net.pixelsystems.sudotape2.data.Marker
import net.pixelsystems.sudotape2.data.MarkerDefaults
import net.pixelsystems.sudotape2.data.MarkerPart
import net.pixelsystems.sudotape2.data.capShapes
import net.pixelsystems.sudotape2.data.exportExtent
import net.pixelsystems.sudotape2.data.handlePosition
import net.pixelsystems.sudotape2.data.handleRoom
import net.pixelsystems.sudotape2.data.labelLift
import net.pixelsystems.sudotape2.data.labelTextSize
import net.pixelsystems.sudotape2.data.length
import net.pixelsystems.sudotape2.data.readsAsDrawn
import net.pixelsystems.sudotape2.data.squareReachAcross

/**
 * Draws markers in 2012's look: the line, Tee caps, and the value along the line, with a halo so it reads on a
 * busy photo. Call it inside the photo transform, since everything is in photo pixels. It reuses its paint and
 * path, so make one per screen, and use it on one thread. The editor and the thumbnails both draw with it, so
 * they look the same.
 */
class MarkerPainter {
    // Round joins keep the halo's corners from spiking out at sharp letters
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
    private val textPath = Path()
    private val textBounds = Rect()

    /**
     * Draws [marker], with its value along the line unless [label] is false (a thumbnail is too small to read it).
     * The label is kept clear of a middle handle [handleHalfSide] photo pixels from its centre to each side, as far
     * as its size allows ([handleRoom]): the editor passes it always, so labels don't jump when handles are toggled.
     */
    fun DrawScope.drawMarker(marker: Marker, label: Boolean = true, handleHalfSide: Float = 0f) {
        // Dashes and gaps scale with the line, so a dashed line looks the same at any width
        val dashed = marker.style.line == LineStyle.DASHED
        val dash = if (dashed) PathEffect.dashPathEffect(floatArrayOf(DASH * marker.width, DASH * marker.width)) else null
        drawLine(marker.color, marker.start, marker.end, marker.width, pathEffect = dash)
        marker.capShapes().forEach { drawCap(it, marker.color, marker.width) }
        if (label) drawLabel(marker, marker.squareReachAcross(handleHalfSide))
    }

    /** The middle handle's size from its centre to each side, outline included, as [drawHandles] draws it. */
    fun handleHalfSide(radius: Float, outline: Float): Float = radius + outline / 2f

    /**
     * Draws [marker]'s handles in its own colour: a light tint, outlined in the colour itself. A circle on each
     * end, and a rounded square in the middle, a different shape because it moves the whole marker. [radius]
     * and [outline] are in photo pixels, so the caller can keep them a constant size on screen; [alpha] fades
     * them in and out. The middle handle of the marker the sheet is open on, [editing], is filled with the colour
     * itself, so it is clear which marker the sheet belongs to; so is [filledEnd], the end whose cap is being
     * picked, so it is clear which end the picker belongs to.
     */
    fun DrawScope.drawHandles(
        marker: Marker,
        radius: Float,
        outline: Float,
        alpha: Float,
        editing: Boolean = false,
        filledEnd: MarkerPart? = null,
    ) {
        val fill = lerp(marker.color, Color.White, HANDLE_TINT)
        val outlineStroke = Stroke(width = outline)
        for (end in listOf(MarkerPart.START, MarkerPart.END)) {
            val at = marker.handlePosition(end)
            drawCircle(if (end == filledEnd) marker.color else fill, radius, at, alpha)
            drawCircle(marker.color, radius, at, alpha, style = outlineStroke)
        }
        val middle = marker.handlePosition(MarkerPart.MIDDLE)
        val topLeft = middle - Offset(radius, radius)
        val size = Size(radius * 2f, radius * 2f)
        val corner = CornerRadius(radius * 0.4f)
        drawRoundRect(if (editing) marker.color else fill, topLeft, size, corner, alpha = alpha)
        drawRoundRect(marker.color, topLeft, size, corner, alpha = alpha, style = outlineStroke)
    }

    /**
     * How far [marker]'s label may reach from its line, in photo pixels, with a margin: an export pads each marker
     * by it ([exportExtent]), since [Marker.bounds] leaves labels out. It is the largest label a line this long can
     * have, whatever its text, drawn with no middle handle to clear, as an export draws it. Not covered: a label
     * held at its smallest size on a short line can be longer than the line, and reach past its ends.
     */
    fun labelReach(marker: Marker): Float {
        if (marker.length == 0f || marker.value.isEmpty()) return 0f
        val size = labelTextSize(marker.length, 0f, LABEL_MIN_SIZE * marker.unit, LABEL_MAX_SIZE * marker.unit)
        val lift = labelLift(marker.width, 0f, LABEL_GAP * marker.unit)
        return lift + size * (TEXT_HEIGHT + HALO_FRACTION) + EXPORT_MARGIN * marker.unit
    }

    private fun DrawScope.drawLabel(marker: Marker, handleReach: Float) {
        val length = marker.length
        if (length == 0f || marker.value.isEmpty()) return
        textPaint.textSize = MEASURE_SIZE
        val widthPerUnitSize = textPaint.measureText(marker.value) / MEASURE_SIZE
        textPaint.textSize =
            labelTextSize(length, widthPerUnitSize, LABEL_MIN_SIZE * marker.unit, LABEL_MAX_SIZE * marker.unit)
        val textWidth = textPaint.measureText(marker.value)
        val halo = textPaint.textSize * HALO_FRACTION
        // The text runs along this path, its letters' tops to the path's left. Upright, a line drawn the wrong way
        // round is read from its end; along the line, always from its start, so it may be upside down
        val reversed = marker.style.labelDirection == LabelDirection.UPRIGHT && !marker.readsAsDrawn
        val (from, to) = if (reversed) marker.end to marker.start else marker.start to marker.end
        textPath.rewind()
        textPath.moveTo(from.x, from.y)
        textPath.lineTo(to.x, to.y)
        // Whether the side asked for, as seen on the photo, is where the letters' tops point, or where their feet do
        val upright = reversed || marker.readsAsDrawn
        val overTops = (marker.style.labelSide == LabelSide.ABOVE) == upright
        // The text clears the line's edge or the middle handle, whichever reaches further; a small label clears
        // only part of the handle. Measured on the text itself: "<Value>" dips barely below its baseline, so it
        // sits nearer the line than a label with a "g" in it. Beyond the letters' tops, the baseline moves away
        // from the line (negative); beyond their feet, towards and past it (positive)
        textPaint.getTextBounds(marker.value, 0, marker.value.length, textBounds)
        val clearance = handleRoom(handleReach, textPaint.textSize)
        val lift = labelLift(marker.width, clearance, LABEL_GAP * marker.unit) + halo / 2f
        val baseline = if (overTops) -(lift + textBounds.bottom) else lift - textBounds.top
        val along = length / 2f - textWidth / 2f
        val canvas = drawContext.canvas.nativeCanvas
        // The halo first, a stroke round each letter, then the letters filled over it
        textPaint.style = Paint.Style.STROKE
        textPaint.strokeWidth = halo
        textPaint.color = haloColor(marker.color).toArgb()
        canvas.drawTextOnPath(marker.value, textPath, along, baseline, textPaint)
        textPaint.style = Paint.Style.FILL
        textPaint.color = marker.color.toArgb()
        canvas.drawTextOnPath(marker.value, textPath, along, baseline, textPaint)
    }

    private companion object {
        /** A dashed line's dash, and the gap after it, in line widths: 2012's 5 and 5 pixels on its 2-pixel line. */
        const val DASH = 2.5f

        /** A size to measure text at; widths scale with size, and tiny sizes measure poorly. */
        const val MEASURE_SIZE = 100f

        /**
         * The smallest label, in units (dp): 2012's 12 screen pixels, on a Pixel 10, at the same ratio to
         * the default width as before the unit existed.
         */
        const val LABEL_MIN_SIZE = 2f * MarkerDefaults.WIDTH

        /** The biggest label, in units (dp), so a long marker's label stops growing. */
        const val LABEL_MAX_SIZE = 20f

        /** The gap between the line's edge and the label, in units (dp): what was 1 screen pixel, as above. */
        const val LABEL_GAP = MarkerDefaults.WIDTH / 6f

        /** How far a handle's fill is from the marker's colour towards white. */
        const val HANDLE_TINT = 0.6f

        /** The halo's stroke, as a fraction of the text size; half of it shows outside each letter. */
        const val HALO_FRACTION = 0.18f

        /** A line of text's height, top of the tallest letter to the foot of the lowest, in text sizes, rounded up. */
        const val TEXT_HEIGHT = 1.25f

        /** The room an export leaves beyond a label, in units (dp). */
        const val EXPORT_MARGIN = 4f
    }
}

/**
 * Draws a cap [shape] in [color], its strokes [width] thick: on a marker, or on the sheet's cap icons, so the
 * icons show exactly what the photo will. Strokes join sharply, so an arrowhead's point stays a point.
 */
internal fun DrawScope.drawCap(shape: CapShape, color: Color, width: Float) {
    when (shape) {
        is CapShape.Dot -> drawCircle(color, shape.radius, shape.centre)
        is CapShape.Stroke -> drawPath(shape.points.toPath(), color, style = Stroke(width, join = StrokeJoin.Miter))
        is CapShape.Fill -> drawPath(shape.corners.toPath().apply { close() }, color)
    }
}

/**
 * Draws a cap [shape]'s outline in [color]: the cap grown by [outline] all round, for [drawCap] to draw over, so a
 * cap icon shows on a background its own colour would vanish into.
 */
internal fun DrawScope.drawCapOutline(shape: CapShape, color: Color, width: Float, outline: Float) {
    when (shape) {
        is CapShape.Dot -> drawCircle(color, shape.radius + outline, shape.centre)
        is CapShape.Stroke ->
            drawPath(shape.points.toPath(), color, style = Stroke(width + 2f * outline, join = StrokeJoin.Miter))
        is CapShape.Fill -> {
            val path = shape.corners.toPath().apply { close() }
            drawPath(path, color)
            drawPath(path, color, style = Stroke(2f * outline, join = StrokeJoin.Miter))
        }
    }
}

/** A path through these points, in order. */
private fun List<Offset>.toPath(): CapPath = CapPath().apply {
    moveTo(first().x, first().y)
    drop(1).forEach { lineTo(it.x, it.y) }
}

/**
 * The relative luminance at which black and white contrast equally with a colour (by WCAG's contrast ratio).
 * Above it, black contrasts more.
 */
private const val HALO_LUMINANCE_SPLIT = 0.179f

/** WCAG's contrast ratio between colours [a] and [b]: from 1, the same, to 21, black on white. */
internal fun contrast(a: Color, b: Color): Float {
    val lighter = maxOf(a.luminance(), b.luminance())
    val darker = minOf(a.luminance(), b.luminance())
    return (lighter + 0.05f) / (darker + 0.05f)
}

/** The halo round a label in [color]: black round a light colour, white round a dark one. */
internal fun haloColor(color: Color): Color =
    if (color.luminance() > HALO_LUMINANCE_SPLIT) Color.Black else Color.White
