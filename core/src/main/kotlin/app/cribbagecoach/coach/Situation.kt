package app.cribbagecoach.coach

import app.cribbagecoach.ai.Odds
import app.cribbagecoach.ai.Stage
import app.cribbagecoach.rules.PlayerView

/** When hardly any games go on for longer than this, the first count is the last that you get. */
private const val HARDLY_LONGER = 0.1

/**
 * How the game stands near its end and what it turns on. This goes by the [best] choice out of [all],
 * whichever one is talked about, so that a comment never seems to go against the hint. [hand] is what
 * your hand will count, once the starter is known.
 */
internal class Situation(
    private val view: PlayerView,
    private val best: Odds,
    private val all: Collection<Odds>,
    private val hand: Int? = null,
) {
    /** Whether the game will more likely end in this hand than after it. */
    private val endsNow = best.later < 0.5

    /** Whether the game is as good as won or lost, whatever you choose. */
    val isSettled: Boolean = listOf(NEARLY_ALWAYS, HARDLY_EVER).any { often -> all.all { it.win.inWords() == often } }

    /** Whether pegging is your best chance. For a dealer that is when the points will come too late after the play. */
    val isForPegging: Boolean = when {
        view.isDealer -> best.won(Stage.PLAY).let { it >= best.win / 2 && best.win - it < 1 - best.win }
        hand == null || hand >= view.need -> false
        else -> best.won(Stage.PLAY) + best.won(Stage.FIRST_COUNT) >= best.win / 2
    }

    /** To begin an explanation with. Null when there will probably be another hand, so that points matter more. */
    val opening: String? get() = inWords().takeIf { endsNow }

    /** What each side needs, and what follows from that if the explanation goes on about [crux]. */
    fun inWords(crux: Crux? = null): String {
        val you = "you need ${view.need}"
        val computer = "the computer needs ${view.opponentNeed}"
        val both = if (view.isDealer) "$computer and counts first, and $you" else "$you and count first, and $computer"
        val theirPlay = "the computer could peg the ${amount(view.opponentNeed)} it needs before that"
        return when {
            isSettled -> "$both, so ${if (best.win > 0.5) "you nearly always win" else "it nearly always wins"} " +
                "from here, whatever you ${if (hand == null) "toss" else "play"}."
            view.isDealer && isForPegging ->
                "$computer and counts first, so your best chance is to peg ${view.need} in the play."
            view.isDealer && hand != null && hand >= view.need ->
                "You will have the ${amount(view.need)} you need when you count, but $computer and counts first."
            view.isDealer && hand != null && hand > 0 ->
                "$computer and counts first, and your hand is worth $hand of the ${view.need} you need."
            view.isDealer -> "$both."
            hand != null && hand >= view.need ->
                "You count first and will have the ${amount(view.need)} you need, but $theirPlay."
            isForPegging ->
                "You count first and your hand is worth ${if (hand == 0) "nothing" else "$hand"}, " +
                    "so you need ${view.need - (hand ?: 0)} more from the play."
            crux == Crux.THEIR_PLAY -> "$you and count first, but $theirPlay."
            all.all { it.later <= HARDLY_LONGER } -> "$both, so this is probably your last count."
            else -> "$both."
        }.capitalized()
    }

    private fun amount(points: Int) = if (points == 1) "point" else "$points"

    /** The first thing in this hand that accounts for half of what the best choice wins over [rival], or null. */
    fun cruxAgainst(rival: Odds): Crux? {
        val candidates = when {
            !view.isDealer -> listOf(Crux.THEIR_PLAY, Crux.YOUR_COUNT)
            isForPegging -> listOf(Crux.YOUR_PLAY, Crux.THEIR_COUNT)
            else -> listOf(Crux.THEIR_COUNT)
        }
        return candidates.find { crux -> crux.edge(best, rival).let { it > 0 && it >= (best.win - rival.win) / 2 } }
    }

    /**
     * What the best choice does towards the next hand and [rival] does not. The deal changes sides, and
     * whoever counts first in that hand has the better of the last points. Null if it does not come to that.
     */
    fun nextHand(name: String, rival: Odds, than: String = ""): List<String>? {
        val gain = if (view.isDealer) best.score - rival.score else rival.opponentScore - best.opponentScore
        return when {
            endsNow || gain < WORTH_SAYING -> null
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

    private val Odds.later: Double get() = won(Stage.LATER) + lost(Stage.LATER)
}
