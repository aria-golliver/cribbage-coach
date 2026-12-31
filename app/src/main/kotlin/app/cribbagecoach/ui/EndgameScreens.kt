package app.cribbagecoach.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.cribbagecoach.LevelGame
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.coach.costliest
import app.cribbagecoach.lessons.Endgame
import app.cribbagecoach.lessons.LastHand
import app.cribbagecoach.lessons.TossOdds
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val ENDGAME = "The endgame"
private const val CLOSING_GAME = "A close finish"

/** The level after the lessons: last hands to win, and then a game that is nearly over. */
@Composable
fun EndgameScreen(
    finished: Set<String>,
    onHand: (LastHand) -> Unit,
    onClosingGame: () -> Unit,
    onClose: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TopBar(ENDGAME, onClose)
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                CoachSays(Mood.HAPPY, Modifier.padding(bottom = 8.dp)) {
                    PaperText(
                        "Near 121, it matters less how many points you get than who gets there first. " +
                            "The first four are the last hand of a game, and in each, one toss gives you the best " +
                            "chance to win it.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            itemsIndexed(Endgame.hands, key = { _, hand -> hand.id }) { i, hand ->
                Entry(
                    hand.title,
                    "You have ${hand.scores.you}, the computer has ${hand.scores.computer}.",
                    number = i + 1,
                    isDone = hand.id in finished,
                    onClick = { onHand(hand) },
                )
            }
            item {
                Entry(
                    CLOSING_GAME,
                    "A real game that starts at 110 points each.",
                    number = Endgame.hands.size + 1,
                    isDone = LevelGame.CLOSING in finished,
                    onClick = onClosingGame,
                )
            }
        }
    }
}

/** One of the last hands at the real table. */
@Composable
fun LastHandScreen(
    hand: LastHand,
    game: LevelGame,
    onOver: () -> Unit,
    onScoring: () -> Unit,
    onClose: () -> Unit,
) {
    GameScreen(
        session = game.session,
        onScoring = onScoring,
        onSettings = null,
        onClose = onClose,
        opening = Remark(hand.title, hand.intro),
        isOver = hand::isOver,
    ) { MainButton(HOW_IT_WENT, onOver, Modifier.weight(1f)) }
}

@Composable
fun ClosingGameScreen(
    game: LevelGame,
    onReview: () -> Unit,
    onDone: () -> Unit,
    onScoring: () -> Unit,
    onClose: () -> Unit,
) {
    val opening = Remark(
        CLOSING_GAME,
        if (game.saved.game.phase == Phase.CUT_FOR_DEAL) {
            "This is a short game: you each need 11 points."
        } else {
            "Before you toss, work out who counts first and what each of you needs."
        },
    )
    GameScreen(
        session = game.session,
        onScoring = onScoring,
        onSettings = null,
        onClose = onClose,
        opening = opening.takeIf { game.toss == null },
    ) {
        SideButton(HOW_IT_WENT, onReview)
        MainButton("Done", onDone, Modifier.weight(1f))
    }
}

/** What there was to learn from a last hand, where it was lost, and how much the toss had to do with it. */
@Composable
fun OutcomeScreen(hand: LastHand, game: LevelGame, onAgain: () -> Unit, onNext: () -> Unit, onClose: () -> Unit) {
    val end = game.saved.game
    val choices = game.saved.choices
    val toss = game.toss ?: return
    // After a good toss, a hand can still be lost in the play.
    val slip = choices.costliest().firstOrNull()
        .takeIf { end.winner != Seat.YOU && toss.feedback.verdict != Verdict.COSTLY }
    val odds by produceState(emptyList<TossOdds>()) {
        value = withContext(Dispatchers.Default) { hand.odds(toss.cards.toSet()) }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(hand.title, onClose)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp, 0.dp, 16.dp, 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CoachSays(
                when (end.winner) {
                    Seat.YOU -> Mood.CHEERING
                    Seat.COMPUTER -> Mood.THINKING
                    null -> Mood.HAPPY
                },
                beside = { Text(hand.ending(end), style = MaterialTheme.typography.titleLarge) },
            ) { PaperText(hand.takeaway, style = MaterialTheme.typography.bodyLarge) }
            if (slip != null) LookBack("What cost you the most", slip)
            Heading("Your toss")
            Position(toss.view, markOf = { markOf(it, toss.cards, toss.feedback.better) })
            Paper {
                PaperText("Games you would win in 100", style = MaterialTheme.typography.titleMedium)
                PaperText("With these six cards, and all the others shuffled again each time.")
                for (each in odds) {
                    OddsBar(each, isBest = each == odds.first(), isYours = each.toss == toss.cards.toSet())
                }
            }
        }
        Row(Modifier.padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp)) {
            if (hand.isDone(end, choices)) {
                SideButton("Try again", onAgain)
                MainButton("Next", onNext, Modifier.weight(1f))
            } else {
                SideButton("Next", onNext)
                MainButton("Try again", onAgain, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun OddsBar(odds: TossOdds, isBest: Boolean, isYours: Boolean) {
    Column(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(4.dp)) {
        Row {
            PaperText(
                "Toss ${odds.toss.joinToString(" ")}" + if (isYours) " (yours)" else "",
                Modifier.weight(1f),
                fontWeight = FontWeight.Bold,
            )
            PaperText("${odds.wins}", fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().height(10.dp).background(Palette.paperLine, CircleShape)) {
            val color = if (isBest) Palette.good else Palette.outline
            Box(Modifier.fillMaxWidth(odds.wins / 100f).fillMaxHeight().background(color, CircleShape))
        }
    }
}
