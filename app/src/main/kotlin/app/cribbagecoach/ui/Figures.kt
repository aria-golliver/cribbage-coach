package app.cribbagecoach.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.cribbagecoach.lessons.Figure
import app.cribbagecoach.rules.PegScorer
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.ui.theme.Palette

@Composable
fun FigureView(figure: Figure, modifier: Modifier = Modifier) {
    when (figure) {
        is Figure.Cards -> Captioned(figure.caption, modifier) {
            CardRow(figure.cards, starter = figure.starter, markOf = {
                if (it in figure.highlight) CardMark.HIGHLIGHTED else CardMark.NONE
            })
        }
        is Figure.Count -> CountBreakdown(figure.hand, figure.starter, figure.isCrib, modifier)
        is Figure.Play -> Captioned(figure.caption, modifier) { PlaySequence(figure.sequence) }
        is Figure.Board -> Captioned(figure.caption, modifier) {
            Board(
                scores = PerSeat(figure.you, figure.computer),
                backPegs = PerSeat(figure.youBefore, figure.computerBefore),
            )
        }
        is Figure.Table -> PointsTable(figure.rows, modifier)
    }
}

@Composable
private fun Captioned(caption: String?, modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        content()
        if (caption != null) {
            TableText(
                caption,
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.onTableSoft,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Cards as they were laid, with the count after each and what it pegged. */
@Composable
fun PlaySequence(sequence: List<PlayedCard>, modifier: Modifier = Modifier) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        sequence.forEachIndexed { i, played ->
            val soFar = sequence.take(i + 1).map { it.card }
            val points = PegScorer.score(soFar).sumOf { it.points }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (played.seat == Seat.YOU) "You" else "Computer",
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.peg(played.seat),
                )
                CardFace(played.card, 52.dp, Modifier.padding(vertical = 4.dp))
                Text("${soFar.sumOf { it.rank.value }}", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (points > 0) "+$points" else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = Palette.peg(played.seat),
                )
            }
        }
    }
}

@Composable
fun PointsTable(rows: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Paper(modifier) {
        rows.forEachIndexed { i, (what, worth) ->
            if (i > 0) HorizontalDivider(color = Palette.paperLine)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                PaperText(what, Modifier.weight(1f))
                PaperText(
                    worth,
                    Modifier.widthIn(max = 150.dp),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}
