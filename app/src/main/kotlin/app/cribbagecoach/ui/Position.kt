package app.cribbagecoach.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.ui.theme.Palette

/** A moment from a hand as the player saw it: who deals, what has been laid, and the cards to choose from. */
@Composable
fun Position(
    view: PlayerView,
    modifier: Modifier = Modifier,
    markOf: (Card) -> CardMark = { CardMark.NONE },
    onTap: ((Card) -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        val starter = view.starter
        if (starter != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Labelled("Starter") { CardFace(starter, 40.dp) }
                Column { for (fact in view.facts()) SmallPrint(fact) }
            }
            if (view.sequence.isNotEmpty()) PlaySequence(view.sequence)
        }
        CardRow(view.hand, slots = maxOf(view.hand.size, 4), maxCardWidth = 60.dp, markOf = markOf, onTap = onTap)
    }
}

/** What the player knew about the hand besides the cards in front of them. */
private fun PlayerView.facts(): List<String> = buildList {
    val cards = if (opponentCards == 1) "1 card" else "$opponentCards cards"
    add(
        when {
            opponentCards == 0 -> "The computer is out of cards."
            opponentSaidGo -> "The computer said go, with $cards left."
            else -> "The computer has $cards left."
        },
    )
    if (finished.isNotEmpty()) add("Laid before: ${finished.flatten().joinToString(" ") { it.card.toString() }}")
}

@Composable
fun SmallPrint(text: String) =
    TableText(text, style = MaterialTheme.typography.bodyMedium, color = Palette.onTableSoft)
