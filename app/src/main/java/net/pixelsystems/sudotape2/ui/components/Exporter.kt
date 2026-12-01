package net.pixelsystems.sudotape2.ui.components

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.pixelsystems.sudotape2.data.Marker
import net.pixelsystems.sudotape2.data.PhotoDecoder
import net.pixelsystems.sudotape2.data.Project
import net.pixelsystems.sudotape2.data.ProjectRepository
import net.pixelsystems.sudotape2.data.StoredPhoto
import net.pixelsystems.sudotape2.data.exportExtent

/** Why photos are being exported: to keep in the gallery, or to share as well (they are kept either way). */
enum class ExportFor { GALLERY, SHARE }

/**
 * Exports a photo with its markers drawn on, as a JPEG in the gallery's Pictures/[FOLDER], for sharing. It is
 * drawn with the same [MarkerPainter] as the editor, labels and all, and no handles. Markers reaching past the
 * photo grow the image to hold them ([exportExtent]); the area beyond the photo is black. The whole image is at
 * most [MAX_SIDE] on its long side, whatever the camera, so a big photo can't run the app out of memory.
 */
class Exporter(
    private val repository: ProjectRepository,
    private val decoder: PhotoDecoder,
    private val resolver: ContentResolver,
) {

    /**
     * Exports [photo] of [project] with [markers] on it as "[name].jpg", and returns where the gallery keeps it.
     * Throws an IOException if the photo can't be read or the image can't be written.
     */
    suspend fun export(project: Project, photo: StoredPhoto, markers: List<Marker>, name: String): Uri =
        withContext(Dispatchers.IO) {
            val image = draw(repository.photoFile(project, photo), markers)
            try {
                save(image, name)
            } finally {
                image.recycle()
            }
        }

    private fun draw(file: File, markers: List<Marker>): Bitmap {
        // Halved only while it stays at least as big as the export needs, so the export is never blurred by it;
        // in ordinary memory, so it can be drawn from here
        val decoded = decoder.decode(file, maxSide = 2 * MAX_SIDE, software = true)
        val source = decoded.image
        val painter = MarkerPainter()
        // In the original photo's pixels, which the markers are in
        val extent = exportExtent(decoded.size, markers, painter::labelReach)
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(extent.width, extent.height))
        val width = (extent.width * scale).roundToInt()
        val height = (extent.height * scale).roundToInt()
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        image.eraseColor(android.graphics.Color.BLACK)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image.asImageBitmap()), Size(width.toFloat(), height.toFloat())) {
            // From here on in the original photo's pixels, like the editor, with the extent's corner at the image's
            scale(scale, scale, pivot = Offset.Zero) {
                translate(-extent.left.toFloat(), -extent.top.toFloat()) {
                    drawImage(source, dstSize = decoded.size, filterQuality = FilterQuality.High)
                    markers.forEach { marker -> with(painter) { drawMarker(marker) } }
                }
            }
        }
        source.asAndroidBitmap().recycle()
        return image
    }

    /** Writes [image] into the gallery as "[name].jpg"; it shows there only once it is whole. */
    private fun save(image: Bitmap, name: String): Uri {
        val details = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(images, details) ?: throw IOException("The gallery wouldn't take \"$name\".")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("\"$name\" can't be written.")
            output.use { if (!image.compress(Bitmap.CompressFormat.JPEG, QUALITY, it)) throw IOException("\"$name\" can't be written.") }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: IOException) {
            // Nothing half-written is left in the gallery
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    companion object {
        /**
         * The gallery folder exports go in, under Pictures. Not plain "SudoTape": taken photos kept in the gallery
         * are in DCIM/SudoTape, and Google Photos shows device folders by name, so two albums would share it.
         */
        const val FOLDER = "SudoTape Exports"

        /**
         * The longest an export's long side may be, in pixels: sharp on any phone or laptop screen, small enough
         * to share, and a bounded amount of memory (a 50 MP photo at full size needed some 400 MB).
         */
        private const val MAX_SIDE = 2560

        /** JPEG quality: smaller than PNG and quick to write; nothing needs transparency, past the photo is black. */
        private const val QUALITY = 90
    }
}

/** Opens Android's share sheet on [uris], exported images, one or several ([shareFiles]). */
fun Context.shareImages(uris: List<Uri>) = shareFiles(uris, "image/jpeg")

/**
 * Opens Android's share sheet on [uris], files of [mimeType], one or several, with leave for the app chosen to read
 * them. Several go as one share, in this order. [title] says what is being sent, where the share sheet shows one.
 */
fun Context.shareFiles(uris: List<Uri>, mimeType: String, title: String? = null) {
    val send = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    send.setType(mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (title != null) send.putExtra(Intent.EXTRA_TITLE, title)
    startActivity(Intent.createChooser(send, title))
}
