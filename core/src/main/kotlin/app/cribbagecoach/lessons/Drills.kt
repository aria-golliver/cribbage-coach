package app.cribbagecoach.lessons

import app.cribbagecoach.ai.ComputerPlayer
import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.ai.Level
import app.cribbagecoach.ai.PlayAnalyzer
import app.cribbagecoach.ai.PlayOption
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GameAction
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.viewFor
import kotlin.random.Random

data class CountDrill(val hand: List<Card>, val starter: Card, val isCrib: Boolean)

data class DiscardDrill(val hand: List<Card>, val isDealer: Boolean) {
    /** The same question as it looks in the first hand of a game. */
    val view: PlayerView
        get() = PlayerView(
            seat = Seat.YOU,
            isDealer = isDealer,
            score = 0,
            opponentScore = 0,
            hand = hand,
            tossed = emptyList(),
            starter = null,
            sequence = emptyList(),
            finished = emptyList(),
            opponentCards = hand.size,
            opponentSaidGo = false,
        )
}

/** Endless practice hands. */
class Drills(private val random: Random = Random.Default) {

    /** A hand to count, usually with something in it. One in five is a crib. */
    fun nextCount(): CountDrill {
        val isCrib = random.nextInt(5) == 0
        return if (random.nextInt(10) == 0) oneSuit(isCrib) else worthCounting(isCrib)
    }

    /** Six cards with one discard that is clearly best, and others that look tempting. */
    fun nextDiscard(): DiscardDrill {
        val isDealer = random.nextBoolean()
        return generateSequence { FullDeck.shuffled(random).take(6).sortedWith(Card.ByRank) }
            .map { hand -> DiscardDrill(hand, isDealer) }
            .first(::hasOneGoodAnswer)
    }

    /**
     * Your turn in the play, with one card that is clearly best. Suits do not matter in the play, so any card of
     * its rank is right. It is the first hand of a game, where the score does not matter yet either.
     *
     * In one in five the best card also scores the most. More of those would teach the player to look no further.
     */
    fun nextPlay(): PlayerView {
        val scoresMost = random.nextInt(5) == 0
        // Later turns go first, or there would be even fewer after the computer has said go.
        return generateSequence { promisingTurns(scoresMost).asReversed() }.flatten()
            .first { hasOneGoodAnswer(it, PlayAnalyzer.analyze(it), scoresMost) }
    }

    /** A real deal rarely brings four cards of one suit, which is too seldom to practice flushes. */
    private fun oneSuit(isCrib: Boolean): CountDrill {
        val deck = FullDeck.shuffled(random)
        val hand = deck.filter { it.suit == deck.first().suit }.take(4)
        return CountDrill(hand.sortedWith(Card.ByRank), deck.last(), isCrib)
    }

    private fun worthCounting(isCrib: Boolean): CountDrill {
        val points = PointsWanted.random(random)
        return generateSequence { FullDeck.shuffled(random) }
            .map { deck -> CountDrill(deck.take(4).sortedWith(Card.ByRank), deck[4], isCrib) }
            .first { HandScorer.points(it.hand, it.starter, isCrib) in points }
    }

    private fun hasOneGoodAnswer(drill: DiscardDrill): Boolean {
        val options = DiscardAnalyzer.analyze(drill.hand, drill.isDealer)
        val best = options.first()
        return best.pointsNow >= 2 &&
            best.net - options[1].net in ClearButClose &&
            best.net - options[options.size / 2].net >= FAR_BEHIND
    }

    private fun hasOneGoodAnswer(turn: PlayerView, options: List<PlayOption>, scoresMost: Boolean): Boolean {
        val best = options.first()
        val runnerUp = options.firstOrNull { it.card.rank != best.card.rank } ?: return false
        val bestScoresMost = best.pointsNow > 0 && best.pointsNow == options.maxOf { it.pointsNow }
        return best.net - runnerUp.net >= CLEAR &&
            best.net - options.last().net >= AT_STAKE &&
            // Going on after the computer has said go comes up so rarely that it is always welcome.
            (turn.opponentSaidGo || bestScoresMost == scoresMost)
    }

    /**
     * Plays a hand between two sensible players, and picks out your turns that look like a good question. To be
     * quick, they expect at most [MostCardsExpected] cards in the other's hand, even when there are more.
     */
    private fun promisingTurns(scoresMost: Boolean): List<PlayerView> = buildList {
        val engine = GameEngine(random)
        var game = engine.dealAndToss()
        while (game.phase == Phase.PLAY) {
            val turn = game.viewFor(checkNotNull(game.play).turn)
            val action = if (turn.playable.isEmpty()) {
                GameAction.SayGo(turn.seat)
            } else {
                val expected = minOf(turn.opponentCards, MostCardsExpected[turn.seat])
                val options = PlayAnalyzer.analyze(turn.copy(opponentCards = expected))
                if (turn.seat == Seat.YOU && hasOneGoodAnswer(turn, options, scoresMost)) add(turn)
                GameAction.PlayCard(turn.seat, options.first().card)
            }
            game = engine.apply(game, action).state
        }
    }

    /** The first hand of a game, up to where the first card is led. */
    private fun GameEngine.dealAndToss(): GameState {
        val player = ComputerPlayer(Level.STANDARD, random)
        val dealt = newGame(Seat.entries.random(random), FullDeck.shuffled(random))
        val tossed = Seat.entries.fold(dealt) { game, seat ->
            apply(game, GameAction.Discard(seat, player.chooseDiscard(game.viewFor(seat)))).state
        }
        return apply(tossed, GameAction.CutStarter).state
    }

    private companion object {
        /** Every entry is as likely as the next, so big hands turn up more often than in a real deal. */
        val PointsWanted = listOf(0..3, 4..6, 4..6, 4..6, 7..9, 7..9, 7..9, 10..14, 10..14, 15..29)

        /** How many points on average the best discard is ahead of the runner-up. */
        val ClearButClose = 0.5..2.0

        /** How many points on average the best discard is ahead of the middle of the field. */
        const val FAR_BEHIND = 3.0

        /** How many points on average the best card to play is ahead of every other rank. */
        const val CLEAR = 0.5

        /** How many points on average it is ahead of the worst card, which the coach then calls costly. */
        const val AT_STAKE = 1.3

        /**
         * You expect more cards than the computer does, because the question shows what you laid before. With two,
         * the coach would find fault with that in one question out of ten.
         */
        val MostCardsExpected = PerSeat(you = 3, computer = 2)
    }
}
