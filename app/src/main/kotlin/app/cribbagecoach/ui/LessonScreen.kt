package app.cribbagecoach.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.cribbagecoach.lessons.CountStep
import app.cribbagecoach.lessons.DiscardStep
import app.cribbagecoach.lessons.FindStep
import app.cribbagecoach.lessons.Lesson
import app.cribbagecoach.lessons.LessonStep
import app.cribbagecoach.lessons.PlayStep
import app.cribbagecoach.lessons.QuizStep
import app.cribbagecoach.lessons.ReadStep
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.session.afterTap
import app.cribbagecoach.session.layLabel
import app.cribbagecoach.ui.theme.Palette

/** A lesson from its step number [start]. [onStep] is told which step the player goes on to. */
@Composable
fun LessonScreen(
    lesson: Lesson,
    start: Int,
    onStep: (Int) -> Unit,
    onFinished: () -> Unit,
    onClose: () -> Unit,
) {
    var index by rememberSaveable { mutableIntStateOf(start) }
    /** Steps before this one have been done, so going back does not mean doing them again. */
    var reached by rememberSaveable { mutableIntStateOf(start) }
    val step = lesson.steps[index]

    Column(Modifier.fillMaxSize()) {
        TopBar(lesson.title, onClose)
        Progress(index.toFloat() / lesson.steps.size)
        key(index) {
            Column(
                Modifier
                    .weight(1f)
                    // Has a screen reader say which step this is as soon as it appears.
                    .semantics { paneTitle = step.title }
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CoachSays(
                    Mood.HAPPY,
                    beside = {
                        Text(
                            step.title,
                            Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    },
                ) { PaperText(step.text, style = MaterialTheme.typography.bodyLarge) }
                StepBody(step, onSolved = { reached = maxOf(reached, index + 1) })
            }
        }
        // Two quick taps can both arrive before the next step is drawn. The second one then changes nothing.
        val here = index
        val isLast = here == lesson.steps.lastIndex
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (here > 0) SideButton("Back", { index = here - 1 })
            MainButton(
                if (isLast) "Finish" else "Next",
                onClick = {
                    reached = maxOf(reached, here + 1)
                    if (isLast) {
                        onFinished()
                    } else {
                        index = here + 1
                        onStep(here + 1)
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = step is ReadStep || reached > here,
            )
        }
    }
}

@Composable
private fun Progress(done: Float) = LinearProgressIndicator(
    progress = { done },
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clearAndSetSemantics {},
    trackColor = Palette.raised,
)

/** The end of a lesson. With [onGuidedGame], the thing to do now is to play a first game. */
@Composable
fun LessonDoneScreen(
    lesson: Lesson,
    next: String,
    onNext: () -> Unit,
    onGuidedGame: (() -> Unit)?,
    onClose: () -> Unit,
) {
    val full = Modifier.fillMaxWidth()
    Column(Modifier.fillMaxSize()) {
        TopBar(lesson.title, onClose)
        Progress(1f)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Standing(Pose.CHEERING, 120.dp, Modifier.align(Alignment.CenterHorizontally))
            Text(
                "Lesson done",
                full,
                style = MaterialTheme.typography.displaySmall,
                textAlign = TextAlign.Center,
            )
            TableText("You've finished \"${lesson.title}\".", full, textAlign = TextAlign.Center)
            if (onGuidedGame == null) {
                MainButton("Next: $next", onNext, full)
            } else {
                MainButton(GUIDED_GAME, onGuidedGame, full)
                SideButton("Next: $next", onNext, full)
            }
            SideButton("Back to all lessons", onClose, full)
        }
    }
}

@Composable
private fun StepBody(step: LessonStep, onSolved: () -> Unit) {
    when (step) {
        is ReadStep -> step.figure?.let { FigureView(it) }
        is FindStep -> Find(step, onSolved)
        is CountStep -> Count(step, onSolved)
        is DiscardStep -> Discard(step, onSolved)
        is PlayStep -> Play(step, onSolved)
        is QuizStep -> Quiz(step, onSolved)
    }
}

/** Stays up while the player chooses again, so it must not sound as if it were about the new choice. */
private const val MISSED = "That wasn't it"

/**
 * How an answer went. It comes into view by itself, and again for each new [occasion]. A wrong answer that can still
 * be put right gets something to think about.
 */
@Composable
private fun Reply(
    title: String,
    text: String,
    isRight: Boolean,
    mood: Mood = if (isRight) Mood.CHEERING else Mood.SORRY,
    occasion: Any? = null,
) {
    val place = remember { BringIntoViewRequester() }
    LaunchedEffect(occasion) { place.bringIntoView() }
    CoachSays(mood, Modifier.bringIntoViewRequester(place), occasion = occasion) {
        PaperText(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = if (isRight) Palette.good else Palette.caution,
        )
        PaperText(text)
    }
    Announcement(title, "$title $occasion")
    Announcement(text, "$text $occasion")
}

@Composable
private fun Find(step: FindStep, onSolved: () -> Unit) {
    var selected by rememberSaveable(stateSaver = CardsSaver) { mutableStateOf(emptyList()) }
    /** Which of the answers were found, in that order. */
    var found by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    /** The last answer that was not right. The reply to it stays until the next one, so that no card moves away. */
    var missed by rememberSaveable(stateSaver = CardsSaver) { mutableStateOf(emptyList()) }
    var isGivenAway by rememberSaveable { mutableStateOf(false) }
    val isSolved = found.size == step.answers.size

    CardRow(
        step.cards,
        starter = step.starter,
        markOf = { card ->
            when {
                isSolved && step.answers.size == 1 && card in step.answers.first() -> CardMark.ANSWER
                card in selected -> CardMark.SELECTED
                else -> CardMark.NONE
            }
        },
        onTap = { card: Card -> selected = if (card in selected) selected - card else selected + card }
            .takeIf { !isSolved },
    )
    if (step.answers.size > 1) {
        if (!isGivenAway) {
            TableText("Found ${found.size} of ${step.answers.size}", style = MaterialTheme.typography.titleMedium)
        }
        for (i in found) TableText(step.answers[i].sortedWith(Card.ByRank).joinToString(" "))
    }
    when {
        !isSolved -> {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MainButton(
                    "Check",
                    onClick = {
                        val answer = step.answers.indexOf(selected.toSet())
                        if (answer >= 0 && answer !in found) {
                            found = found + answer
                            selected = emptyList()
                            missed = emptyList()
                            if (found.size == step.answers.size) onSolved()
                        } else {
                            missed = selected
                        }
                    },
                    enabled = selected.isNotEmpty(),
                )
                if (missed.isNotEmpty()) {
                    SideButton("Show me", {
                        found = step.answers.indices.toList()
                        isGivenAway = true
                        selected = emptyList()
                        onSolved()
                    })
                }
            }
            // Below the buttons, so that they stay where they are.
            if (missed.isNotEmpty()) {
                val isRepeat = step.answers.indexOf(missed.toSet()) in found
                Reply(
                    if (isRepeat) "Already found" else MISSED,
                    if (isRepeat) "You have that one. Look for a different set." else step.hint,
                    isRight = false,
                    Mood.THINKING,
                    occasion = missed,
                )
            }
        }
        isGivenAway -> {
            val title = if (step.answers.size == 1) "Here it is" else "Here they are"
            Reply(title, step.success, isRight = true, Mood.HAPPY)
        }
        else -> Reply("That's it", step.success, isRight = true)
    }
}

