package net.pixelsystems.sudotape2.ui.editor

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

/**
 * Dictation Mode's ear: listens for one spoken value at a time, until a pause. Made, used and [destroy]ed on the main
 * thread, with the editor screen. Needs the microphone permission, which the caller checks first.
 *
 * **Which recogniser listens.** SudoTape asks the phone's on-device recogniser first, where there is one. If it lacks
 * the phone's language, or its language pack ([LANGUAGE_ERRORS]), SudoTape changes to the phone's ordinary recogniser
 * until the editor closes, and listens again. A phone having an on-device recogniser doesn't mean it has the
 * language: a Pixel 10 set to Canadian English answers with ERROR_LANGUAGE_UNAVAILABLE, and the ordinary one (Speech
 * Services by Google) does the work. That one also worked in airplane mode.
 *
 * **What that means for privacy.** The ordinary recogniser is a separate app, with its own permissions. It may send
 * what is said to its maker's servers, and SudoTape can't tell whether it does. SudoTape keeps no sound.
 *
 * To change it, at the lines marked below:
 * - ON-DEVICE ONLY: speech never goes to the ordinary recogniser. A phone without the on-device one, or without its
 *   language pack, can't dictate; its user is told no value was heard.
 * - ORDINARY ONLY: the on-device recogniser is never asked. Dictation works wherever the ordinary one does, on its
 *   terms.
 */
class ValueListener(private val context: Context) {

    // ORDINARY ONLY: make this false
    private var onDevice = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    private var recognizer: SpeechRecognizer? = null

    /** Starts listening, ending any listening before; [onHeard] gets the words heard, trimmed, or null for none. */
    fun listen(onHeard: (String?) -> Unit) {
        cancel()
        val recognizer = recognizer ?: create().also { recognizer = it }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle) {
                val heard = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
                onHeard(heard?.takeIf { it.isNotEmpty() })
            }

            override fun onError(error: Int) {
                // To read it: adb logcat -s SudoTape.Dictation
                Log.d(TAG, "error $error, on device $onDevice")
                // ON-DEVICE ONLY: remove this branch, keeping the else's onHeard(null); and see create()
                if (onDevice && error in LANGUAGE_ERRORS) {
                    onDevice = false
                    destroy()
                    listen(onHeard)
                } else {
                    onHeard(null)
                }
            }

            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        recognizer.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        )
    }

    /** Stops listening, if it is; nothing heard is reported. */
    fun cancel() {
        recognizer?.cancel()
    }

    fun destroy() {
        recognizer?.destroy()
        recognizer = null
    }

    // ON-DEVICE ONLY: never create the second. Asking for the first where there is none throws, so check
    // SpeechRecognizer.isOnDeviceRecognitionAvailable before listening
    private fun create(): SpeechRecognizer =
        if (onDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        else SpeechRecognizer.createSpeechRecognizer(context)

    private companion object {
        const val TAG = "SudoTape.Dictation"

        /** The on-device recogniser can't do the phone's language, or its language pack isn't on the phone. */
        val LANGUAGE_ERRORS =
            setOf(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
    }
}
