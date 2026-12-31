package app.cribbagecoach.ai

import app.cribbagecoach.coach.computerPlayers
import app.cribbagecoach.coach.stepsFrom
import app.cribbagecoach.coach.tossAt
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Seat
import java.util.stream.IntStream
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WinTableTest {
    private val scores = 0 until GAME_POINTS

    @Test
    fun `another point never hurts, and never helps the other player`() {
        for (mine in scores) for (theirs in scores) for (isDealer in listOf(true, false)) {
            val chance = WinTable.chance(mine, theirs, isDealer)
            assertTrue(chance in 0.0..1.0, "$mine-$theirs")
            if (mine > 0) assertTrue(chance >= WinTable.chance(mine - 1, theirs, isDealer), "$mine-$theirs")
            if (theirs > 0) assertTrue(chance <= WinTable.chance(mine, theirs - 1, isDealer), "$mine-$theirs")
        }
    }

    @Test
    fun `one player's chances are what the other's leave over`() {
        for (mine in scores) for (theirs in scores) {
            val both = WinTable.chance(mine, theirs, isDealer = true) + WinTable.chance(theirs, mine, isDealer = false)
            assertEquals(1.0, both, absoluteTolerance = 1e-9)
        }
    }

    @Test
    fun `the first deal is worth about six games in a hundred`() {
        assertEquals(0.56, WinTable.chance(0, 0, isDealer = true), absoluteTolerance = 0.01)
    }

    @Test
    fun `a point is worth something in a close game and nothing in one that is decided`() {
        fun worth(points: Double, you: Int, computer: Int) =
            WinTable.worth(points, tossAt(you, computer, "2S 5H 7D 9C 10C JD"))
        assertEquals(0.02, worth(1.0, you = 0, computer = 0), absoluteTolerance = 0.005)
        assertTrue(worth(1.0, you = 80, computer = 80) > worth(1.0, you = 20, computer = 20))
        assertEquals(0.0, worth(5.0, you = 20, computer = 95), absoluteTolerance = 0.001)

        val aboutTwo = (worth(1.0, you = 80, computer = 80) + worth(2.0, you = 80, computer = 80)) / 2
        assertEquals(aboutTwo, worth(1.5, you = 80, computer = 80), absoluteTolerance = 1e-9)
    }

    /** Mistakes are put in order by what they cost, even in a game that is as good as over. */
    @Test
    fun `more points are worth more than fewer, and any are worth something`() {
        for (mine in 0..99) for (theirs in 0..99) for (isDealer in listOf(true, false)) {
            val view = tossAt(mine, theirs, "2S 5H 7D 9C 10C JD", isDealer)
            val worths = listOf(0.5, 1.0, 2.5, 6.0, 12.0).map { WinTable.worth(it, view) }
            assertTrue(worths.first() > 0, "$mine-$theirs")
            assertTrue(worths.zipWithNext().all { (fewer, more) -> fewer < more }, "$mine-$theirs: $worths")
        }
    }

    @Test
    fun `it agrees with games played from the same scores`() {
        for ((dealer, other) in listOf(90 to 100, 110 to 110, 112 to 104, 115 to 115, 117 to 116, 118 to 119)) {
            val won = IntStream.range(0, GAMES).parallel().filter { dealerWins(dealer, other, seed = it) }.count()
            val expected = WinTable.chance(dealer, other, isDealer = true)
            assertEquals(expected, won.toDouble() / GAMES, absoluteTolerance = 0.06, "$dealer-$other")
        }
    }

    /** A small run of the simulation behind the file, to catch the two drifting apart. */
    @Test
    fun `it matches a fresh simulation`() {
        val simulated = WinSimulation.run(deals = 2_000, seed = 1_000_000)
        for (dealer in scores) for (other in scores) {
            val chance = WinTable.chance(dealer, other, isDealer = true)
            assertEquals(simulated[dealer][other], chance, absoluteTolerance = 0.05, "$dealer-$other")
        }
    }

    private fun dealerWins(dealerScore: Int, otherScore: Int, seed: Int): Boolean {
        val random = Random(seed)
        val engine = GameEngine(random)
        val deal = engine.newGame(Seat.YOU, FullDeck.shuffled(random)).copy(scores = PerSeat(dealerScore, otherScore))
        val players = computerPlayers(random)
        return engine.stepsFrom(deal, players, players).last().state.winner == Seat.YOU
    }

    private companion object {
        const val GAMES = 500
    }
}
