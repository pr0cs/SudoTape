package net.pixelsystems.sudotape2.data

import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * A project in storage. [id] is its folder's name and never changes, so renaming moves nothing; it isn't
 * written into [content] as well, so the folder and the file can't disagree about it.
 */
data class Project(val id: String, val content: ProjectFile)

/** An archive holds more than an import takes in. An IOException, so callers catch it with the file errors around it. */
class ArchiveTooBigException : IOException("The archive holds more than can be imported.")

/**
 * The app's projects, one folder each under [root]: `project.json`, a copy of each photo, and a `thumbnails`
 * folder the grids fill in.
 *
 * The suspending functions run on the repository's own background thread, **one at a time, in the order they
 * are called**, so a list asked for after a save sees that save, whichever screen asked. Failures are
 * IOExceptions, a [ProjectFileException] among them when a `project.json` can't be read.
 */
class ProjectRepository(private val root: File, private val copier: PhotoCopier) {

    private val lane = Dispatchers.IO.limitedParallelism(1)

    /** Every readable project, newest first. */
    suspend fun list(): List<Project> = withContext(lane) {
        val folders = root.listFiles { file -> file.isDirectory } ?: return@withContext emptyList()
        // todo: a damaged project is skipped, so it can't be seen or deleted; show it in the grid instead
        folders.mapNotNull { folder -> tryLoad(folder.name) }.sortedByDescending { it.content.createdAt }
    }

    /** The project in folder [id]. */
    suspend fun load(id: String): Project = withContext(lane) { loadNow(id) }

    /**
     * Writes [project]'s `project.json`. A save that has been asked for always finishes, even if the screen that
     * asked is closed meanwhile, since leaving is exactly when saves happen. The file is written beside the old
     * one and then moved over it, so an app stopped halfway through leaves the old file whole, never half a file.
     */
    suspend fun save(project: Project) = withContext(lane + NonCancellable) { saveNow(project) }

    /**
     * Creates a project called [name] at [createdAt] (milliseconds since 1970) holding copies of the photos
     * at [uris], in that order, and saves it; [onlyHere] marks them the only copies ([StoredPhoto.onlyHere]).
     * Nothing is left behind if a photo can't be copied.
     */
    suspend fun create(name: String, createdAt: Long, uris: List<Uri>, onlyHere: Boolean = false): Project =
        withContext(lane) {
            require(uris.isNotEmpty()) { "A project is created with at least one photo." }
            val folder = newFolder(createdAt)
            try {
                addPhotosNow(Project(folder.name, ProjectFile(name = name, createdAt = createdAt)), uris, onlyHere)
            } catch (e: IOException) {
                folder.deleteRecursively()
                throw e
            }
        }

    /**
     * Copies the photos at [uris] into project [id], after the ones it has, and saves it; [onlyHere] marks them the
     * only copies ([StoredPhoto.onlyHere]). The project is read afresh first, so a save just before (the editor's,
     * on leaving) is never lost.
     */
    suspend fun addPhotos(id: String, uris: List<Uri>, onlyHere: Boolean = false): Project = withContext(lane) {
        addPhotosNow(loadNow(id), uris, onlyHere)
    }

    /** Renames project [id] to [name] and saves it; like [addPhotos], it starts from the project as saved. */
    suspend fun rename(id: String, name: String): Project = withContext(lane + NonCancellable) {
        val project = loadNow(id)
        project.copy(content = project.content.copy(name = name)).also { saveNow(it) }
    }

    /** The copy of [photo] in [project]'s folder, for decoding. */
    fun photoFile(project: Project, photo: StoredPhoto): File = File(folderOf(project.id), photo.file)

    /**
     * Where [photo]'s thumbnail is kept; the file may not exist yet. A save that changes the photo's markers
     * deletes it, so it is drawn again with them.
     */
    fun thumbnailFile(project: Project, photo: StoredPhoto): File =
        File(folderOf(project.id), "$THUMBNAILS/${photo.file.substringBefore('.')}.webp")

    /** Names photo [file] of project [id] [name] and saves it, starting from the project as saved. */
    suspend fun renamePhoto(id: String, file: String, name: String): Project = withContext(lane + NonCancellable) {
        val project = loadNow(id)
        val photos = project.content.photos.map { if (it.file == file) it.copy(name = name) else it }
        project.copy(content = project.content.copy(photos = photos)).also { saveNow(it) }
    }

