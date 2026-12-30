package app.cribbagecoach.ai

import app.cribbagecoach.coach.computerPlayers
import app.cribbagecoach.coach.stepsFrom
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameEvent
import app.cribbagecoach.rules.Seat
import java.util.stream.IntStream
import kotlin.random.Random

/** The dealer's chance of winning, by the dealer's score and then the other player's. */
typealias DealerWins = Array<DoubleArray>

/** Works out the chance of winning at every pair of scores from hands between two Standard computers. */
object WinSimulation {
    private val Dealer = Seat.COMPUTER

    /**
     * Plays [deals] hands and lays each of them over every pair of scores. A hand that does not end the
     * game leads to higher scores with the deal passed on, so this starts from the highest and works back.
     */
    fun run(deals: Int, seed: Int): DealerWins {
        val hands = IntStream.range(seed, seed + deals).parallel().mapToObj(::pointsInOrder).toList()
        val wins = DealerWins(GAME_POINTS) { DoubleArray(GAME_POINTS) }
        for (total in 2 * (GAME_POINTS - 1) downTo 0) {
            IntStream.range(0, GAME_POINTS).filter { total - it in 0 until GAME_POINTS }.parallel().forEach { dealer ->
                wins[dealer][total - dealer] = hands.sumOf { result(it, dealer, total - dealer, wins) } / deals
            }
        }
        return wins
    }

    /** Everything scored in one hand as it came, above zero for the dealer and below zero for the other player. */
    private fun pointsInOrder(seed: Int): IntArray {
        val random = Random(seed)
        val engine = GameEngine(random)
        val players = computerPlayers(random)
        fun signed(seat: Seat, points: Int) = if (seat == Dealer) points else -points
        return engine.stepsFrom(engine.newGame(Dealer, FullDeck.shuffled(random)), players, players)
            .flatMap { it.events }
            .takeWhile { it !is GameEvent.Dealt }
            .mapNotNull { event ->
                when (event) {
                    is GameEvent.Pegged -> signed(event.seat, event.points)
                    is GameEvent.HandCounted -> signed(event.hand.owner, event.hand.score.total)
                    else -> null
                }
            }
            .toList().toIntArray()
    }

    /** What a hand is worth to the dealer from these scores: 1 if it wins the game and 0 if it loses it. */
    private fun result(points: IntArray, dealerScore: Int, otherScore: Int, wins: DealerWins): Double {
        var dealer = dealerScore
        var other = otherScore
        for (scored in points) {
            if (scored > 0) dealer += scored else other -= scored
            if (dealer >= GAME_POINTS) return 1.0
            if (other >= GAME_POINTS) return 0.0
        }
        return 1 - wins[other][dealer]
    }
}
