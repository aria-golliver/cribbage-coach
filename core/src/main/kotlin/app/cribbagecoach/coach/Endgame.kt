package app.cribbagecoach.coach

import app.cribbagecoach.ai.Odds
import app.cribbagecoach.ai.Stage
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.PlayerView
import kotlin.math.roundToInt

/** Once either player has this many points, choices go by who gets to 121 first. */
private const val LATE = 100

internal val PlayerView.isLate: Boolean get() = maxOf(score, opponentScore) >= LATE

internal val PlayerView.need: Int get() = GAME_POINTS - score
internal val PlayerView.opponentNeed: Int get() = GAME_POINTS - opponentScore

/** Games given up, as a share of all games, that still count as [Verdict.BEST] and [Verdict.FINE]. */
private const val HARDLY_ANY_GAMES = 0.015
internal const val FEW_GAMES = 0.05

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

/** For a choice that gives up some points but hardly any games, so that nobody takes it for just as good. */
internal fun hardlyMoreGames(betterName: String, points: Double): String =
    "$betterName is worth ${roughly(points)} more on average, but wins hardly any more games from here."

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

/** Whether the game will more likely end in this hand than after it. */
internal val Odds.endsNow: Boolean get() = won(Stage.LATER) + lost(Stage.LATER) < 0.5

/** For when the game is as good as won or lost after a choice that wins this often, out of [all] the choices. */
internal fun settled(view: PlayerView, win: Double, all: Collection<Double>, whatever: String): String? {
    val you = "you need ${view.need}" + if (view.isDealer) "" else " and count first"
    val computer = "the computer needs ${view.opponentNeed}" + if (view.isDealer) " and counts first" else ""
    val outcome = win.inWords()
    val ending = if (all.all { it.inWords() == outcome }) ", $whatever." else "."
    return when (outcome) {
        NEARLY_ALWAYS -> "${you.capitalized()}, and $computer, so you nearly always win from here$ending"
        HARDLY_EVER -> "${computer.capitalized()}, and $you, so it nearly always wins from here$ending"
        else -> null
    }
}

/**
 * What a choice does towards the next hand, compared with a rival, when the game will probably go on
 * to one. The deal changes sides, and whoever counts first in that hand has the better of the last points.
 */
internal fun forTheNextHand(view: PlayerView, name: String, choice: Odds, rival: Odds, than: String = ""): List<String>? {
    val gain = if (view.isDealer) choice.score - rival.score else rival.opponentScore - choice.opponentScore
    return when {
        choice.endsNow || gain < WORTH_SAYING -> null
        view.isDealer -> listOf(
            "The game will probably go to another hand, where you count first, so get as close as you can now.",
            "$name earns you ${roughly(gain)} more$than.",
        )
        else -> listOf(
            "The game will probably go to another hand, where the computer counts first, so keep its score down.",
            "$name gives the computer ${roughly(gain)} less$than.",
        )
    }
}
