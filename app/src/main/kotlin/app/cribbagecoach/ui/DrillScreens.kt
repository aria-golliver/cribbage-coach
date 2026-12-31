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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.lessons.Drills
import app.cribbagecoach.review.Question
import app.cribbagecoach.review.Round
import app.cribbagecoach.review.isRight
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.ui.theme.Palette
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
                val moveOn = {
                    drill = drills.nextCount()
                    guess = null
                }
                MainButton("Next hand", moveOn, Modifier.fillMaxWidth())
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
fun DiscardDrillScreen(onClose: () -> Unit) = DecisionDrill("Choose discards", { Drills().nextDiscard().view }, onClose)

@Composable
fun PlayDrillScreen(onClose: () -> Unit) = DecisionDrill("Choose a card to play", { Drills().nextPlay() }, onClose)

/** One position after another. */
@Composable
private fun DecisionDrill(title: String, nextPosition: () -> PlayerView, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var decision by remember { mutableStateOf<Decision?>(null) }
    var right by rememberSaveable { mutableIntStateOf(0) }
    var tried by rememberSaveable { mutableIntStateOf(0) }
    var search: Job? by remember { mutableStateOf(null) }
    fun moveOn() {
        // A second search would replace the hand that the first one has only just put up.
        if (search?.isActive == true) return
        search = scope.launch {
            // Finding a position worth asking about means analyzing several, which is too slow for the main thread.
            decision = Decision(withContext(Dispatchers.Default) { nextPosition() }, scope)
        }
    }
    LaunchedEffect(Unit) { moveOn() }

    key(decision) {
        DrillLayout(
            title = title,
            tally = if (tried == 0) null else "$right of $tried right",
            onClose = onClose,
            button = {
                DecisionButton(
                    decision,
                    onAnswer = {
                        tried++
                        if (it.isRight) right++
                    },
                    moveOn = "Next hand",
                    onMoveOn = ::moveOn,
                )
            },
        ) { decision?.let { DecisionView(it) } }
    }
}

/**
 * How long a comment is up before the button goes on from it. Without this pause, a double tap on the button that
 * gives the answer would skip the comment.
 */
private val SECOND_TAP = 400.milliseconds

/** Answers the question and then, once the coach has had its say, goes on to the next. */
@Composable
private fun DecisionButton(
    decision: Decision?,
    onAnswer: (Feedback) -> Unit,
    moveOn: String,
    onMoveOn: () -> Unit,
) {
    val full = Modifier.fillMaxWidth()
    if (decision?.feedback != null) {
        var canMoveOn by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(SECOND_TAP)
            canMoveOn = true
        }
        MainButton(moveOn, onMoveOn, full, enabled = canMoveOn)
    } else {
        MainButton(
            decision?.action.orEmpty(),
            onClick = { decision?.decide(onAnswer) },
            full,
            enabled = decision?.canDecide == true,
        )
    }
}

@Composable
fun TodaysFiveScreen(
    five: Round?,
    onStart: suspend () -> Unit,
    onAnswer: (Question, Feedback) -> Unit,
    onClose: () -> Unit,
) {
    if (five == null) {
        // Not only when the page is opened: it can stay open until the next day.
        LaunchedEffect(Unit) { onStart() }
        TopBar(TODAYS_FIVE, onClose)
    } else {
        val closing = "That was today's five. There will be five more tomorrow."
        key(five.day) { RoundScreen(TODAYS_FIVE, five, closing, onAnswer, onClose) }
    }
}

const val TODAYS_FIVE = "Today's five"

const val OWN_MISTAKES = "Your own mistakes"

/** What the button for today's five says about it. */
fun Round?.progress(): String = when {
    this == null || done == 0 -> "Five quick choices, new every day."
    next != null -> "$done of ${questions.size} done."
    else -> "Done for today, with $right of ${questions.size} right."
}

@Composable
fun MistakesScreen(mistakes: Round, onAnswer: (Question, Feedback) -> Unit, onClose: () -> Unit) {
    // What there is to learn changes with every answer, but not what there was to go through.
    var round by remember { mutableStateOf(mistakes) }
    RoundScreen(
        OWN_MISTAKES,
        round,
        "Each one comes back until you get it right twice in a row, on different days.",
        onAnswer = { question, feedback ->
            round = round.answered(question, feedback)
            onAnswer(question, feedback)
        },
        onClose,
    )
}

/** The questions of a [round] one at a time, and in the end how it went. */
@Composable
private fun RoundScreen(
    title: String,
    round: Round,
    closing: String,
    onAnswer: (Question, Feedback) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // A question that has been answered stays up until the player goes on.
    var question by remember { mutableStateOf(round.next) }
    key(question) {
        val current = question
        val decision = remember { current?.let { Decision(it.view, scope) } }
        DrillLayout(
            title = title,
            tally = current?.let { "${round.questions.indexOf(it) + 1} of ${round.questions.size}" },
            onClose = onClose,
            button = {
                if (current == null) {
                    MainButton("Done", onClose, Modifier.fillMaxWidth())
                } else {
                    DecisionButton(
                        decision,
                        onAnswer = { onAnswer(current, it) },
                        moveOn = "Next",
                        onMoveOn = { question = round.next },
                    )
                }
            },
        ) {
            if (current != null && decision != null) {
                DecisionView(decision, current.isFromGame)
            } else {
                Standing(
                    if (round.right * 2 >= round.done) Pose.CHEERING else Pose.COMFORTING,
                    120.dp,
                    Modifier.align(Alignment.CenterHorizontally),
                )
                Text(
                    "${round.right} of ${round.done} right",
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.displaySmall,
                    textAlign = TextAlign.Center,
                )
                TableText(closing, Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
        }
    }
}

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
