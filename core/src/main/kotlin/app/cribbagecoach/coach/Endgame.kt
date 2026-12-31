package app.cribbagecoach.coach

import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.PlayerView
import kotlin.math.roundToInt

/** Once either player has this many points, choices go by who gets to 121 first. */
private const val LATE = 100

val PlayerView.isLate: Boolean get() = maxOf(score, opponentScore) >= LATE

internal val PlayerView.need: Int get() = GAME_POINTS - score
internal val PlayerView.opponentNeed: Int get() = GAME_POINTS - opponentScore

/** Up to here the choice that is best on average is the one to suggest: a learner knows the reasons for it. */
private const val CLOSE_TO_EVEN = 0.01

/** The choice to suggest: the [usual] one, which is best on average, unless another one [wins] more games. */
internal fun <T> bestOf(options: List<T>, usual: T, wins: (T) -> Double): T =
    options.maxBy(wins).takeIf { wins(it) - wins(usual) > CLOSE_TO_EVEN } ?: usual

/** Games given up, as a share of all games, that still count as [Verdict.BEST] and [Verdict.FINE]. */
private const val HARDLY_ANY_GAMES = 0.015
private const val FEW_GAMES = 0.05

internal fun verdictOnGames(cost: Double): Verdict = verdictOn(cost, HARDLY_ANY_GAMES, FEW_GAMES)

/** What a worse choice costs, to end a correction with. */
internal fun gamesLost(name: String, cost: Double): String =
    if (cost <= FEW_GAMES) "The difference is only a few games in 100."
    else "$name wins about ${cost.toNearestFive()} fewer games in 100."

/** The same for a better choice. */
internal fun gamesGained(name: String, rivalName: String, gain: Double): String {
    val size = if (gain <= FEW_GAMES) "a few" else "about ${gain.toNearestFive()}"
    return "$name wins $size more games in 100 than $rivalName."
}

/** For after a choice that is as good as the best one at this score, though it may give up some [points]. */
internal fun nextToBest(bestName: String, points: Double): String =
    if (points <= TOO_CLOSE_TO_MATTER) "$bestName would have done about as well."
    else "$bestName was worth ${roughly(points)} more on average, but at this score that hardly matters."

/** For when none of the usual reasons apply. */
internal const val NO_SIMPLE_RULE = "There is no simple rule for this one."

internal const val NEARLY_ALWAYS = "nearly always"
internal const val HARDLY_EVER = "hardly ever"
internal const val TIMES = " times in 100"

/** A share of simulated games, rounded so that it reads as the estimate it is. */
internal fun Double.inWords(): String = when (val rounded = toNearestFive()) {
    0 -> HARDLY_EVER
    100 -> NEARLY_ALWAYS
    else -> "about $rounded$TIMES"
}

private fun Double.toNearestFive(): Int = (this * 20).roundToInt() * 5
