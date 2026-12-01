package net.pixelsystems.sudotape2.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The repository's files, in a temporary folder. Creating a project and adding photos need a picked photo's
 * Uri, which doesn't exist outside Android, so those are checked on the phone.
 */
class ProjectRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val root: File by lazy { temp.newFolder("projects") }
    private val repository by lazy {
        ProjectRepository(root) { _, _, _ -> error("No photos are copied in these tests.") }
    }

    /** A project folder as [ProjectRepository.create] would leave it, with stand-in files for [photos]. */
    private suspend fun saved(id: String, createdAt: Long, photos: List<String> = listOf("1.jpg")): Project {
        File(root, id).mkdir()
        val project = Project(id, ProjectFile(name = "Project $id", createdAt = createdAt, photos = photos.map { StoredPhoto(it) }))
        repository.save(project)
        return project
    }

    @Test
    fun aSavedProjectLoadsTheSame() = runBlocking {
        val project = saved("100", createdAt = 100L)
        assertEquals(project, repository.load("100"))
    }

    @Test
    fun savingAgainReplacesTheFileAndLeavesNothingBehind() = runBlocking {
        val project = saved("100", createdAt = 100L)
        val renamed = project.copy(content = project.content.copy(name = "Ground floor"))
        repository.save(renamed)
        assertEquals(renamed, repository.load("100"))
        assertEquals(listOf("project.json"), File(root, "100").list()!!.toList())
    }

    @Test
    fun savingAPhotoKeepsPhotosAddedSinceItsProjectWasRead() = runBlocking {
        // The editor read the project with one photo; a share then added a second
        val read = saved("100", createdAt = 100L)
        saved("100", createdAt = 100L, photos = listOf("1.jpg", "2.jpg"))
        val marker = StoredMarker(1f, 2f, 3f, 4f, unit = 2f, value = "1200", style = MarkerStyle().toStored())
        val edited = read.content.photos.single().copy(name = "Window", markers = listOf(marker))
        repository.savePhoto("100", edited)
        assertEquals(listOf(edited, StoredPhoto("2.jpg")), repository.load("100").content.photos)
    }

    @Test
    fun savingAPhotoDeletedMeanwhileDoesntBringItBack() = runBlocking {
        saved("100", createdAt = 100L, photos = listOf("2.jpg"))
        repository.savePhoto("100", StoredPhoto("1.jpg", name = "Gone"))
        assertEquals(listOf(StoredPhoto("2.jpg")), repository.load("100").content.photos)
    }

    @Test
    fun anArchiveHoldsTheProjectFileAndPhotosInAFolderNamedAfterIt() = runBlocking {
        saved("100", createdAt = 100L, photos = listOf("1.jpg", "2.jpg"))
        File(root, "100/1.jpg").writeText("one")
        File(root, "100/2.jpg").writeText("two")
        File(root, "100/thumbnails").mkdir()
        File(root, "100/thumbnails/1.webp").writeText("a thumbnail")
        val archive = ByteArrayOutputStream().also { repository.writeArchive("100", it) }.toByteArray()
        val entries = ZipInputStream(archive.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.map { it.name to zip.readBytes().decodeToString() }.toList()
        }
        // No thumbnails: they are drawn again from the photos
        assertEquals(listOf("Project 100/project.json", "Project 100/1.jpg", "Project 100/2.jpg"), entries.map { it.first })
        assertEquals(repository.load("100").content, ProjectFile.fromJson(entries[0].second))
        assertEquals("two", entries[2].second)
    }

    /** A ZIP archive of [entries], each a path and its text. */
    private fun zipOf(vararg entries: Pair<String, String>): ByteArray = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { zip ->
            entries.forEach { (path, text) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
    }.toByteArray()

    /** The `project.json` of a project called [name] with photos [files]. */
    private fun projectJson(name: String, vararg files: String, format: Int = ProjectFile.FORMAT) =
        ProjectFile(format = format, name = name, createdAt = 1L, photos = files.map { StoredPhoto(it) }).toJson()

    @Test
    fun aSharedProjectComesBackAsANewCopyWithItsPhotosAndMarkers() = runBlocking {
        saved("100", createdAt = 100L, photos = listOf("1.jpg"))
        val marker = StoredMarker(1f, 2f, 3f, 4f, unit = 2f, value = "1200", style = MarkerStyle().toStored())
        repository.savePhoto("100", StoredPhoto("1.jpg", name = "Window", markers = listOf(marker)))
        File(root, "100/1.jpg").writeText("the photo")
        val archive = ByteArrayOutputStream().also { repository.writeArchive("100", it) }.toByteArray()

        val copy = repository.importArchive(archive.inputStream(), createdAt = 500L)
        assertTrue(copy.id != "100")
        assertEquals("Project 100", copy.content.name)
        assertEquals(500L, copy.content.createdAt)
        // The same photo and markers, now counted as the only copy
        assertEquals(listOf(StoredPhoto("1.jpg", name = "Window", markers = listOf(marker), onlyHere = true)), copy.content.photos)
        assertEquals("the photo", File(root, "${copy.id}/1.jpg").readText())
        assertEquals(copy, repository.load(copy.id))
    }

    @Test
    fun anArchiveWithoutAProjectFileIsRefusedAndLeavesNothing() = runBlocking {
        val notAProject = zipOf("holiday/1.jpg" to "a photo")
        val refused = runCatching { repository.importArchive(notAProject.inputStream(), createdAt = 500L) }
        assertTrue(refused.exceptionOrNull() is ProjectFileException)
        assertEquals(emptyList<String>(), root.list()!!.toList())
    }

    @Test
    fun anArchiveMissingAPhotoItNamesIsRefused() = runBlocking {
        val incomplete = zipOf("p/project.json" to projectJson("p", "1.jpg", "2.jpg"), "p/1.jpg" to "one")
        assertTrue(runCatching { repository.importArchive(incomplete.inputStream(), 500L) }.exceptionOrNull() is ProjectFileException)
        assertEquals(emptyList<String>(), root.list()!!.toList())
    }

    @Test
    fun anArchiveFromANewerSudoTapeSaysSo() = runBlocking {
        val newer = zipOf("p/project.json" to projectJson("p", "1.jpg", format = ProjectFile.FORMAT + 1), "p/1.jpg" to "one")
        val refused = runCatching { repository.importArchive(newer.inputStream(), 500L) }.exceptionOrNull()
        assertTrue(refused is ProjectFileException && refused.fromNewerApp)
    }

    /** Imports [archive] under these limits, and checks it is refused as too big with nothing left behind. */
    private suspend fun assertTooBig(archive: ByteArray, maxBytes: Long = 100_000L, maxEntries: Int = 100) {
        val refused = runCatching { repository.importArchive(archive.inputStream(), 500L, maxBytes, maxEntries) }
        assertTrue("${refused.exceptionOrNull()}", refused.exceptionOrNull() is ArchiveTooBigException)
        assertEquals(emptyList<String>(), root.list()!!.toList())
    }

    @Test
    fun anArchiveThatUnpacksToTooMuchIsRefusedAndLeavesNothing() = runBlocking {
        val json = "p/project.json" to projectJson("p", "1.jpg", "2.jpg")
        // Zeros pack to almost nothing: it is what they unpack to that counts
        val bomb = zipOf(json, "p/1.jpg" to "0".repeat(200_000), "p/2.jpg" to "two")
        assertTrue(bomb.size < 2_000)
        assertTooBig(bomb)
        // Two photos that fit alone, but not together
        assertTooBig(zipOf(json, "p/1.jpg" to "0".repeat(60_000), "p/2.jpg" to "0".repeat(60_000)))
        // Files that would be dropped count too
        assertTooBig(zipOf(json, "p/.hidden" to "0".repeat(200_000)))
        // Every entry counts, however small
        assertTooBig(zipOf(json, "p/1.jpg" to "one", "p/2.jpg" to "two"), maxEntries = 2)
    }

    @Test
    fun anArchiveExactlyAtTheLimitsIsImported() = runBlocking {
        val json = projectJson("p", "1.jpg")
        val archive = zipOf("p/project.json" to json, "p/1.jpg" to "0".repeat(1_000))
        val copy = repository.importArchive(archive.inputStream(), 500L, maxBytes = json.length + 1_000L, maxEntries = 2)
        assertEquals(1_000L, File(root, "${copy.id}/1.jpg").length())
    }

    @Test
    fun anArchivesPathsCantPutAFileOutsideTheNewProject() = runBlocking {
        val crafted = zipOf(
            "p/project.json" to projectJson("p", "1.jpg"),
            "../../1.jpg" to "the photo",
            "../../../escaped.txt" to "should not be anywhere",
        )
        val copy = repository.importArchive(crafted.inputStream(), 500L)
        // Taken by its name alone, into the project's folder; a file project.json doesn't name is dropped
        assertEquals("the photo", File(root, "${copy.id}/1.jpg").readText())
        assertEquals(setOf("1.jpg", "project.json"), File(root, copy.id).list()!!.toSet())
        assertFalse(temp.root.walk().any { it.name == "escaped.txt" })
    }

    @Test
    fun anArchiveNameKeepsTheProjectsWordsAndDropsWhatFileNamesRefuse() {
        assertEquals("blue room, north", archiveName("blue room, north"))
        assertEquals("a_b_c", archiveName("a/b:c"))
        assertEquals("SudoTape project", archiveName(" .. "))
        assertEquals("Kitchen_ north wall", archiveName("Kitchen: north wall"))
        // Windows keeps these for devices, whatever the case and the extension
        assertEquals("Con_", archiveName("Con"))
        assertEquals("COM1_", archiveName("COM1"))
        assertEquals("Console", archiveName("Console"))
    }

    @Test
    fun theListIsNewestFirstAndSkipsWhatIsntAProject() = runBlocking {
        saved("100", createdAt = 100L)
        saved("300", createdAt = 300L)
        saved("200", createdAt = 200L)
        File(root, "damaged").mkdir()
        File(root, "damaged/project.json").writeText("{ not json")
        File(root, "stray.txt").writeText("not a folder")
        assertEquals(listOf("300", "200", "100"), repository.list().map { it.id })
    }

    @Test
    fun renamingStartsFromTheProjectAsSaved() = runBlocking {
        val project = saved("100", createdAt = 100L)
        val marker = StoredMarker(1f, 2f, 3f, 4f, unit = 2f, value = "1200", style = MarkerStyle().toStored())
        // The editor saves markers; then a screen still holding the old copy renames by id
        repository.save(project.copy(content = project.content.copy(photos = listOf(StoredPhoto("1.jpg", markers = listOf(marker))))))
        val renamed = repository.rename("100", "Ground floor")
        assertEquals("Ground floor", renamed.content.name)
        assertEquals(listOf(marker), repository.load("100").content.photos[0].markers)
    }

    @Test
    fun aThumbnailIsDeletedOnlyWhenItsMarkersChange() = runBlocking {
        val project = saved("100", createdAt = 100L)
        val photo = project.content.photos[0]
        val thumbnail = repository.thumbnailFile(project, photo).apply { parentFile!!.mkdirs(); writeText("jpeg") }

        val renamed = project.copy(content = project.content.copy(name = "Ground floor"))
        repository.save(renamed)
        assertTrue("a rename keeps the thumbnail", thumbnail.exists())

        val marker = StoredMarker(1f, 2f, 3f, 4f, unit = 2f, value = "1200", style = MarkerStyle().toStored())
        val marked = renamed.copy(content = renamed.content.copy(photos = listOf(photo.copy(markers = listOf(marker)))))
        repository.save(marked)
        assertFalse("new markers drop it", thumbnail.exists())
    }

    @Test
    fun deletedPhotosAreGoneWithTheirFiles() = runBlocking {
        saved("100", createdAt = 100L, photos = listOf("1.jpg", "2.jpg"))
        File(root, "100/1.jpg").writeText("photo")
        File(root, "100/2.jpg").writeText("photo")
        val left = repository.deletePhotos("100", setOf("1.jpg"))
        assertEquals(listOf("2.jpg"), left!!.content.photos.map { it.file })
        assertFalse(File(root, "100/1.jpg").exists())
        assertTrue(File(root, "100/2.jpg").exists())
    }

    @Test
    fun deletingTheLastPhotoDeletesTheProject() = runBlocking {
        saved("100", createdAt = 100L)
        assertNull(repository.deletePhotos("100", setOf("1.jpg")))
        assertFalse(File(root, "100").exists())
    }

    @Test
    fun deletedProjectsAreGoneWithTheirFolders() = runBlocking {
        saved("100", createdAt = 100L)
        saved("200", createdAt = 200L)
        repository.delete(listOf("100"))
        assertFalse(File(root, "100").exists())
        assertEquals(listOf("200"), repository.list().map { it.id })
    }
}
