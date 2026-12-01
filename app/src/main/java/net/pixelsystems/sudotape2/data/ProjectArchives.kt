package net.pixelsystems.sudotape2.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * ZIP archives of whole projects, made to share ([ProjectRepository.writeArchive]) and imported again ([import]). They are made in the app's
 * cache and never managed by the user: each share deletes the last one's archives first, since there is no telling
 * when the app they went to has finished reading them; Android also empties the cache when the phone runs short of
 * space. Send it and forget it.
 */
class ProjectArchives(private val context: Context, private val repository: ProjectRepository) {

    /**
     * One archive for each of [projects], "blue room.zip", made in place of the last share's, and the addresses to
     * share them by. Two projects of one name get "blue room (2).zip". Throws an IOException if one can't be made.
     */
    suspend fun forSharing(projects: List<Project>): List<Uri> = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, FOLDER)
        folder.deleteRecursively()
        folder.mkdirs()
        val used = mutableSetOf<String>()
        projects.map { project ->
            val base = archiveName(project.content.name)
            var name = base
            var copy = 2
            while (!used.add(name.lowercase())) name = "$base (${copy++})"
            val file = File(folder, "$name.zip")
            repository.writeArchive(project.id, file.outputStream())
            FileProvider.getUriForFile(context, context.filesAuthority, file)
        }
    }

    /**
     * Imports the project archive at [uri] (picked with *Import archive*, opened from another app, or shared to
     * SudoTape) as a new project ([ProjectRepository.importArchive]). Throws a [ProjectFileException] if it is not a
     * SudoTape project's archive, or another IOException if it can't be read.
     */
    suspend fun import(uri: Uri): Project {
        val input = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri) }
            ?: throw IOException("The archive at $uri can't be opened.")
        return repository.importArchive(input, System.currentTimeMillis())
    }

    private companion object {
        /** The cache folder archives wait in while they are shared; `res/xml/camera_paths.xml` lets it be read. */
        const val FOLDER = "shares"
    }
}
