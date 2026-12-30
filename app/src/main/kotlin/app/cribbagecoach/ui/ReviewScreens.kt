package app.cribbagecoach.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cribbagecoach.coach.Choice
import app.cribbagecoach.review.GameRecord
import app.cribbagecoach.rules.Seat

/** How a finished game went: how many choices were as good as any, and the ones that cost the most. */
@Composable
fun ReviewScreen(game: GameRecord, onPractice: () -> Unit, onClose: () -> Unit) {
    val costliest = game.costliest
    Column(Modifier.fillMaxSize()) {
        TopBar(HOW_IT_WENT, onClose)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CoachSays(
                if (costliest.isEmpty()) Mood.CHEERING else Mood.HAPPY,
                beside = { Text(game.result(), style = MaterialTheme.typography.titleLarge) },
            ) { PaperText(game.summary(), style = MaterialTheme.typography.bodyLarge) }
            for (choice in costliest) LookBack(choice)
        }
        if (game.mistakes.isNotEmpty()) {
            Box(Modifier.padding(16.dp, 8.dp)) {
                MainButton("Practice your mistakes", onPractice, Modifier.fillMaxWidth())
            }
        }
    }
}

const val HOW_IT_WENT = "How it went"

/** One choice again: the table as it was, what was chosen, and what the coach made of it. */
@Composable
private fun LookBack(choice: Choice) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Hand ${choice.hand}",
            Modifier.padding(top = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        Circumstances(choice.view)
        Position(choice.view, markOf = { choice.feedback.markOf(it, choice.cards) })
        Paper {
            PaperText("You ${if (choice.view.starter == null) "tossed" else "played"} ${choice.cards.joinToString(" and ")}.")
            Comment(choice.feedback)
        }
    }
}

private fun GameRecord.result(): String =
    (if (winner == Seat.YOU) "You won" else "The computer won") + ", ${scores.you} to ${scores.computer}"

private fun GameRecord.summary(): String {
    val total = stood.size
    val sentences = buildList {
        when {
            total == 0 -> add("This game began in an older version of the app, which did not keep your choices.")
            asGoodAsAny == total -> add("All $total of your choices were as good as any.")
            else -> add("$asGoodAsAny of your $total choices were as good as any.")
        }
        when {
            asGoodAsAny == total -> Unit
            costliest.isEmpty() -> add("None of the others cost you much.")
            costliest.size == 1 -> add("This one cost you the most.")
            else -> add("These ${costliest.size} cost you the most.")
        }
        if (takenBack > 0) add(if (takenBack == 1) "You took one move back." else "You took $takenBack moves back.")
    }
    return sentences.joinToString(" ")
}

/** Every game that was kept, latest first. */
@Composable
fun PastGamesScreen(readAll: suspend () -> List<GameRecord>, onOpen: (GameRecord) -> Unit, onClose: () -> Unit) {
    val games by produceState<List<GameRecord>?>(null) { value = readAll() }
    Column(Modifier.fillMaxSize()) {
        TopBar(PAST_GAMES, onClose)
        // A list without any games in it would forget how far it was scrolled.
        val read = games ?: return@Column
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(read, key = { it.endedAt }) { game ->
                Entry(game.result(), dateOf(game.endedAt), onClick = { onOpen(game) })
            }
        }
    }
}

const val PAST_GAMES = "Past games"

@Composable
private fun dateOf(millis: Long): String = DateUtils.formatDateTime(
    LocalContext.current,
    millis,
    DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME,
)