    /**
     * Writes [photo], its name and markers, into project [id] in place of the photo with its file name, and saves
     * it, starting from the project as saved: the editor's save. It changes only that photo, so photos added
     * meanwhile (shared in from another app while the editor was open) are kept. A photo deleted meanwhile is not
     * brought back; nothing is written then.
     */
    suspend fun savePhoto(id: String, photo: StoredPhoto) = withContext(lane + NonCancellable) {
        val project = loadNow(id)
        if (project.content.photos.none { it.file == photo.file }) return@withContext
        val photos = project.content.photos.map { if (it.file == photo.file) photo else it }
        saveNow(project.copy(content = project.content.copy(photos = photos)))
    }

    /**
     * Deletes photos [files] from project [id], with their copies and thumbnails, and saves it. A project left
     * with no photos is deleted whole, and the result is then null: only an empty project goes.
     */
    suspend fun deletePhotos(id: String, files: Set<String>): Project? = withContext(lane + NonCancellable) {
        val project = loadNow(id)
        val (deleted, kept) = project.content.photos.partition { it.file in files }
        if (kept.isEmpty()) {
            deleteNow(id)
            return@withContext null
        }
        val updated = project.copy(content = project.content.copy(photos = kept))
        // project.json first: stopped halfway, a photo file is left over, never a project naming a missing photo
        saveNow(updated)
        deleted.forEach { photo ->
            photoFile(project, photo).delete()
            thumbnailFile(project, photo).delete()
        }
        updated
    }

    /**
     * Writes project [id] to [output] as a ZIP archive, to share: a folder named after the project ([archiveName])
     * holding its `project.json` and its photo copies, in that order. Thumbnails are left out; they are drawn again
     * from the photos. It is read as saved, so the archive is what is on disk. [output] is closed when done.
     */
    suspend fun writeArchive(id: String, output: OutputStream) = withContext(lane) {
        val project = loadNow(id)
        val folder = archiveName(project.content.name)
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("$folder/$PROJECT_JSON"))
            projectJson(id).inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
            project.content.photos.forEach { photo ->
                zip.putNextEntry(ZipEntry("$folder/${photo.file}"))
                photoFile(project, photo).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Reads a project's ZIP archive from [input] ([writeArchive]'s) into a new project made at [createdAt], and
     * returns it: always a new one, a copy beside any it came from, never a merge. Its photos count as the only
     * copies ([StoredPhoto.onlyHere]): the archive they came from may be gone. [input] is closed when done.
     *
     * Checked before anything is kept: the archive must hold a `project.json` this app can read
     * ([ProjectFile.fromJson]) and every photo it names; otherwise it throws a [ProjectFileException] (saying so if
     * the project is from a newer SudoTape) and leaves nothing behind. Only files named by plain names are taken,
     * each by its name alone, so an archive's paths (`../`, folders) can't put a file anywhere but the new
     * project's folder; files `project.json` doesn't name are dropped.
     *
     * A small archive can unpack to something enormous, so what is unpacked is counted: past [maxBytes] in all, or
     * [maxEntries] entries, or when the phone would be left with under [KEEP_FREE], it throws an
     * [ArchiveTooBigException] and leaves nothing behind. The sizes an archive claims are not trusted.
     */
    suspend fun importArchive(
        input: InputStream,
        createdAt: Long,
        maxBytes: Long = MAX_IMPORT,
        maxEntries: Int = MAX_ENTRIES,
    ): Project = withContext(lane + NonCancellable) {
        val folder = newFolder(createdAt)
        try {
            var json: String? = null
            var left = minOf(maxBytes, folder.usableSpace - KEEP_FREE)
            var entries = 0
            ZipInputStream(input).use { zip ->
                generateSequence { zip.nextEntry }.forEach { entry ->
                    if (++entries > maxEntries) throw ArchiveTooBigException()
                    val name = entry.name.substringAfterLast('/').substringAfterLast('\\')
                    left -= when {
                        !entry.isDirectory && name == PROJECT_JSON && json == null -> {
                            val bytes = ByteArrayOutputStream()
                            copyAtMost(minOf(left, MAX_JSON), zip, bytes).also { json = bytes.toByteArray().decodeToString() }
                        }
                        !entry.isDirectory && isPlainFileName(name) ->
                            File(folder, name).outputStream().use { copyAtMost(left, zip, it) }
                        // Read all the same, to count it
                        else -> copyAtMost(left, zip, OutputStream.nullOutputStream())
                    }
                }
            }
            val content = ProjectFile.fromJson(json ?: throw ProjectFileException("The archive has no $PROJECT_JSON."))
            content.photos.forEach { photo ->
                if (!isPlainFileName(photo.file) || !File(folder, photo.file).isFile) {
                    throw ProjectFileException("The archive is missing the photo ${photo.file}.")
                }
            }
            val named = content.photos.map { it.file }.toSet()
            folder.listFiles()?.filter { it.name !in named }?.forEach { it.delete() }
            val photos = content.photos.map { it.copy(onlyHere = true) }
            Project(folder.name, content.copy(createdAt = createdAt, photos = photos)).also { saveNow(it) }
        } catch (e: Throwable) {
            // Whatever went wrong, nothing is left behind
            folder.deleteRecursively()
            throw e
        }
    }

