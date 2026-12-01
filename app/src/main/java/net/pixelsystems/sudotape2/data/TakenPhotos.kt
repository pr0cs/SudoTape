package net.pixelsystems.sudotape2.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Where a photo taken with *Take photo* is written, by the phone's own camera app, before it is copied into a
 * project like any other photo: always a private file in the app's cache, removed once SudoTape is done with it.
 * With [saveToGallery] on, SudoTape then also puts a copy in the gallery's `DCIM/SudoTape`, an original like a
 * picked photo's; off (the default), the project's copy is the only one ([StoredPhoto.onlyHere]). The camera never
 * writes to the gallery itself: Android lets only SudoTape write a gallery photo SudoTape is still making
 * (tried, and the camera failed). The switch is kept in [store], beside the default style.
 */
class TakenPhotos(private val context: Context, private val store: DataStore<Preferences>) {

    /** Photos taken in SudoTape are also kept in the gallery. Off unless the user turns it on in Settings. */
    val saveToGallery: Flow<Boolean> = store.data.map { it[SAVE_TO_GALLERY] ?: false }

    suspend fun setSaveToGallery(on: Boolean) {
        store.edit { it[SAVE_TO_GALLERY] = on }
    }

    /** A new, empty private file for the camera to write the next photo to. */
    suspend fun newTarget(): Uri = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "$CAMERA_FOLDER/SudoTape_${System.currentTimeMillis()}.jpg")
        file.parentFile?.mkdirs()
        FileProvider.getUriForFile(context, context.filesAuthority, file)
    }

    /** A photo taken now will exist only in SudoTape once copied: the switch is off, so no gallery copy is made. */
    suspend fun keepsOnlyHere(): Boolean = !saveToGallery.first()

    /**
     * SudoTape is done with the photo at [target]: copied into a project, or not wanted for one (the name box
     * cancelled). With the switch on, a copy goes into the gallery first, where it stays either way; then the
     * private file is removed.
     */
    suspend fun release(target: Uri) = withContext(Dispatchers.IO) {
        if (saveToGallery.first()) copyToGallery(target)
        context.contentResolver.delete(target, null, null)
    }

    /** No photo was taken at [target] (the camera was cancelled): the empty file goes. */
    suspend fun discard(target: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.delete(target, null, null)
    }

    /** Copies the photo at [target], byte for byte, into the gallery's `DCIM/SudoTape`; it shows once it is whole. */
    private fun copyToGallery(target: Uri) {
        val resolver = context.contentResolver
        val details = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, target.lastPathSegment)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/$FOLDER")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val copy = resolver.insert(images, details) ?: throw IOException("The gallery wouldn't take a photo.")
        try {
            val input = resolver.openInputStream(target) ?: throw IOException("The photo taken can't be read.")
            val output = resolver.openOutputStream(copy) ?: throw IOException("The gallery's copy can't be written.")
            input.use { source -> output.use { source.copyTo(it) } }
            resolver.update(copy, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: IOException) {
            // Nothing half-written is left in the gallery
            resolver.delete(copy, null, null)
            throw e
        }
    }

    private companion object {
        val SAVE_TO_GALLERY = booleanPreferencesKey("save_taken_photos_to_gallery")

        /** The gallery album taken photos go in, under DCIM, when they are kept there. */
        const val FOLDER = "SudoTape"

        /** The private folder, in the app's cache, that taken photos wait in until copied. */
        const val CAMERA_FOLDER = "camera"
    }
}

/**
 * The address of SudoTape's `FileProvider` (the manifest's `provider`), which lets another app read or write one of
 * SudoTape's private files it is handed: a photo the camera writes, an archive being shared.
 */
internal val Context.filesAuthority: String get() = "$packageName.files"
