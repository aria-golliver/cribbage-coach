package app.cribbagecoach.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.cribbagecoach.session.SECOND_TAP
import kotlinx.coroutines.delay

/** As far as a finger strays between two taps. The middles of two cards are much further apart. */
private val SAME_PLACE = 24.dp

/** What the guard against double taps has to be told. */
class DoubleTaps {
    /** Whether a second tap on what was just tapped means something. */
    var areMeant = false

    /** When a dialog last closed. It is a window of its own, so the guard never hears of the taps in it. */
    var dialogClosed = 0L
}

val LocalDoubleTaps = staticCompositionLocalOf { DoubleTaps() }

/** False at first, for buttons that come up where the player has just tapped, in case they tap again. */
@Composable
fun isReadyForTaps(): Boolean {
    var isReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SECOND_TAP)
        isReady = true
    }
    return isReady
}

/**
 * Drops the second half of a double tap, unless [taps] says that it is meant. The first half has often brought up
 * something else in the same place, which would be gone again before the player has seen it.
 */
fun Modifier.ignoringDoubleTaps(taps: DoubleTaps): Modifier = pointerInput(taps) {
    var last: PointerInputChange? = null
    awaitEachGesture {
        // The initial pass comes before anything on the page hears of the tap.
        val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
        val isSoonAfter = { time: Long -> down.uptimeMillis - time in 0..viewConfiguration.doubleTapTimeoutMillis }
        val isSecond = last?.let {
            isSoonAfter(it.uptimeMillis) && (down.position - it.position).getDistance() < SAME_PLACE.toPx()
        }
        if (isSoonAfter(taps.dialogClosed) || isSecond == true && !taps.areMeant) {
            down.consume()
        } else {
            taps.areMeant = false
            last = waitForUpOrCancellation(PointerEventPass.Initial)
        }
    }
}
