package net.pixelsystems.sudotape2.ui.components

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.pixelsystems.sudotape2.data.PhotoDecoder
import net.pixelsystems.sudotape2.data.Project
import net.pixelsystems.sudotape2.data.ProjectRepository
import net.pixelsystems.sudotape2.data.StoredPhoto
import net.pixelsystems.sudotape2.data.thumbnailWindow
import net.pixelsystems.sudotape2.data.toMarker

/**
 * Small pictures of a project's photos with their markers drawn on, for the grids: [WIDTH] by [HEIGHT], the
 * grid tiles' 4:3. Each is kept as a file, drawn the first time it is asked for, and drawn again after its
 * markers change (the repository deletes the old one then).
 *
 * A thumbnail shows the part of the photo around its markers ([thumbnailWindow]), so a marker near an edge isn't
 * cropped away; markers spread too far apart leave transparent bars, which show the tile's own background.
 * Markers are drawn without labels and never thinner than [MIN_LINE], so they stay visible at this size.
 */
class Thumbnails(private val repository: ProjectRepository, private val decoder: PhotoDecoder) {

    /** [photo]'s thumbnail, read from its file or drawn and written first; null if the photo can't be read. */
    suspend fun of(project: Project, photo: StoredPhoto): ImageBitmap? = withContext(Dispatchers.IO) {
        val file = repository.thumbnailFile(project, photo)
        read(file) ?: try {
            draw(project, photo).also { write(it, file) }
        } catch (e: IOException) {
            null
        }
    }

    /** The thumbnail in [file], or null if there isn't one or it can't be read (it is then drawn again). */
    private fun read(file: File): ImageBitmap? {
        if (!file.exists()) return null
        return try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)).asImageBitmap()
        } catch (e: IOException) {
            null
        }
    }

    private fun draw(project: Project, photo: StoredPhoto): ImageBitmap {
        // Twice the thumbnail's size, so a window on part of the photo is still sharp
        val decoded = decoder.decode(repository.photoFile(project, photo), maxSide = 2 * WIDTH)
        // The decoder's bitmap may live on the GPU, which can't be drawn from here; this copy can
        val source = decoded.image.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false).asImageBitmap()
        val markers = photo.markers.mapIndexed { index, marker -> marker.toMarker(id = index + 1) }
        val photoSize = decoded.size.toSize()
        val window = thumbnailWindow(photoSize, WIDTH.toFloat() / HEIGHT, markers, PADDING * photoSize.minDimension)
        val scale = WIDTH / window.width
        val painter = MarkerPainter()

        val image = ImageBitmap(WIDTH, HEIGHT)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(WIDTH.toFloat(), HEIGHT.toFloat())) {
            // From here on in the original photo's pixels, like the editor, with the window at the thumbnail's corner
            scale(scale, scale, pivot = Offset.Zero) {
                translate(-window.left, -window.top) {
                    drawImage(source, dstSize = decoded.size)
                    markers.forEach { marker ->
                        val visible = marker.withWidth(maxOf(marker.width, MIN_LINE / scale))
                        with(painter) { drawMarker(visible, label = false) }
                    }
                }
            }
        }
        return image
    }

    private fun write(image: ImageBitmap, file: File) {
        file.parentFile?.mkdirs()
        // WebP, not JPEG: it keeps the bars transparent
        file.outputStream().use { image.asAndroidBitmap().compress(Bitmap.CompressFormat.WEBP_LOSSY, QUALITY, it) }
    }

    private companion object {
        /** A thumbnail's size in pixels: about a grid tile's width on a phone, in the tiles' 4:3. */
        const val WIDTH = 640
        const val HEIGHT = 480

        /** The room left around the markers, as a fraction of the photo's shorter side. */
        const val PADDING = 0.04f

        /** The thinnest a marker's line may be on a thumbnail, in its pixels. */
        const val MIN_LINE = 3f

        const val QUALITY = 85
    }
}
