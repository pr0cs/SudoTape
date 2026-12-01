package net.pixelsystems.sudotape2.data

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A project as it is stored: the `project.json` in the project's folder.
 *
 * Kept apart from [Marker], which uses Compose's [Offset] and [Color]: the file holds plain numbers and a hex
 * colour, so it reads well in a text editor and doesn't change shape when the app's model does.
 */
@Serializable
data class ProjectFile(
    /** The file format's version, so an app can tell a file it doesn't understand from a damaged one. */
    val format: Int = FORMAT,
    /** What the grid and the editor's title show; the user can rename it. */
    val name: String,
    /** When the project was created, in milliseconds since 1970; the grid sorts by it, newest first. */
    val createdAt: Long,
    /** The project's photos, in the order the project's grid shows them. */
    val photos: List<StoredPhoto> = emptyList(),
) {
    /** This project as `project.json` text. */
    fun toJson(): String = json.encodeToString(this)

    companion object {
        /** The format this app writes, and the newest it reads. */
        const val FORMAT = 1

        private val json = Json {
            prettyPrint = true
            // The format number is written even though it is a default, so every file says what it is
            encodeDefaults = true
        }

        /** Reads `project.json` [text]. Throws a [ProjectFileException] saying why, if it can't. */
        fun fromJson(text: String): ProjectFile {
            val file = try {
                json.decodeFromString<ProjectFile>(text)
            } catch (e: IllegalArgumentException) {
                // SerializationException is one: bad JSON, or a field missing or of the wrong type
                throw ProjectFileException("The project file is damaged: ${e.message}", e)
            }
            if (file.format > FORMAT) {
                throw ProjectFileException(
                    "The project was saved by a newer SudoTape (format ${file.format}).",
                    fromNewerApp = true,
                )
            }
            return file
        }
    }
}

/** One photo in a project, with the markers drawn on it. */
@Serializable
data class StoredPhoto(
    /** The photo copy's file name inside the project's folder. */
    val file: String,
    /** What the user called this photo, such as "Bedroom 2 window"; blank until they name it. */
    val name: String = "",
    val markers: List<StoredMarker> = emptyList(),
    /**
     * This copy is the only one: the photo was taken in SudoTape with *Save to the gallery* off. A picked or shared
     * photo's original stays where it came from, so deleting it here loses nothing; deleting this one does, and
     * the delete warning says so.
     */
    val onlyHere: Boolean = false,
)

/**
 * A [Marker] as stored: its points in photo pixels, and its [style] in units ([unit] photo pixels each), like the
 * marker itself. Fields added later need defaults, so files from before them still load; this reader refuses
 * fields it doesn't know, so a build from before them refuses a newer file rather than losing what it can't read.
 */
@Serializable
data class StoredMarker(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    /** Photo pixels per unit (dp) while the photo fit the view, when the marker was drawn: [Marker.unit]. */
    val unit: Float,
    val value: String,
    val style: StoredStyle,
)

/** A [MarkerStyle] as stored, its sizes in units, so it means the same on any photo. */
@Serializable
data class StoredStyle(
    /** `#AARRGGBB`. */
    val color: String,
    /** The line's width, in units. */
    val width: Float,
    val line: LineStyle,
    val startCap: EndCap,
    val endCap: EndCap,
    val labelSide: LabelSide,
    val labelDirection: LabelDirection,
)

/**
 * A project file that can't be read. An IOException, so callers catch it with the file errors around it.
 * [fromNewerApp]: it is whole, but was saved by a newer SudoTape, so the user can be told to update.
 */
class ProjectFileException(message: String, cause: Throwable? = null, val fromNewerApp: Boolean = false) :
    IOException(message, cause)

/** This marker as stored. Its [Marker.id] isn't: ids only tell markers apart while editing. */
fun Marker.toStored(): StoredMarker = StoredMarker(
    startX = start.x,
    startY = start.y,
    endX = end.x,
    endY = end.y,
    unit = unit,
    value = value,
    style = style.toStored(),
)

/** The marker this stores, given [id]. Throws a [ProjectFileException] if its colour isn't `#AARRGGBB`. */
fun StoredMarker.toMarker(id: Int): Marker = Marker(
    id = id,
    start = Offset(startX, startY),
    end = Offset(endX, endY),
    unit = unit,
    style = style.toStyle(),
    value = value,
)

/** This style as stored. */
fun MarkerStyle.toStored(): StoredStyle = StoredStyle(
    color = "#%08X".format(color.toArgb()),
    width = width,
    line = line,
    startCap = startCap,
    endCap = endCap,
    labelSide = labelSide,
    labelDirection = labelDirection,
)

/** The style this stores. Throws a [ProjectFileException] if its colour isn't `#AARRGGBB`. */
fun StoredStyle.toStyle(): MarkerStyle = MarkerStyle(
    color = parseColor(color),
    width = width,
    line = line,
    startCap = startCap,
    endCap = endCap,
    labelSide = labelSide,
    labelDirection = labelDirection,
)

private fun parseColor(text: String): Color {
    val argb = text.takeIf { it.length == 9 && it.startsWith('#') }?.substring(1)?.toLongOrNull(16)
        ?: throw ProjectFileException("A marker's colour \"$text\" isn't #AARRGGBB.")
    return Color(argb.toInt())
}
