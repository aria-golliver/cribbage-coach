package app.cribbagecoach.ai

import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.PlayerView
import java.io.DataInputStream

/**
 * How often each player goes on to win from the start of a hand, at every pair of scores, when both
 * play as well as the Standard computer. The numbers are simulated: WinTableGenerator in the tests
 * makes them.
 */
internal object WinTable {
    /** An absolute path, because the release build renames the package but not the file. */
    const val PATH = "/app/cribbagecoach/ai/win-table.bin"

    /** The file holds ten-thousandths, two bytes each: a row for each score of the dealer, from 0. */
    const val SCALE = 10_000

    private val dealerWins: List<DoubleArray> by lazy {
        val file = checkNotNull(WinTable::class.java.getResourceAsStream(PATH)) { "$PATH is missing" }
        DataInputStream(file.buffered()).use { numbers ->
            List(GAME_POINTS) { DoubleArray(GAME_POINTS) { numbers.readShort() / SCALE.toDouble() } }
        }
    }

    /** The chance of winning with [score] against [opponentScore] when the next hand is about to be dealt. */
    fun chance(score: Int, opponentScore: Int, isDealer: Boolean): Double =
        if (isDealer) dealerWins[score][opponentScore] else 1 - dealerWins[opponentScore][score]

    /**
     * What [points] more would add to the chance of winning at the scores in [view]. They always count
     * for a little, even in a game so nearly decided that the file shows no difference.
     */
    fun worth(points: Double, view: PlayerView): Double {
        fun gain(more: Int) =
            chance(minOf(view.score + more, GAME_POINTS - 1), view.opponentScore, view.isDealer) -
                chance(view.score, view.opponentScore, view.isDealer)

        val whole = points.toInt()
        return points / SCALE + gain(whole) + (points - whole) * (gain(whole + 1) - gain(whole))
    }
}
