package app.cribbagecoach.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.cribbagecoach.review.Round
import app.cribbagecoach.rules.cardsOf

@Composable
fun HomeScreen(
    hasGame: Boolean,
    isNewPlayer: Boolean,
    knowsTheRules: Boolean,
    five: Round?,
    onContinue: () -> Unit,
    onNewGame: () -> Unit,
    onGuidedGame: () -> Unit,
    onFive: () -> Unit,
    onLearn: () -> Unit,
    onScoring: () -> Unit,
    onSettings: () -> Unit,
) {
    // Not saved: when the player comes back from another page, the question must not be waiting here.
    var isAsking by remember { mutableStateOf(false) }
    val startNew = { if (hasGame) isAsking = true else onNewGame() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Box(contentAlignment = Alignment.BottomCenter) {
            CardFan(Modifier.padding(bottom = 40.dp))
            Standing(Pose.HELLO, 104.dp)
        }
        Text(
            "Cribbage Coach",
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.displaySmall,
            textAlign = TextAlign.Center,
        )
        TableText(
            when {
                !isNewPlayer -> "First to 121."
                knowsTheRules -> "You know the rules. Now play your first game."
                else -> "New to cribbage? Start with the lessons, then play your first hand with every step explained."
            },
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        val full = Modifier.fillMaxWidth()
        when {
            hasGame -> {
                MainButton("Continue your game", onContinue, full)
                SideButton("Learn and practice", onLearn, full)
                SideButton("New game", startNew, full)
            }
            isNewPlayer && knowsTheRules -> {
                MainButton(GUIDED_GAME, onGuidedGame, full)
                SideButton("Learn and practice", onLearn, full)
                SideButton("New game", startNew, full)
            }
            isNewPlayer -> {
                MainButton("Learn to play", onLearn, full)
                SideButton("New game", startNew, full)
            }
            else -> {
                MainButton("New game", startNew, full)
                SideButton("Learn and practice", onLearn, full)
            }
        }
        if (!isNewPlayer) Entry(TODAYS_FIVE, five.progress(), onClick = onFive)
        Row(full, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SideButton("Scoring chart", onScoring, Modifier.weight(1f))
            SideButton("Settings", onSettings, Modifier.weight(1f))
        }
    }
    if (isAsking) {
        ReplaceGameDialog(onDismiss = { isAsking = false }) {
            isAsking = false
            onNewGame()
        }
    }
}

/** Checks before a new game takes the place of one in progress. */
@Composable
fun ReplaceGameDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val doubleTaps = LocalDoubleTaps.current
    DisposableEffect(doubleTaps) { onDispose { doubleTaps.dialogClosed = SystemClock.uptimeMillis() } }
    val isReady = isReadyForTaps()
    AlertDialog(
        onDismissRequest = { if (isReady) onDismiss() },
        title = { Text("Start a new game?") },
        text = { Text("The game you have in progress will be lost.") },
        confirmButton = { TextButton(onConfirm, enabled = isReady) { Text("Start new game") } },
        dismissButton = { TextButton(onDismiss, enabled = isReady) { Text("Keep playing") } },
    )
}

/** The perfect hand: three fives and a jack, with the fourth five to come. */
@Composable
private fun CardFan(modifier: Modifier) {
    Row(modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy((-34).dp)) {
        cardsOf("5C 5D 5S JH").forEachIndexed { i, card ->
            val turn = i - 1.5f
            CardFace(
                card,
                84.dp,
                Modifier.graphicsLayer {
                    rotationZ = turn * 9f
                    translationY = turn * turn * 5.dp.toPx()
                },
            )
        }
    }
}
