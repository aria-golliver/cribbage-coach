package app.cribbagecoach.coach

import app.cribbagecoach.ai.Odds
import app.cribbagecoach.ai.Stage
import app.cribbagecoach.ai.laidBy
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PlayerView
import kotlin.math.abs

/** The computer winning less often than this is no threat to speak of, although a long shot can be all that you have. */
private const val THREAT = 0.05

/** Shares are said to the nearest 5 in 100, so a smaller difference than this has to be put in words. */
private const val STEP = 0.05

/** When hardly any games go on for longer than this, the first count is the last that you get. */
private const val HARDLY_LONGER = 0.1

/** What a game near its end can turn on. */
internal enum class Crux(val isYours: Boolean, private vararg val stages: Stage) {
    /** The computer may win before any hand is counted. */
    THEIR_PLAY(isYours = false, Stage.PLAY),

    /** You count first, and may win by then. */
    YOUR_COUNT(isYours = true, Stage.PLAY, Stage.FIRST_COUNT),

    /** The computer counts first, so you may have to win in the play. */
    YOUR_PLAY(isYours = true, Stage.PLAY),

    /** The computer counts first, and may win by then. */
    THEIR_COUNT(isYours = false, Stage.PLAY, Stage.FIRST_COUNT),
    ;

    /** Whether a hand is counted by then, so that the play is only part of it. */
    val isCount: Boolean = Stage.FIRST_COUNT in stages

    /** How often it goes the way of the player it is about. */
    fun share(odds: Odds): Double = stages.sumOf { if (isYours) odds.won(it) else odds.lost(it) }

    /**
     * How much of what [choice] wins over [rival] comes from this. Stopping the computer counts only
     * as far as you go on to win, and getting home only as far as you would not have done later.
     */
    fun edge(choice: Odds, rival: Odds): Double {
        val (more, less) = if (isYours) choice to rival else rival to choice
        val otherwise = if (isYours) 1 - less.win else less.win
        return (share(more) - share(less)) * otherwise / (1 - share(less))
    }
}

/** What one [choice] in [view] does about the [crux] of the game, compared with a [rival] choice. */
internal class Race(
    private val view: PlayerView,
    val crux: Crux,
    private val choice: Odds,
    private val rival: Odds,
    private val hasEnough: Boolean,
) {
    private val isToss = view.starter == null

    /** What decides the game from here. */
    fun situation(): String = when (crux) {
        Crux.THEIR_PLAY if hasEnough ->
            "You count first and will have the ${if (view.need == 1) "point" else "${view.need}"} you need, " +
                "so the computer can only beat you in the play."
        Crux.THEIR_PLAY ->
            "The computer needs ${view.opponentNeed} and can win before any hand is counted, so " +
                if (isToss) "choose for the play." else "give it as little as you can."
        Crux.YOUR_COUNT if isToss -> youCountFirst(view, choice)
        Crux.YOUR_COUNT -> {
            val hand = view.handTotal()
            "You count first and your hand is worth ${if (hand == 0) "nothing" else "$hand"}, " +
                "so you need ${view.need - hand} more from the play."
        }
        Crux.YOUR_PLAY ->
            "The computer needs ${view.opponentNeed} and counts before you, so try to peg ${view.need} in the play."
        Crux.THEIR_COUNT ->
            "The computer needs ${view.opponentNeed} and counts before you, so try to hold it back in the play."
    }

    /** "9♠ nearly always gets you there, and 2♦ only about 65 times in 100." */
    fun contrast(name: String, rivalName: String): String {
        val deed = when (crux) {
            Crux.THEIR_PLAY -> "lets it win that way"
            Crux.YOUR_COUNT if isToss -> "gets you ${view.need} from the play and your hand"
            Crux.YOUR_COUNT, Crux.YOUR_PLAY -> "gets you there"
            Crux.THEIR_COUNT -> "lets it win first"
        }
        val share = crux.share(choice)
        val rivalShare = crux.share(rival)
        if (abs(share - rivalShare) < STEP) {
            return "$name $deed a little ${if (crux.isYours) "more" else "less"} often than $rivalName would."
        }
        val often = share.inWords()
        val rivalOften = (if (crux.isYours && rivalShare.inWords() != HARDLY_EVER) "only " else "") + rivalShare.inWords()
        return if (often.endsWith(TIMES)) "$name $deed $often, and $rivalName ${rivalOften.removeSuffix(TIMES)}."
        else "$name $often $deed, and $rivalName $rivalOften."
    }

    /** The same in brief, for when something else says how much it matters. */
    fun advantage(name: String): String = "$name ${if (crux.isYours) "gets you there" else "stops it"} more often."
}

/**
 * The race between two choices, by the first thing that accounts for half of the difference between
 * them. Null if nothing in this hand does. With [hasEnough] your hand is worth what you need either way.
 */
internal fun raceBetween(view: PlayerView, choice: Odds, rival: Odds, hasEnough: Boolean): Race? {
    val candidates = when {
        !view.isDealer -> listOfNotNull(Crux.THEIR_PLAY, Crux.YOUR_COUNT.takeIf { !hasEnough })
        // Aiming to win in the play is only for when there is little hope of winning later.
        choice.won(Stage.PLAY) >= choice.win / 2 -> listOf(Crux.YOUR_PLAY, Crux.THEIR_COUNT)
        else -> listOf(Crux.THEIR_COUNT)
    }
    val crux = candidates.find {
        val edge = it.edge(choice, rival)
        edge > 0 && edge >= (choice.win - rival.win) / 2 && (it.isYours || it.share(rival) >= THREAT)
    }
    return crux?.let { Race(view, it, choice, rival, hasEnough) }
}

/** What you need from the hand you keep, given how the game goes on after [choice]. */
internal fun youCountFirst(view: PlayerView, choice: Odds): String {
    val later = choice.won(Stage.LATER) + choice.lost(Stage.LATER)
    return if (later > HARDLY_LONGER || choice.win > 1 - HARDLY_LONGER) "You need ${view.need} and count first."
    else "You need ${view.need} and count first, and the computer needs ${view.opponentNeed}, " +
        "so this is probably your last count."
}

/** What the player's own hand will count, once the starter is known. */
internal fun PlayerView.handTotal(): Int = HandScorer.points(hand + laidBy(seat), starter)
