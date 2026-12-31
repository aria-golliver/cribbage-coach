package app.cribbagecoach.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Less than half a card, so that two cards can be chosen as quickly as anyone likes. */
private val SAME_PLACE = 24.dp

/**
 * Drops the second half of a double tap. The first half has often brought up something else in the same place, which
 * would be gone again before the player has seen it.
 */
fun Modifier.ignoringDoubleTaps(): Modifier = pointerInput(Unit) {
    var last: PointerInputChange? = null
    awaitEachGesture {
        // The initial pass comes before anything on the page hears of the tap.
        val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
        val isSecond = last?.let {
            down.uptimeMillis - it.uptimeMillis < viewConfiguration.doubleTapTimeoutMillis &&
                (down.position - it.position).getDistance() < SAME_PLACE.toPx()
        }
        if (isSecond == true) down.consume() else last = waitForUpOrCancellation(PointerEventPass.Initial)
    }
}
