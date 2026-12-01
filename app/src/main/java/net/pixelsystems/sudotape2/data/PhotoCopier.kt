package net.pixelsystems.sudotape2.data

import android.content.ContentResolver
import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.File
import java.io.IOException

/**
 * Copies a picked photo into a project's folder. An interface so [ProjectRepository] can be built in a unit
 * test, where Android's content resolver doesn't exist.
 */
fun interface PhotoCopier {
    /**
     * Copies the photo at [uri] into [folder] as [baseName] plus the extension of its type, and returns the
     * new file's name. Throws an IOException if the photo can't be read or written.
     */
    fun copy(uri: Uri, folder: File, baseName: String): String
}

/** Copies a photo's bytes exactly as they are, so the project keeps the original's full resolution. */
class ContentPhotoCopier(private val resolver: ContentResolver) : PhotoCopier {

    override fun copy(uri: Uri, folder: File, baseName: String): String {
        val extension = resolver.getType(uri)?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            ?: UNKNOWN_EXTENSION
        val name = "$baseName.$extension"
        val input = resolver.openInputStream(uri) ?: throw IOException("The photo at $uri can't be opened.")
        input.use { source -> File(folder, name).outputStream().use { source.copyTo(it) } }
        return name
    }

    private companion object {
        /** ImageDecoder reads a photo by its content, not its name, so an unknown type still opens. */
        const val UNKNOWN_EXTENSION = "img"
    }
}
