package net.pixelsystems.sudotape2.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Dictation Mode's switch: when it is on, a new marker's value is spoken, not typed. The editor listens as soon as a
 * new marker is kept, and the words heard replace its value. Off unless the user turns it on in Settings, which
 * asks for the microphone first. The switch is kept in [store], beside the default style.
 */
class Dictation(private val store: DataStore<Preferences>) {

    /** New markers' values are dictated. */
    val on: Flow<Boolean> = store.data.map { it[DICTATE_NEW_VALUES] ?: false }

    suspend fun set(on: Boolean) {
        store.edit { it[DICTATE_NEW_VALUES] = on }
    }

    private companion object {
        val DICTATE_NEW_VALUES = booleanPreferencesKey("dictate_new_values")
    }
}
