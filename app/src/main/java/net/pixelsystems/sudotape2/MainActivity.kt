package net.pixelsystems.sudotape2

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import net.pixelsystems.sudotape2.ui.SudoTapeApp
import net.pixelsystems.sudotape2.ui.theme.SudoTapeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as SudoTapeApplication
        setContent {
            SudoTapeTheme {
                SudoTapeApp(
                    app.repository,
                    app.thumbnails,
                    app.exporter,
                    app.defaultStyle,
                    app.takenPhotos,
                    app.archives,
                    app.dictation,
                    shared = sharedImages(intent),
                    archive = openedArchive(intent),
                    onFinish = ::finish,
                )
            }
        }
    }
}

/**
 * The images another app shared with SudoTape (the manifest accepts one or several), or none if it was opened
 * some other way. Each comes with leave to read it while this activity lives, so they are copied in before it
 * closes.
 */
private fun sharedImages(intent: Intent): List<Uri> {
    // A ZIP shared to SudoTape is a project archive, not photos: openedArchive takes it
    if (intent.type?.startsWith("image/") != true) return emptyList()
    return when (intent.action) {
        Intent.ACTION_SEND -> listOfNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> emptyList()
    }
}

/**
 * The project archive (a ZIP file) another app opened with SudoTape or shared to it, or null if it was opened some
 * other way. It comes with leave to read it while this activity lives, so it is imported before it closes.
 */
private fun openedArchive(intent: Intent): Uri? = when {
    intent.action == Intent.ACTION_VIEW -> intent.data
    intent.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") != true ->
        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
    else -> null
}
