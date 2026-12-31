package app.cribbagecoach.lessons

import app.cribbagecoach.ai.WinAnalyzer
import app.cribbagecoach.coach.Choice
import app.cribbagecoach.coach.Guide
import app.cribbagecoach.coach.costliest
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.viewFor
import kotlin.math.roundToInt

/** The last hand of a game, to play at the real table. The cards are chosen so that the toss decides who wins. */
class LastHand(
    /** Progress is saved under this, so it must not change. */
    val id: String,
    val title: String,
    /** Read before the toss: who deals, what the scores are, and what to ask yourself. */
    val intro: String,
    val dealer: Seat,
    val scores: PerSeat<Int>,
    hands: PerSeat<List<Card>>,
    starter: Card,
    /** The toss that wins the most games. */
    val best: Set<Card>,
    /** The toss that is worth the most points on average, but loses this hand. */
    val tempting: Set<Card>,
    /** Read afterwards: what there was to learn. */
    val takeaway: String,
) {
    /** The table before either player has tossed. */
    val start: GameState = GameEngine()
        .newGame(dealer, Guide.deckFor(hands[dealer.other], hands[dealer], starter))
        .withScores(scores)

    /** Whether somebody has won, or everything has been counted and nobody has. */
    fun isOver(game: GameState): Boolean =
        game.winner != null || game.phase == Phase.SHOW && game.nextCount == null

    /** Whether there is nothing left to try again: you won, or you lost without a costly choice. */
    fun isDone(game: GameState, choices: List<Choice>): Boolean =
        game.winner == Seat.YOU || choices.costliest().isEmpty()

    /** How it turned out, with your score first. */
    fun ending(game: GameState): String {
        val result = when (game.winner) {
            Seat.YOU -> "You won"
            Seat.COMPUTER -> "The computer won"
            null -> "Nobody has won yet"
        }
        return "$result, ${game.scores.you} to ${game.scores.computer}"
    }

    /**
     * How [yours], the best toss and the tempting one compare, with the best first. The coach goes by the
     * same chances. Working them out takes a moment, so keep this off the main thread.
     */
    fun odds(yours: Set<Card>): List<TossOdds> {
        val chances = WinAnalyzer.tosses(start.viewFor(Seat.YOU))
        return listOf(yours, best, tempting)
            // Which two of three kings go makes no difference. The ones you tossed are the ones to show.
            .distinctBy { toss -> toss.map { it.rank }.toSet() }
            .sortedByDescending { chances.getValue(it).win }
            .map { TossOdds(it, (chances.getValue(it).win * 100).roundToInt()) }
    }
}

/** How many games in 100 a toss [wins]. */
data class TossOdds(val toss: Set<Card>, val wins: Int)

/** The same table with these scores on the board. */
internal fun GameState.withScores(scores: PerSeat<Int>): GameState = copy(
    scores = scores,
    backPegs = PerSeat(scores.you - PEG_GAP, scores.computer - PEG_GAP),
)

/** How far a back peg trails the front one. Any gap will do, but without one it is hidden. */
private const val PEG_GAP = 5
