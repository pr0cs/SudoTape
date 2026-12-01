package net.pixelsystems.sudotape2.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import net.pixelsystems.sudotape2.data.DefaultStyle
import net.pixelsystems.sudotape2.data.Dictation
import net.pixelsystems.sudotape2.data.TakenPhotos

/** What the Settings screen shows. */
data class SettingsState(
    /** The user has set a default marker style, so there is something to reset. */
    val hasDefaultStyle: Boolean = false,
    /** How many times the default has been reset; each one, the screen says so. */
    val resets: Int = 0,
    /** Photos taken in SudoTape are also kept in the gallery ([TakenPhotos.saveToGallery]). */
    val saveTakenToGallery: Boolean = false,
    /** New markers' values are dictated ([Dictation]). */
    val dictateNewValues: Boolean = false,
)

/**
 * Settings' logic: resetting the default marker style, whether taken photos are kept in the gallery too, and
 * whether new markers' values are dictated.
 */
class SettingsViewModel(
    private val defaultStyle: DefaultStyle,
    private val takenPhotos: TakenPhotos,
    private val dictation: Dictation,
) : ViewModel() {

    var state by mutableStateOf(SettingsState())
        private set

    init {
        viewModelScope.launch { defaultStyle.stored.collect { state = state.copy(hasDefaultStyle = it != null) } }
        viewModelScope.launch { takenPhotos.saveToGallery.collect { state = state.copy(saveTakenToGallery = it) } }
        viewModelScope.launch { dictation.on.collect { state = state.copy(dictateNewValues = it) } }
    }

    /** New markers' values are dictated from now on, or [on] false, typed. The screen has the microphone first. */
    fun setDictateNewValues(on: Boolean) {
        viewModelScope.launch { dictation.set(on) }
    }

    /** Photos taken from now on are kept in the gallery too, or [on] false, only in SudoTape. */
    fun setSaveTakenToGallery(on: Boolean) {
        viewModelScope.launch { takenPhotos.setSaveToGallery(on) }
    }

    /** New markers go back to the built-in style; markers already drawn keep theirs. */
    fun resetMarkerStyle() {
        viewModelScope.launch { defaultStyle.reset() }
        state = state.copy(resets = state.resets + 1)
    }
}
