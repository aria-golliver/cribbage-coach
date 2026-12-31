package app.cribbagecoach.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.coach.Coach
import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.coach.isLate
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.session.workOut
import app.cribbagecoach.ui.theme.Palette
import java.util.Locale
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
    val isDiscard = view.starter == null

    private var isDecided by mutableStateOf(feedback != null)

    var selected by mutableStateOf(selected)
        private set

    /** Null until the player has decided. */
    var feedback: Feedback? by mutableStateOf(feedback)
        private set

    val canDecide: Boolean get() = !isDecided && selected.size == if (isDiscard) 2 else 1

    /** What the question is, and what the button does once cards are chosen. */
    val question: String
        get() = when {
            isDiscard -> "Which two do you toss?"
            view.sequence.isEmpty() -> "It's your lead. Which card do you play?"
            else -> "The count is ${view.count}. Which card do you play?"
        }
    val action: String
        get() = when {
            isDiscard -> "Toss these two"
            else -> selected.firstOrNull()?.let { "Play $it to make ${view.count + it.rank.value}" } ?: "Choose a card"
        }

    fun tap(card: Card) {
        if (isDecided) return
        selected = when {
            card in selected -> selected - card
            isDiscard -> selected.takeLast(1) + card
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

    fun markOf(card: Card): CardMark = feedback?.markOf(card, selected) ?: when {
        card in selected -> CardMark.SELECTED
        !isDiscard && card !in view.playable -> CardMark.FADED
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

/** Tells the cards that were [chosen] from those of a better choice, if there was one. */
fun Feedback.markOf(card: Card, chosen: List<Card>): CardMark = when {
    card in chosen && verdict == Verdict.BEST -> CardMark.GOOD_CHOICE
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
        // Late in a game the score has a say, and averages alone would tell a different story.
        if (feedback != null && decision.isDiscard && !view.isLate) {
            Comparison(view, decision.selected.toSet())
        }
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

/** Who deals and, once there is a score, what it is. */
@Composable
fun Circumstances(view: PlayerView) {
    Column {
        TableText(
            when {
                view.starter != null -> if (view.isDealer) "You deal." else "The computer deals."
                view.isDealer -> "You deal: it's your crib."
                else -> "The computer deals: it's their crib."
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        if (view.score + view.opponentScore > 0) SmallPrint("You have ${view.score}, the computer has ${view.opponentScore}.")
    }
}
