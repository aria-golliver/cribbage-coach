package app.cribbagecoach.coach

import app.cribbagecoach.ai.Odds

/** Up to here the choice that is best on average is the one to suggest: a learner knows the reasons for it. */
private const val CLOSE_TO_EVEN = 0.01

/**
 * The choices near the end of a game, by how often each one wins. [usual] is the one to make early in
 * a game, because it is best on average.
 */
internal class Ranking<T>(
    options: List<T>,
    private val usual: T,
    private val average: (T) -> Double,
    private val odds: (T) -> Odds,
) {
    /** The choice to suggest. */
    val best: T = options.maxBy { odds(it).win }.takeIf { odds(it).win - odds(usual).win > CLOSE_TO_EVEN } ?: usual

    /** Whether the score makes for another choice than the usual one. */
    val isChange: Boolean = best != usual

    /** The first mistake that a learner who goes by the averages would make. */
    val temptation: T? = if (isChange) usual else options.sortedByDescending(average).find { cost(it) > FEW_GAMES }

    /** How many games [yours] gives up, as a share of all games. */
    fun cost(yours: T): Double = odds(best).win - odds(yours).win

    /** Whether the reasons that go by the averages fit [choice]. */
    fun isUsual(choice: T): Boolean =
        average(usual) - average(choice) <= TOO_CLOSE_TO_MATTER && (!isChange || cost(choice) > 0)
}
