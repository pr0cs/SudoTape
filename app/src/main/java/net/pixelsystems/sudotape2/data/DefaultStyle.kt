package net.pixelsystems.sudotape2.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/**
 * The style new markers are drawn in. The user sets it from a marker ("make default") and resets it in Settings;
 * nothing else changes it, so editing a marker changes that marker alone. Kept in [store] as one key holding the
 * style as `project.json` stores a marker's, by the same code.
 */
class DefaultStyle(private val store: DataStore<Preferences>) {

    /** The style the user set, or null while none is set and new markers use the built-in [MarkerStyle]. */
    val stored: Flow<MarkerStyle?> = store.data.map { styleFromJson(it[KEY]) }

    /** New markers will look like [style]. */
    suspend fun set(style: MarkerStyle) {
        store.edit { it[KEY] = styleToJson(style) }
    }

    /** New markers go back to the built-in [MarkerStyle]. */
    suspend fun reset() {
        store.edit { it.remove(KEY) }
    }

    private companion object {
        val KEY = stringPreferencesKey("default_marker_style")
    }
}

/** The reader for the stored style: strict, like `project.json`'s, so a style it can't fully read counts as none. */
private val styleJson = Json

/** [style] as the JSON [DefaultStyle] stores: `project.json`'s `style` object. */
internal fun styleToJson(style: MarkerStyle): String =
    styleJson.encodeToString(StoredStyle.serializer(), style.toStored())

/**
 * The style [text] holds, or null if there is none, or it can't be read (damaged, or written by a newer app):
 * then new markers just use the built-in style.
 */
internal fun styleFromJson(text: String?): MarkerStyle? {
    if (text == null) return null
    return try {
        styleJson.decodeFromString(StoredStyle.serializer(), text).toStyle()
    } catch (e: IllegalArgumentException) {
        // SerializationException is one: not JSON, a field missing, or one it doesn't know
        null
    } catch (e: ProjectFileException) {
        // A colour that isn't #AARRGGBB
        null
    }
}