@Composable
private fun Count(step: CountStep, onSolved: () -> Unit) {
    var guess by rememberSaveable { mutableStateOf<Int?>(null) }
    val total = remember { HandScorer.score(step.hand, step.starter, step.isCrib).total }
    when (val said = guess) {
        null -> {
            CardRow(step.hand, starter = step.starter)
            TableText("How many points in all, with the starter?")
            ScorePad({
                guess = it
                onSolved()
            })
        }
        else -> {
            Reply(
                if (said == total) "$total is right" else "You said $said. It's $total.",
                step.explanation,
                isRight = said == total,
            )
            CountBreakdown(step.hand, step.starter, step.isCrib)
        }
    }
}

@Composable
private fun Discard(step: DiscardStep, onSolved: () -> Unit) {
    var selected by rememberSaveable(stateSaver = CardsSaver) { mutableStateOf(emptyList()) }
    var isDone by rememberSaveable { mutableStateOf(false) }
    val isRight = selected.toSet() == step.best
    step.board?.let { FigureView(it) }
    TableText(whoseCrib(step.isDealer), color = Palette.onTableSoft)
    CardRow(
        step.hand,
        markOf = { card ->
            when {
                isDone -> markOf(card, selected, better = if (isRight) emptySet() else step.best)
                card in selected -> CardMark.SELECTED
                else -> CardMark.NONE
            }
        },
        onTap = { card: Card -> selected = selected.afterTap(card) }.takeIf { !isDone },
    )
    if (isDone) {
        val best = step.best.sortedWith(Card.ByRank).joinToString(" and ")
        Reply(if (isRight) "Good toss" else "Better: toss $best", step.explanation, isRight)
    } else {
        MainButton(
            "Toss these two",
            onClick = {
                isDone = true
                onSolved()
            },
            enabled = selected.size == 2,
        )
    }
}