    /** Copies [input] to [output], and says how many bytes that was; more than [most] is an [ArchiveTooBigException]. */
    private fun copyAtMost(most: Long, input: InputStream, output: OutputStream): Long {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var copied = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return copied
            copied += count
            if (copied > most) throw ArchiveTooBigException()
            output.write(buffer, 0, count)
        }
    }

    /** Deletes each project in [ids], with its photos. */
    suspend fun delete(ids: Collection<String>) = withContext(lane + NonCancellable) { ids.forEach { deleteNow(it) } }

    private fun deleteNow(id: String) {
        if (!folderOf(id).deleteRecursively()) throw IOException("Project $id couldn't be deleted.")
    }

    private fun loadNow(id: String): Project = Project(id, ProjectFile.fromJson(projectJson(id).readText()))

    private fun saveNow(project: Project) {
        val before = tryLoad(project.id)
        val file = projectJson(project.id)
        val partial = File(file.parentFile, "$PROJECT_JSON.partial")
        partial.writeText(project.content.toJson())
        Files.move(partial.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        if (before != null) deleteStaleThumbnails(before, project)
    }

    /** Deletes the thumbnail of each photo whose markers differ between [before] and [after]; a rename keeps them. */
    private fun deleteStaleThumbnails(before: Project, after: Project) {
        val markersBefore = before.content.photos.associate { it.file to it.markers }
        after.content.photos
            .filter { photo -> markersBefore[photo.file] != photo.markers }
            .forEach { photo -> thumbnailFile(after, photo).delete() }
    }

    private fun addPhotosNow(project: Project, uris: List<Uri>, onlyHere: Boolean): Project {
        val folder = folderOf(project.id)
        var next = nextPhotoNumber(project.content.photos)
        val added = uris.map { uri ->
            StoredPhoto(file = copier.copy(uri, folder, (next++).toString()), onlyHere = onlyHere)
        }
        val updated = project.copy(content = project.content.copy(photos = project.content.photos + added))
        saveNow(updated)
        return updated
    }

    private fun tryLoad(id: String): Project? = try {
        loadNow(id)
    } catch (e: IOException) {
        null
    }

    private fun folderOf(id: String) = File(root, id)

    private fun projectJson(id: String) = File(folderOf(id), PROJECT_JSON)

    /** A new, empty folder named by [createdAt]; counted up past one that exists, in case two share it. */
    private fun newFolder(createdAt: Long): File {
        root.mkdirs()
        var id = createdAt
        while (true) {
            val folder = folderOf(id.toString())
            if (folder.mkdir()) return folder
            if (!folder.exists()) throw IOException("A project folder couldn't be created in $root.")
            id++
        }
    }

    /** A name that is a file in the folder it is written to, and nothing else: no path, not a hidden file. */
    private fun isPlainFileName(name: String): Boolean =
        name.isNotBlank() && !name.startsWith('.') && '/' !in name && '\\' !in name && name != PROJECT_JSON

    /** Photos are named 1, 2, 3…: one more than the highest in use, so a new photo never takes a used name. */
    private fun nextPhotoNumber(photos: List<StoredPhoto>): Int =
        (photos.maxOfOrNull { it.file.substringBefore('.').toIntOrNull() ?: 0 } ?: 0) + 1

    private companion object {
        const val PROJECT_JSON = "project.json"
        const val THUMBNAILS = "thumbnails"

        /** The most an import unpacks, in bytes (8 GB): far more than any real project, so none is refused. */
        const val MAX_IMPORT = 8L * 1024 * 1024 * 1024

        /** The most an archive's `project.json` may hold, in bytes (16 MB): tens of thousands of markers. */
        const val MAX_JSON = 16L * 1024 * 1024

        /** The most files and folders an archive may hold. */
        const val MAX_ENTRIES = 10_000

        /** The space an import always leaves free on the phone, in bytes (500 MB). */
        const val KEEP_FREE = 500L * 1024 * 1024
    }
}
