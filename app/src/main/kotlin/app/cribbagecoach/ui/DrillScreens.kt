package app.cribbagecoach.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.ai.DiscardOption
import app.cribbagecoach.coach.Coach
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.lessons.DiscardDrill
import app.cribbagecoach.lessons.Drills
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.ui.theme.palette
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CountDrillScreen(onClose: () -> Unit) {
    val drills = remember { Drills() }
    var drill by remember { mutableStateOf(drills.nextCount()) }
    var guess by remember { mutableStateOf<Int?>(null) }
    var right by rememberSaveable { mutableIntStateOf(0) }
    var tried by rememberSaveable { mutableIntStateOf(0) }
    val total = remember(drill) { HandScorer.points(drill.hand, drill.starter, drill.isCrib) }

    DrillLayout(
        title = "Count hands",
        tally = if (tried == 0) null else "$right of $tried right",
        onClose = onClose,
        button = {
            if (guess != null) {
                NextHandButton {
                    drill = drills.nextCount()
                    guess = null
                }
            }
        },
    ) {
        FeltText(
            if (drill.isCrib) {
                "This one is a crib, so a flush needs all five cards. What is it worth?"
            } else {
                "What is this hand worth? The starter is on the right."
            },
        )
        when (val said = guess) {
            null -> {
                CardRow(drill.hand, starter = drill.starter)
                ScorePad({
                    guess = it
                    tried++
                    if (it == total) right++
                })
            }
            else -> {
                Text(
                    if (said == total) "$total is right" else "You said $said. It's $total.",
                    style = MaterialTheme.typography.titleLarge,
                )
                CountBreakdown(drill.hand, drill.starter, drill.isCrib)
            }
        }
    }
}

@Composable
fun DiscardDrillScreen(onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf<DiscardQuestion?>(null) }
    var selected by remember { mutableStateOf(emptyList<Card>()) }
    var isDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { question = nextDiscardQuestion() }

    DrillLayout(
        title = "Choose discards",
        tally = null,
        onClose = onClose,
        button = {
            if (isDone) {
                NextHandButton {
                    scope.launch {
                        question = nextDiscardQuestion()
                        selected = emptyList()
                        isDone = false
                    }
                }
            } else {
                MainButton("Toss these two", { isDone = true }, Modifier.fillMaxWidth(), enabled = selected.size == 2)
            }
        },
    ) {
        val (drill, options) = question ?: return@DrillLayout
        FeltText(if (drill.isDealer) "You deal: it's your crib." else "The computer deals: it's their crib.")
        CardRow(
            drill.hand,
            markOf = { card ->
                when {
                    isDone && card in options.first().toss -> CardMark.ANSWER
                    card in selected -> CardMark.SELECTED
                    else -> CardMark.NONE
                }
            },
            onTap = { card ->
                if (!isDone) selected = if (card in selected) selected - card else selected.takeLast(1) + card
            },
        )
        if (isDone) {
            val feedback = remember(drill) { Coach.discardFeedback(drill.asView(), selected) }
            Paper {
                PaperText(
                    feedback.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (feedback.verdict == Verdict.COSTLY) palette.caution else palette.good,
                )
                PaperText(feedback.text)
            }
            Comparison(options, selected.toSet(), drill.isDealer)
        }
    }
}

/** A practice hand and every way to toss from it, best first. */
private data class DiscardQuestion(val drill: DiscardDrill, val options: List<DiscardOption>)

/** Finding a hand worth asking about means analyzing several, which is too slow for the main thread. */
private suspend fun nextDiscardQuestion(): DiscardQuestion = withContext(Dispatchers.Default) {
    val drill = Drills().nextDiscard()
    DiscardQuestion(drill, DiscardAnalyzer.analyze(drill.hand, drill.isDealer))
}

/** The best few discards, and the one that was chosen, with what they average. */
@Composable
private fun Comparison(options: List<DiscardOption>, chosen: Set<Card>, isDealer: Boolean) {
    val yours = options.first { it.toss.toSet() == chosen }
    val shown = (options.take(3) + yours).distinct()
    Paper {
        PaperText("On average", style = MaterialTheme.typography.titleMedium)
        for (option in shown) {
            val crib = (if (isDealer) "plus " else "minus ") + points(option.averageCrib)
            val name = "Toss ${option.toss.joinToString(" ")}" + if (option == yours) " (yours)" else ""
            Column(Modifier.fillMaxWidth()) {
                PaperText(name, fontWeight = FontWeight.Bold)
                PaperText(
                    "Hand ${points(option.averageHand)}, $crib for the crib, comes to ${points(option.net)}",
                    color = palette.inkSoft,
                )
            }
        }
    }
}

private fun points(average: Double): String = String.format(Locale.getDefault(), "%.1f", average)

private fun DiscardDrill.asView() = PlayerView(
    seat = Seat.YOU,
    isDealer = isDealer,
    score = 0,
    opponentScore = 0,
    hand = hand,
    tossed = emptyList(),
    starter = null,
    sequence = emptyList(),
    finished = emptyList(),
    opponentCards = 6,
    opponentSaidGo = false,
)

@Composable
private fun NextHandButton(onClick: () -> Unit) = MainButton("Next hand", onClick, Modifier.fillMaxWidth())

@Composable
private fun DrillLayout(
    title: String,
    tally: String?,
    onClose: () -> Unit,
    button: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TopBar(title, onClose) {
            if (tally != null) Text(tally, Modifier.padding(end = 12.dp), color = palette.onTableSoft)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
        Box(Modifier.padding(16.dp, 8.dp)) { button() }
    }
}
