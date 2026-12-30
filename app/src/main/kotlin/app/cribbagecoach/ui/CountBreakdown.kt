package app.cribbagecoach.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.HandScore
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.ShowItem
import app.cribbagecoach.rules.ShowKind
import app.cribbagecoach.ui.theme.Palette

/**
 * A hand with its count itemised the way it is said aloud, running total and all. Tapping a line
 * picks out the cards that make it.
 */
@Composable
fun CountBreakdown(
    hand: List<Card>,
    starter: Card,
    isCrib: Boolean,
    modifier: Modifier = Modifier,
    maxCardWidth: Dp = 60.dp,
) {
    val score = remember(hand, starter, isCrib) { HandScorer.score(hand, starter, isCrib) }
    var chosen by remember(score) { mutableStateOf<ShowItem?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardRow(hand.sortedWith(Card.ByRank), starter = starter, maxCardWidth = maxCardWidth, markOf = { card ->
            if (card in chosen?.cards.orEmpty()) CardMark.HIGHLIGHTED else CardMark.NONE
        })
        Paper { CountLines(score, chosen, onChoose = { chosen = if (it == chosen) null else it }) }
    }
}

@Composable
private fun CountLines(score: HandScore, chosen: ShowItem?, onChoose: (ShowItem) -> Unit) {
    if (score.items.isEmpty()) {
        PaperText("Nothing in this one.")
        return
    }
    var running = 0
    for (item in score.items) {
        running += item.points
        val shape = RoundedCornerShape(6.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (item == chosen) Palette.paperLine else Palette.paper)
                .clickable(onClickLabel = "Show these cards") { onChoose(item) }
                .heightIn(min = 36.dp)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PaperText(item.describe(), Modifier.weight(1f), fontWeight = FontWeight.Medium)
            PaperText(item.cards.joinToString(" "), textAlign = TextAlign.End)
            PaperText("+${item.points}", Modifier.width(32.dp), textAlign = TextAlign.End, color = Palette.inkSoft)
            PaperText("$running", Modifier.width(28.dp), textAlign = TextAlign.End, fontWeight = FontWeight.Bold)
        }
    }
    HorizontalDivider(color = Palette.paperLine)
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        Text("Total", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text("${score.total}", style = MaterialTheme.typography.titleMedium)
    }
}

fun ShowItem.describe(): String = when (kind) {
    ShowKind.FIFTEEN -> "Fifteen"
    ShowKind.PAIR -> when (cards.size) {
        2 -> "Pair"
        3 -> "Three of a kind"
        else -> "Four of a kind"
    }
    ShowKind.RUN -> "Run of ${cards.size}"
    ShowKind.FLUSH -> "Flush"
    ShowKind.NOBS -> "His nobs"
}
