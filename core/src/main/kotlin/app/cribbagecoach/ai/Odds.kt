package app.cribbagecoach.ai

import app.cribbagecoach.rules.GAME_POINTS

/** When a game can be won, in the order that points are scored. */
enum class Stage {
    /** Before any hand is counted. This includes the dealer's two points for a jack as the starter. */
    PLAY,

    /** When the player who did not deal counts their hand. */
    FIRST_COUNT,

    /** When the dealer counts theirs. */
    SECOND_COUNT,
    CRIB,

    /** In a hand that has yet to be dealt. */
    LATER,
}

/** How a game goes on to end after one choice, as shares of all the ways that it could. */
class Odds internal constructor(private val isDealer: Boolean) {
    private val dealerWins = DoubleArray(Stage.entries.size)
    private val otherWins = DoubleArray(Stage.entries.size)

    private val mine get() = if (isDealer) dealerWins else otherWins
    private val theirs get() = if (isDealer) otherWins else dealerWins
    private val games get() = dealerWins.sum() + otherWins.sum()

    /** The chance of winning the game. */
    val win: Double get() = mine.sum() / games

    /** The chance of winning it at one [stage] and no other. */
    fun won(stage: Stage): Double = mine[stage.ordinal] / games

    fun lost(stage: Stage): Double = theirs[stage.ordinal] / games

    /** The scores after this hand, on average, if all of it is counted. */
    val score: Double get() = scores / games
    val opponentScore: Double get() = opponentScores / games
    private var scores = 0.0
    private var opponentScores = 0.0

    /** Adds one way that the hand could go, from the two scores after the play. */
    internal fun add(weight: Double, me: Int, opponent: Int, myHand: Int, opponentHand: Int, crib: Int) {
        scores += weight * (me + myHand + if (isDealer) crib else 0)
        opponentScores += weight * (opponent + opponentHand + if (isDealer) 0 else crib)
        if (isDealer) race(weight, me, opponent, myHand, opponentHand, crib)
        else race(weight, opponent, me, opponentHand, myHand, crib)
    }

    /**
     * Gives the game to whoever reaches 121 first. After the play that can be both of them only if
     * the starter was a jack, and those points are the dealer's and came before any others.
     */
    private fun race(weight: Double, dealer: Int, other: Int, dealerHand: Int, otherHand: Int, crib: Int) {
        val dealerTotal = dealer + dealerHand + crib
        val otherTotal = other + otherHand
        when {
            dealer >= GAME_POINTS -> dealerWins[Stage.PLAY.ordinal] += weight
            other >= GAME_POINTS -> otherWins[Stage.PLAY.ordinal] += weight
            otherTotal >= GAME_POINTS -> otherWins[Stage.FIRST_COUNT.ordinal] += weight
            dealer + dealerHand >= GAME_POINTS -> dealerWins[Stage.SECOND_COUNT.ordinal] += weight
            dealerTotal >= GAME_POINTS -> dealerWins[Stage.CRIB.ordinal] += weight
            else -> {
                val later = WinTable.chance(dealerTotal, otherTotal, isDealer = false)
                dealerWins[Stage.LATER.ordinal] += weight * later
                otherWins[Stage.LATER.ordinal] += weight * (1 - later)
            }
        }
    }
}
