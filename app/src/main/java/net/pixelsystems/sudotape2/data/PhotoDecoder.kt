package net.pixelsystems.sudotape2.data

import android.graphics.ImageDecoder
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import java.io.File

/**
 * A photo ready to edit: [image] is a screen-sized copy standing in for the upright original of [size]
 * pixels. Markers use the original's pixels; the copy is stretched over them when drawn.
 */
class Photo(val image: ImageBitmap, val size: IntSize)

/** Reads a project's photo copies. */
class PhotoDecoder {

    /**
     * Decodes the photo in [file], turned upright (ImageDecoder applies the EXIF orientation), down-sampled
     * by halves until its long side is at most [maxSide]. With [software], the image is kept in ordinary memory,
     * not on the GPU, so a software canvas (an export's) can draw it. Throws an IOException if it can't be read.
     */
    fun decode(file: File, maxSide: Int = MAX_SIDE, software: Boolean = false): Photo {
        var sampleSize = 1
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val longSide = maxOf(info.size.width, info.size.height)
            while (longSide / sampleSize > maxSide) sampleSize *= 2
            decoder.setTargetSampleSize(sampleSize)
            if (software) decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        return Photo(bitmap.asImageBitmap(), IntSize(bitmap.width * sampleSize, bitmap.height * sampleSize))
    }

    private companion object {
        /** Big enough to stay sharp at moderate zoom, small enough to draw quickly. */
        const val MAX_SIDE = 4096
    }
}
