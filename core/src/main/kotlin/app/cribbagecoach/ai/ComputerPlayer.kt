package app.cribbagecoach.ai

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PegScorer
import app.cribbagecoach.rules.PlayerView
import kotlin.random.Random

enum class Level { EASY, STANDARD }

/** Chooses cards for the computer from what its seat can see. */
class ComputerPlayer(private val level: Level, private val random: Random = Random.Default) {

    /** The two cards to throw to the crib. */
    fun chooseDiscard(view: PlayerView): List<Card> {
        val options = DiscardAnalyzer.analyze(view.hand, view.isDealer)
        return when (level) {
            Level.EASY -> casualDiscard(options)
            Level.STANDARD -> options.first()
        }.toss
    }

    /** The card to lay next. [PlayerView.playable] must not be empty. */
    fun choosePlay(view: PlayerView): Card = when (level) {
        Level.EASY -> casualPlay(view)
        Level.STANDARD -> view.playable.singleOrNull() ?: PlayAnalyzer.analyze(view).first().card
    }

    /**
     * Keeps the points already in the hand, like a beginner who does not think about the starter
     * and often forgets whose crib it is.
     */
    private fun casualDiscard(options: List<DiscardOption>): DiscardOption {
        val forgetsCrib = chance(FORGETS_CRIB)
        fun appeal(option: DiscardOption): Double {
            val crib = if (forgetsCrib) 0.0 else option.net - option.averageHand
            return option.pointsNow + crib
        }
        val ranked = options.shuffled(random).sortedByDescending(::appeal)
        val decent = ranked.filter { appeal(it) >= appeal(ranked.first()) - DECENT }
        return if (chance(SETTLES)) decent.random(random) else ranked.first()
    }

    /** Takes points when it spots them, and otherwise lays any card that fits. */
    private fun casualPlay(view: PlayerView): Card {
        val laid = view.sequence.map { it.card }
        val points = view.playable.associateWith { card -> PegScorer.score(laid + card).sumOf { it.points } }
        val most = points.values.max()
        val spotted = if (chance(MISSES_POINTS)) points.keys else points.filterValues { it == most }.keys
        return spotted.random(random)
    }

    private fun chance(probability: Double): Boolean = random.nextDouble() < probability

    private companion object {
        /** How often the easy computer throws cards without a thought for whose crib it is. */
        const val FORGETS_CRIB = 0.5

        /** How often it is happy with a discard within [DECENT] points of the best it can see. */
        const val SETTLES = 0.25
        const val DECENT = 2.0

        /** How often it lays a card without noticing what else would score. */
        const val MISSES_POINTS = 0.1
    }
}
