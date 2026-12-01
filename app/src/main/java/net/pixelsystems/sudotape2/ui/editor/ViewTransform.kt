package net.pixelsystems.sudotape2.ui.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

/**
 * The one mapping between photo pixels and screen pixels: `screen = photo * scale + offset`.
 * The photo and every marker are drawn through it; nothing else keeps a copy (the 2012 lesson).
 */
data class ViewTransform(val scale: Float, val offset: Offset) {

    /** Where a point in photo pixels appears on screen. */
    fun toScreen(photo: Offset): Offset = photo * scale + offset

    /** The photo pixel under a point on screen. */
    fun toPhoto(screen: Offset): Offset = (screen - offset) / scale

    /**
     * This transform after a pinch step: zoomed by [zoom] about [centroid] and moved by [pan] (screen
     * pixels), with the scale kept within [minScale]..[maxScale].
     */
    fun pinched(centroid: Offset, pan: Offset, zoom: Float, minScale: Float, maxScale: Float): ViewTransform {
        val newScale = (scale * zoom).coerceIn(minScale, maxScale)
        val applied = newScale / scale
        return ViewTransform(newScale, (offset - centroid) * applied + centroid + pan)
    }

    /** This transform moved by [delta] screen pixels, at the same scale. */
    fun pannedBy(delta: Offset): ViewTransform = copy(offset = offset + delta)

    /**
     * This transform moved, at the same scale, just far enough that [content] (in photo pixels: the photo and
     * its markers) can't be lost from a view of [viewSize]. On each axis, at least half of the content stays in
     * view, or, when the content is bigger than the view, at least half of the view shows content: zoomed in, an
     * edge comes at most to the middle of the view.
     */
    fun keptOver(content: Rect, viewSize: Size): ViewTransform {
        val onScreen = Rect(toScreen(content.topLeft), toScreen(content.bottomRight))
        // How far to move content starting at [start], [length] long, to keep it over a view [view] long
        fun shift(start: Float, length: Float, view: Float): Float {
            val keep = minOf(length, view) / 2f
            return start.coerceIn(keep - length, view - keep) - start
        }
        return pannedBy(
            Offset(shift(onScreen.left, onScreen.width, viewSize.width), shift(onScreen.top, onScreen.height, viewSize.height))
        )
    }

    /**
     * True when, through this transform, too little of a photo of [photoSize] shows in a view of [viewSize] to
     * tell where you are: the part in view covers under a quarter of the view *and* is under a quarter of the
     * photo. Either alone is fine: zoomed out, the photo is small but all of it shows; zoomed far in, only a
     * speck of the photo shows but it fills the view.
     */
    fun showsLittleOf(photoSize: Size, viewSize: Size): Boolean {
        val photo = Rect(toScreen(Offset.Zero), toScreen(Offset(photoSize.width, photoSize.height)))
        val inView = photo.intersect(Rect(Offset.Zero, viewSize))
        val inViewArea = if (inView.isEmpty) 0f else inView.width * inView.height
        return inViewArea < LOST_FRACTION * viewSize.width * viewSize.height &&
            inViewArea < LOST_FRACTION * photo.width * photo.height
    }

    companion object {
        /** Under this share of the view and of the photo, the view is lost: [showsLittleOf]. */
        private const val LOST_FRACTION = 0.25f

        /**
         * Shows the whole photo of [photoSize], as large as fits in a view of [viewSize]: centred across, at the top.
         * Room left over goes below it, where the gesture bar covers part of it anyway and the marker sheet rises
         * from; centred, half of it sat between the top bar and the photo, looking wasted.
         */
        fun fit(photoSize: Size, viewSize: Size): ViewTransform {
            val scale = minOf(viewSize.width / photoSize.width, viewSize.height / photoSize.height)
            val offset = Offset((viewSize.width - photoSize.width * scale) / 2f, 0f)
            return ViewTransform(scale, offset)
        }
    }
}

/**
 * How far down to move the view, in screen pixels (negative is up), so that a point at height [y] shows in the
 * strip of the view left uncovered above a sheet, [strip] pixels tall from the view's top. A point already
 * [margin] or more inside the strip stays put; one outside it is brought to the strip's middle. A strip shorter
 * than [minStrip] is too small to show much (landscape with the keyboard up), so nothing moves.
 */
fun revealShift(y: Float, strip: Float, margin: Float, minStrip: Float): Float = when {
    strip < minStrip -> 0f
    y in margin..(strip - margin) -> 0f
    else -> strip / 2f - y
}
