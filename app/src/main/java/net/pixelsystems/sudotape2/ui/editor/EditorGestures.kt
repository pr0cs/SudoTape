package net.pixelsystems.sudotape2.ui.editor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.coroutines.cancellation.CancellationException

/** How a touch has been read so far. */
private enum class TouchPhase { UNDECIDED, STROKE, PINCH }

/**
 * The editor's touch rules, with no modes: two fingers always pan and zoom; one finger dragging draws, or
 * moves a marker by a showing handle; a tap on empty photo shows or hides the handles. A second finger
 * arriving mid-drag cancels the drag, so a pinch that starts a moment after the first finger never leaves a
 * stray line.
 */
fun Modifier.editorGestures(viewModel: EditorViewModel): Modifier = pointerInput(viewModel) {
    awaitEachGesture {
        val down = awaitFirstDown()
        var phase = TouchPhase.UNDECIDED
        try {
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) {
                    when (phase) {
                        TouchPhase.UNDECIDED -> viewModel.tap(down.position)
                        TouchPhase.STROKE -> viewModel.endStroke()
                        TouchPhase.PINCH -> Unit
                    }
                    break
                }
                if (pressed.size > 1 || phase == TouchPhase.PINCH) {
                    // Once two fingers have been down, nothing draws until every finger lifts
                    if (phase == TouchPhase.STROKE) viewModel.cancelStroke()
                    phase = TouchPhase.PINCH
                    if (pressed.size > 1) {
                        viewModel.pinch(event.calculateCentroid(), event.calculatePan(), event.calculateZoom())
                    }
                } else {
                    val finger = pressed.first()
                    val travelled = (finger.position - down.position).getDistance()
                    if (phase == TouchPhase.UNDECIDED && travelled > viewConfiguration.touchSlop) {
                        phase = TouchPhase.STROKE
                        viewModel.startStroke(down.position)
                    }
                    if (phase == TouchPhase.STROKE) viewModel.moveStroke(finger.position)
                }
                event.changes.forEach { it.consume() }
            }
        } catch (e: CancellationException) {
            if (phase == TouchPhase.STROKE) viewModel.cancelStroke()
            throw e
        }
    }
}