@Composable
private fun Play(step: PlayStep, onSolved: () -> Unit) {
    var selected by rememberSaveable(stateSaver = CardSaver) { mutableStateOf(null) }
    /** The last answer that was not right. The reply to it stays until the next one, so that no card moves away. */
    var missed by rememberSaveable(stateSaver = CardSaver) { mutableStateOf(null) }
    var isDone by rememberSaveable { mutableStateOf(false) }
    val count = step.sequence.sumOf { it.card.rank.value }

    if (step.sequence.isEmpty()) {
        TableText("Nothing has been played yet. It's your lead.", color = Palette.onTableSoft)
    } else {
        PlaySequence(step.sequence)
        TableText("The count is $count.", style = MaterialTheme.typography.titleMedium)
    }
    TableText("Your cards", color = Palette.onTableSoft)
    CardRow(
        step.hand,
        slots = maxOf(step.hand.size, 4),
        markOf = { card ->
            when {
                card == selected -> if (isDone) CardMark.GOOD_CHOICE else CardMark.SELECTED
                isDone && card in step.answers -> CardMark.ANSWER
                else -> CardMark.NONE
            }
        },
        onTap = { card: Card -> selected = card }.takeIf { !isDone },
    )
    when {
        !isDone -> {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MainButton(
                    selected?.let { layLabel(it, count) } ?: "Choose a card",
                    onClick = {
                        if (selected in step.answers) {
                            isDone = true
                            onSolved()
                        } else {
                            missed = selected
                        }
                    },
                    enabled = selected != null,
                )
                if (missed != null) {
                    SideButton("Show me", {
                        selected = null
                        isDone = true
                        onSolved()
                    })
                }
            }
            // Below the buttons, so that they stay where they are.
            if (missed != null) Reply(MISSED, step.hint, isRight = false, Mood.THINKING, occasion = missed)
        }
        selected in step.answers -> Reply("Good play", step.explanation, isRight = true)
        else -> Reply("This is the one", step.explanation, isRight = true, Mood.HAPPY)
    }
}

@Composable
private fun Quiz(step: QuizStep, onSolved: () -> Unit) {
    var wrong by rememberSaveable { mutableStateOf(emptySet<Int>()) }
    var isDone by rememberSaveable { mutableStateOf(false) }
    step.figure?.let { FigureView(it) }
    step.options.forEachIndexed { i, option ->
        val isAnswer = isDone && i == step.answer
        Surface(
            onClick = {
                if (i == step.answer) {
                    isDone = true
                    onSolved()
                } else {
                    wrong = wrong + i
                }
            },
            modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
            enabled = !isDone && i !in wrong,
            shape = MaterialTheme.shapes.medium,
            color = if (isAnswer) Palette.action else Palette.raised,
            contentColor = when {
                isAnswer -> Palette.onAction
                i in wrong || isDone -> Palette.onTableSoft
                else -> Palette.onTable
            },
        ) {
            Text(option, Modifier.padding(16.dp, 14.dp), style = MaterialTheme.typography.bodyLarge)
        }
    }
    when {
        isDone -> Reply("That's right", step.explanation, isRight = true)
        wrong.isNotEmpty() ->
            Reply("Not quite", "Have another go.", isRight = false, Mood.THINKING, occasion = wrong)
    }
}

private val CardSaver = Saver<Card?, String>(save = { it?.code }, restore = Card::parse)

private val CardsSaver = listSaver<List<Card>, String>(
    save = { cards -> cards.map { it.code } },
    restore = { it.map(Card::parse) },
)
