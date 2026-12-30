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
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.lessons.DiscardDrill
import app.cribbagecoach.lessons.Drills
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.ui.theme.Palette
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
        when (val said = guess) {
            null -> {
                CoachSays(Mood.HAPPY, occasion = drill) {
                    PaperText(
                        if (drill.isCrib) {
                            "This one is a crib, so a flush needs all five cards. What is it worth?"
                        } else {
                            "What is this hand worth? The starter is on the right."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                CardRow(drill.hand, starter = drill.starter)
                ScorePad({
                    guess = it
                    tried++
                    if (it == total) right++
                })
            }
            else -> {
                val isRight = said == total
                CoachSays(if (isRight) Mood.CHEERING else Mood.SORRY) {
                    PaperText(
                        if (isRight) "$total is right" else "You said $said. It's $total.",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isRight) Palette.good else Palette.caution,
                    )
                }
                CountBreakdown(drill.hand, drill.starter, drill.isCrib)
            }
        }
    }
}

@Composable
fun DiscardDrillScreen(onClose: () -> Unit) {
    DecisionDrill("Choose discards", { Drills().nextDiscard().asView() }, onClose) { decision ->
        if (decision.feedback != null) Comparison(decision.view, decision.selected.toSet())
    }
}

@Composable
fun PlayDrillScreen(onClose: () -> Unit) {
    DecisionDrill("Choose a card to play", { Drills().nextPlay() }, onClose)
}

/** One position after another. */
@Composable
private fun DecisionDrill(
    title: String,
    nextPosition: () -> PlayerView,
    onClose: () -> Unit,
    extra: @Composable (Decision) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var decision by remember { mutableStateOf<Decision?>(null) }
    var right by rememberSaveable { mutableIntStateOf(0) }
    var tried by rememberSaveable { mutableIntStateOf(0) }
    // Finding a position worth asking about means analyzing several, which is too slow for the main thread.
    suspend fun moveOn() {
        decision = Decision(withContext(Dispatchers.Default) { nextPosition() }, scope)
    }
    LaunchedEffect(Unit) { moveOn() }

    DrillLayout(
        title = title,
        tally = if (tried == 0) null else "$right of $tried right",
        onClose = onClose,
        button = {
            val current = decision
            if (current?.feedback != null) {
                NextHandButton { scope.launch { moveOn() } }
            } else {
                MainButton(
                    current?.action.orEmpty(),
                    onClick = {
                        current?.decide { feedback ->
                            tried++
                            if (feedback.verdict == Verdict.BEST) right++
                        }
                    },
                    Modifier.fillMaxWidth(),
                    enabled = current?.canDecide == true,
                )
            }
        },
    ) {
        decision?.let { current -> DecisionView(current) { extra(current) } }
    }
}

/** The best few discards, and the one that was chosen, with what they average. */
@Composable
private fun Comparison(view: PlayerView, chosen: Set<Card>) {
    val options = remember(view) { DiscardAnalyzer.analyze(view.hand, view.isDealer) }
    val yours = options.first { it.toss.toSet() == chosen }
    val shown = (options.take(3) + yours).distinct()
    Paper {
        PaperText("On average", style = MaterialTheme.typography.titleMedium)
        for (option in shown) {
            val crib = (if (view.isDealer) "plus " else "minus ") + points(option.averageCrib)
            val name = "Toss ${option.toss.joinToString(" ")}" + if (option == yours) " (yours)" else ""
            Column(Modifier.fillMaxWidth()) {
                PaperText(name, fontWeight = FontWeight.Bold)
                PaperText(
                    "Hand ${points(option.averageHand)}, $crib for the crib, comes to ${points(option.net)}",
                    color = Palette.inkSoft,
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
            if (tally != null) Text(tally, Modifier.padding(end = 12.dp), color = Palette.onTableSoft)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
        Box(Modifier.padding(16.dp, 8.dp)) { button() }
    }
}
