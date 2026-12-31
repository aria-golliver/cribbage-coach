package app.cribbagecoach.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.cribbagecoach.coach.Coach
import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.coach.TossAverage
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.session.afterTap
import app.cribbagecoach.session.layLabel
import app.cribbagecoach.session.workOut
import app.cribbagecoach.ui.theme.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.json.Json

/** A position to decide, and what the coach makes of the answer. It thinks while the player does. */
@Stable
class Decision(
    val view: PlayerView,
    private val scope: CoroutineScope,
    selected: List<Card> = emptyList(),
    feedback: Feedback? = null,
) {
    private val study = scope.workOut(Dispatchers.Default) { Coach.study(view) }

    private var isDecided by mutableStateOf(feedback != null)

    var selected by mutableStateOf(selected)
        private set

    /** Null until the player has decided. */
    var feedback: Feedback? by mutableStateOf(feedback)
        private set

    /** What the coach goes by, if it goes by averages. */
    var averages by mutableStateOf(emptyList<TossAverage>())
        private set

    init {
        scope.launch { averages = study.await().averages }
    }

    val canDecide: Boolean get() = !isDecided && selected.size == if (view.isToss) 2 else 1

    /** What the question is, and what the button does once cards are chosen. */
    val question: String
        get() = when {
            view.isToss -> "Which two do you toss?"
            view.sequence.isEmpty() -> "It's your lead. Which card do you play?"
            else -> "The count is ${view.count}. Which card do you play?"
        }
    val action: String
        get() = when {
            view.isToss -> "Toss these two"
            else -> selected.firstOrNull()?.let { layLabel(it, view.count) } ?: "Choose a card"
        }

    fun tap(card: Card) {
        if (isDecided) return
        selected = when {
            view.isToss -> selected.afterTap(card)
            card in selected -> emptyList()
            else -> listOf(card)
        }
    }

    fun decide(onAnswer: (Feedback) -> Unit) {
        if (!canDecide) return
        isDecided = true
        scope.launch {
            val answer = study.await().feedback(selected)
            feedback = answer
            onAnswer(answer)
        }
    }

    fun markOf(card: Card): CardMark = feedback?.let { markOf(card, selected, it.better) } ?: when {
        card in selected -> CardMark.SELECTED
        !view.isToss && card !in view.playable -> CardMark.FADED
        else -> CardMark.NONE
    }

    companion object {
        /** Keeps a decision, the answer and the comment on it while Android sets the screen up again. */
        fun saver(scope: CoroutineScope): Saver<Decision?, Any> = listSaver(
            save = { decision ->
                if (decision == null) emptyList()
                else listOf(
                    Json.encodeToString(PlayerView.serializer(), decision.view),
                    Json.encodeToString(cards, decision.selected),
                    Json.encodeToString(comment, decision.feedback),
                )
            },
            restore = { (view, selected, feedback) ->
                Decision(
                    Json.decodeFromString(PlayerView.serializer(), view),
                    scope,
                    Json.decodeFromString(cards, selected),
                    Json.decodeFromString(comment, feedback),
                )
            },
        )

        private val cards = ListSerializer(Card.serializer())
        private val comment = Feedback.serializer().nullable
    }
}

/** Tells the cards that were [chosen] from those of a [better] choice, of which there are none if it was a good one. */
fun markOf(card: Card, chosen: List<Card>, better: Set<Card>): CardMark = when {
    card in chosen && better.isEmpty() -> CardMark.GOOD_CHOICE
    card in chosen && card in better -> CardMark.BOTH
    card in chosen -> CardMark.YOURS
    card in better -> CardMark.BETTER
    else -> CardMark.NONE
}

/** The question, the table it is about, and in the question's place the coach's comment once it is answered. */
@Composable
fun DecisionView(decision: Decision, isFromGame: Boolean = false) {
    val view = decision.view
    val feedback = decision.feedback
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
        CoachSays(
            mood = when (feedback?.verdict) {
                null -> Mood.HAPPY
                Verdict.BEST -> Mood.CHEERING
                Verdict.FINE -> Mood.HAPPY
                Verdict.COSTLY -> Mood.SORRY
            },
            occasion = decision,
            paper = Modifier.announced(),
            beside = { Circumstances(view) },
        ) {
            if (feedback == null) {
                val origin = if (isFromGame) "This is from one of your games. " else ""
                PaperText(origin + decision.question, style = MaterialTheme.typography.bodyLarge)
            } else {
                Comment(feedback)
            }
        }
        Position(view, markOf = decision::markOf, onTap = if (feedback == null) decision::tap else null)
        if (feedback != null && decision.averages.isNotEmpty()) {
            Comparison(decision.averages, decision.selected.toSet())
        }
    }
}

/** The best few discards, and the one that was chosen, with what they average. */
@Composable
private fun Comparison(averages: List<TossAverage>, chosen: Set<Card>) {
    val yours = averages.first { it.toss.toSet() == chosen }
    val shown = (averages.take(3) + yours).distinct()
    Paper {
        PaperText("On average", style = MaterialTheme.typography.titleMedium)
        for (average in shown) {
            val name = "Toss ${average.toss.joinToString(" ")}" + if (average == yours) " (yours)" else ""
            Column(Modifier.fillMaxWidth()) {
                PaperText(name, fontWeight = FontWeight.Bold)
                PaperText(average.sum, color = Palette.inkSoft)
            }
        }
    }
}

/** What the coach makes of a choice. */
@Composable
fun Comment(feedback: Feedback) {
    PaperText(
        feedback.title,
        style = MaterialTheme.typography.titleMedium,
        color = if (feedback.verdict == Verdict.COSTLY) Palette.caution else Palette.good,
    )
    PaperText(feedback.text)
}

/** Who deals, and so which way a toss goes. */
fun whoseCrib(isDealer: Boolean): String =
    if (isDealer) "You deal, so it's your crib." else "The computer deals, so it's their crib."

/** Who deals and, once there is a score, what it is. */
@Composable
fun Circumstances(view: PlayerView) {
    Column {
        TableText(
            when {
                view.isToss -> whoseCrib(view.isDealer)
                view.isDealer -> "You deal."
                else -> "The computer deals."
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        if (view.score + view.opponentScore > 0) SmallPrint("You have ${view.score}, the computer has ${view.opponentScore}.")
    }
}
