package net.pixelsystems.sudotape2

import android.app.Application
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import java.io.File
import net.pixelsystems.sudotape2.data.ContentPhotoCopier
import net.pixelsystems.sudotape2.data.DefaultStyle
import net.pixelsystems.sudotape2.data.Dictation
import net.pixelsystems.sudotape2.data.PhotoDecoder
import net.pixelsystems.sudotape2.data.ProjectArchives
import net.pixelsystems.sudotape2.data.ProjectRepository
import net.pixelsystems.sudotape2.data.TakenPhotos
import net.pixelsystems.sudotape2.ui.components.Exporter
import net.pixelsystems.sudotape2.ui.components.Thumbnails

/**
 * Holds what the whole app shares, made once per process. The repository lives here and not in
 * [MainActivity], because the activity is made again on every rotation and every screen must use the one
 * repository: it runs reads and writes in order, and two would each keep their own order.
 */
class SudoTapeApplication : Application() {

    /** The one repository, passed by hand to the screens that need it (no dependency-injection library). */
    val repository: ProjectRepository by lazy {
        ProjectRepository(File(filesDir, "projects"), ContentPhotoCopier(contentResolver))
    }

    /** The grids' thumbnails, drawn from the repository's photos. */
    val thumbnails: Thumbnails by lazy { Thumbnails(repository, PhotoDecoder()) }

    /** Exports photos with their markers to the gallery. */
    val exporter: Exporter by lazy { Exporter(repository, PhotoDecoder(), contentResolver) }

    /** Where photos taken with Take photo are written, and whether they are also kept in the gallery. */
    val takenPhotos: TakenPhotos by lazy { TakenPhotos(this, settings) }

    /** Whole projects as ZIP archives, made to share. */
    val archives: ProjectArchives by lazy { ProjectArchives(this, repository) }

    /** The style new markers are drawn in, which the user sets and resets. */
    val defaultStyle: DefaultStyle by lazy { DefaultStyle(settings) }

    /** Whether new markers' values are dictated. */
    val dictation: Dictation by lazy { Dictation(settings) }
}

/** The app's settings, one DataStore file for the process (DataStore allows only one per file). */
private val Context.settings: DataStore<Preferences> by preferencesDataStore(name = "settings")
