package app.cribbagecoach.coach

import app.cribbagecoach.ai.Odds
import app.cribbagecoach.ai.Stage
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.PlayerView
import kotlin.math.abs

/** How a sentence may name a choice: the one it is about, or any one by its cards. */
const val CHOICE = "(?:(?:[Tt]his|[Yy]our) toss|[Tt]ossing $CARDS|$CARD)"

/** What a choice does in some share of all games. */
private const val DEED = "lets it win (?:that way|first)|gets you (?:there|\\d+ from the play and your hand)"
private const val OFTEN = "about \\d+(?: times in 100)?|nearly always|hardly ever"

/** From here on, the coach goes by the chance of winning. */
val PlayerView.isLateInTheGame: Boolean get() = maxOf(score, opponentScore) >= 100

/** The [odds] of each choice in [view]: of the one that a text is about, the best one, and any by its cards. */
class LateChoice(
    val view: PlayerView,
    val yours: Odds,
    val best: Odds,
    val all: Collection<Odds>,
    val named: (String) -> Odds,
) {
    fun odds(choice: String): Odds = if (cardsIn(choice).isEmpty()) yours else named(choice)

    /** How often [choice] does what the words say. */
    fun share(deed: String, choice: String = ""): Double = odds(choice).run {
        when {
            "that way" in deed -> lost(Stage.PLAY)
            "win first" in deed -> lost(Stage.PLAY) + lost(Stage.FIRST_COUNT)
            view.isDealer -> won(Stage.PLAY)
            else -> won(Stage.PLAY) + won(Stage.FIRST_COUNT)
        }
    }

    /** Whether [choice] would win hardly any more games than the one that the text is about. */
    fun isNoBetter(choice: String): Boolean = named(choice).win - yours.win <= 0.015
}

/** Checks what is said about the race to 121. [leastCount] is the least that your own hand can count. */
fun Spoken.claimRace(choice: LateChoice, leastCount: Int) {
    claimNeeds(choice.view, leastCount)
    claimShares(choice)
    claimPoints(choice)
    val (yours, best) = choice.yours to choice.best

    claim("computer can only beat you in the play") { abs(yours.win + yours.lost(Stage.PLAY) - 1) < 1e-9 }
    claim("can win before any hand is counted, so") { choice.all.any { it.lost(Stage.PLAY) > 0 } }
    claim("this is probably your last count") { yours.won(Stage.LATER) + yours.lost(Stage.LATER) < 0.5 }
    claim("so (you|it) nearly always wins? from here(, whatever you (?:toss|play))?") { (winner, whatever) ->
        (if (whatever.isEmpty()) listOf(yours) else choice.all)
            .all { isShare("nearly always", if (winner == "you") it.win else 1 - it.win) }
    }

    claim("($CHOICE) wins (?:about )?(\\d+|a few) more games in 100 than ($CHOICE)") { (better, games, rival) ->
        isGames(games, choice.odds(better).win - choice.odds(rival).win)
    }
    claim("($CHOICE) wins about (\\d+) fewer games in 100") { (worse, games) ->
        isGames(games, best.win - choice.odds(worse).win)
    }
    claim("The difference is only (a few) games in 100") { (games) -> isGames(games, best.win - yours.win) }
    // This one admits that there is nothing to say, so there is nothing to check.
    claim("There is no simple rule for this one\\.") { true }
}

/** What each side needs, and who counts first. */
private fun Spoken.claimNeeds(view: PlayerView, leastCount: Int) {
    val need = GAME_POINTS - view.score
    claim("[Yy]ou need (\\d+)( and count first)?(?=[,.])") { (points, isFirst) ->
        points.toInt() == need && isFirst.isEmpty() == view.isDealer
    }
    claim("[Tt]he computer needs (\\d+)\\b(?! point)( and counts (?:first|before you))?") { (points, isFirst) ->
        points.toInt() == GAME_POINTS - view.opponentScore && (isFirst.isEmpty() || view.isDealer)
    }
    claim("try to peg (\\d+) in the play") { (points) -> points.toInt() == need && view.isDealer }
    claim("try to hold it back in the play") { view.isDealer }
    claim("can win before any hand is counted") { !view.isDealer }
    claim("You count first and will have the (\\w+) you need") { (points) ->
        !view.isDealer && leastCount >= need && points == if (need == 1) "point" else "$need"
    }
    claim("You count first and your hand is worth (\\w+), so you need (\\d+) more from the play") { (hand, more) ->
        !view.isDealer && leastCount == (hand.toIntOrNull() ?: 0) && leastCount + more.toInt() == need
    }
}

/** How often one choice wins or loses in this hand, against another. */
private fun Spoken.claimShares(choice: LateChoice) {
    claim("($CHOICE) ((?:nearly always |hardly ever )?(?:$DEED)[^.,]*), and ($CHOICE) (?:only )?($OFTEN)") {
            (named, deed, rival, rivalOften) ->
        isShare(deed, choice.share(deed, named)) && isShare(rivalOften, choice.share(deed, rival))
    }
    claim("($CHOICE) ($DEED) a little (more|less) often than ($CHOICE) would") { (named, deed, more, rival) ->
        val difference = choice.share(deed, named) - choice.share(deed, rival)
        if (more == "more") difference > 0 && difference < 0.05 else difference < 0 && difference > -0.05
    }
    claim("gets you (\\d+) from the play and your hand") { (points) ->
        points.toInt() == GAME_POINTS - choice.view.score && !choice.view.isDealer
    }
    claim("($CHOICE) gets you there more often\\.") { (named) -> choice.share("there", named) > choice.share("there") }
    claim("($CHOICE) stops it more often") { (named) ->
        val deed = if (choice.view.isDealer) "win first" else "that way"
        choice.share(deed, named) < choice.share(deed)
    }
}

/** What each side scores before a next hand that will probably be needed. */
private fun Spoken.claimPoints(choice: LateChoice) {
    claim("will probably go to another hand, where (you|the computer) counts? first") { (first) ->
        val later = choice.best.won(Stage.LATER) + choice.best.lost(Stage.LATER)
        later >= 0.5 && (first == "you") == choice.view.isDealer
    }
    claim(
        "($CHOICE) (earns you|gives the computer) about (\\d+|half a) points? (?:more|less)(?: than ($CHOICE) would)?",
    ) { (named, deed, points, rival) ->
        val (mine, other) = choice.odds(named) to choice.odds(rival)
        val gain = if (deed == "earns you") mine.score - other.score else other.opponentScore - mine.opponentScore
        abs(gain - (points.toDoubleOrNull() ?: 0.5)) <= 0.5
    }
}

/** Whether [share] rounds to what the words say. */
private fun isShare(words: String, share: Double): Boolean = when {
    "nearly always" in words -> share >= 0.975
    "hardly ever" in words -> share < 0.025
    else -> Regex("about (\\d+)").find(words)!!.groupValues[1].toInt().let { it in 5..95 && isNear(it, share) }
}

private fun isGames(words: String, difference: Double): Boolean =
    if (words == "a few") difference > 0 && difference <= 0.05 else difference > 0.05 && isNear(words.toInt(), difference)

private fun isNear(percent: Int, share: Double): Boolean = abs(100 * share - percent) <= 2.5 + 1e-9
