package app.cribbagecoach.rules

import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * One game of random legal moves, played by [GameEngine] and [ReferenceGame] side by side. The
 * reference decides what is legal, and after every action the two must agree about everything.
 * Pass [start] to begin part-way to 121, which makes close finishes common.
 */
internal class RefereedGame(seed: Int, start: PerSeat<Int>? = null) {

    private val random = Random(seed)
    val engine = GameEngine(Random(random.nextLong()))
    val reference: ReferenceGame
    var state: GameState

    init {
        var opening = engine.newGame()
        while (!opening.dealSettled) opening = engine.apply(opening, GameAction.CutForDeal).state
        state = engine.apply(opening, GameAction.Deal).state
        if (start != null) state = state.copy(scores = start)
        reference = ReferenceGame(opening.dealer, state.scores)
        reference.deal(handsAsDealt(state))
        assertAgreement()
    }

    val isOver: Boolean get() = reference.winner != null

    /** Makes one random move in both games, checks that they agree, and returns what happened. */
    fun step(): Step {
        val action = randomAction()
        val step = engine.apply(state, action)
        state = step.state
        assertEquals(expectedEvents(action), step.events.map(::simplified), "$action")
        assertAgreement()
        return step
    }

    /** Makes the same move in the reference game and says what the engine should have reported. */
    private fun expectedEvents(action: GameAction): List<Any> {
        val sequencesBefore = reference.sequences.size
        val moves = mirror(action)
        return buildList {
            addAll(moves)
            if (action is GameAction.PlayCard || action is GameAction.SayGo) {
                if (reference.phase == Phase.SHOW) add(GameEvent.PlayFinished)
                if (reference.sequences.size > sequencesBefore) {
                    add(GameEvent.CountRestarted(checkNotNull(reference.turn)))
                }
            }
            reference.winner?.let { add(GameEvent.GameWon(it, reference.skunk)) }
        }
    }

    private fun mirror(action: GameAction): List<Any> = when (action) {
        GameAction.CutForDeal -> error("The deal is settled")
        GameAction.Deal -> {
            reference.deal(handsAsDealt(state))
            listOf(GameEvent.Dealt(reference.dealer))
        }
        is GameAction.Discard -> {
            reference.discard(action.seat, action.cards)
            listOf(GameEvent.Discarded(action.seat))
        }
        GameAction.CutStarter -> {
            val starter = checkNotNull(state.starter)
            listOf(GameEvent.StarterCut(starter)) + reference.cutStarter(starter)
        }
        is GameAction.PlayCard -> {
            val count = reference.count + action.card.rank.value
            listOf(GameEvent.CardPlayed(action.seat, action.card, count)) + reference.play(action.seat, action.card)
        }
        is GameAction.SayGo -> listOf(GameEvent.SaidGo(action.seat)) + reference.sayGo(action.seat)
        GameAction.Count -> {
            val owner = if (reference.counted == 0) reference.nonDealer else reference.dealer
            val isCrib = reference.counted == 2
            val cards = reference.shownCards().toSet()
            listOf(Counted(owner, isCrib, cards, reference.countNext()))
        }
    }

    /** What the reference can say about a hand counted in the show. */
    private data class Counted(val owner: Seat, val isCrib: Boolean, val cards: Set<Card>, val points: Int)

    private fun randomAction(): GameAction = when (reference.phase) {
        Phase.DISCARD -> {
            val seat = Seat.entries.filter { it !in reference.tossed }.random(random)
            GameAction.Discard(seat, reference.kept.getValue(seat).shuffled(random).take(2))
        }
        Phase.CUT_STARTER -> GameAction.CutStarter
        Phase.PLAY -> {
            val seat = checkNotNull(reference.turn)
            reference.canPlay(seat).randomOrNull(random)?.let { GameAction.PlayCard(seat, it) }
                ?: GameAction.SayGo(seat)
        }
        Phase.SHOW -> if (reference.counted < 3) GameAction.Count else GameAction.Deal
        Phase.CUT_FOR_DEAL, Phase.GAME_OVER -> error("No move to make during ${reference.phase}")
    }

    /** Events in the terms the reference uses: pegging by kind, and a counted hand by its total. */
    private fun simplified(event: GameEvent): Any = when (event) {
        is GameEvent.Pegged -> ReferenceGame.Peg(event.seat, event.items.associate { it.kind to it.points })
        is GameEvent.HandCounted ->
            event.hand.run { Counted(owner, isCrib, cards.toSet(), score.total) }
        else -> event
    }

    private fun handsAsDealt(state: GameState): Map<Seat, List<Card>> {
        Seat.entries.forEach { assertEquals(6, state.hands[it].size) }
        return Seat.entries.associateWith { state.hands[it] }
    }

    private fun assertAgreement() {
        assertEquals(reference.phase, state.phase)
        assertEquals(reference.dealer, state.dealer)
        assertEquals(reference.winner, state.winner)
        assertEquals(reference.skunk, state.skunk)
        assertEquals(reference.starter, state.starter)
        assertEquals(reference.counted, state.counted)
        assertTrue(state.scores.you <= 121 && state.scores.computer <= 121)
        for (seat in Seat.entries) {
            assertEquals(reference.scores[seat], state.scores[seat])
            assertEquals(reference.backPegs[seat], state.backPegs[seat])
            assertEquals(reference.kept.getValue(seat).toSet(), state.hands[seat].toSet())
            assertEquals(reference.tossed[seat].orEmpty(), state.tossed[seat])
        }

        val cards = state.hands.you + state.hands.computer + state.crib + state.deck + listOfNotNull(state.starter)
        assertEquals(52, cards.size)
        assertEquals(FullDeck.toSet(), cards.toSet())

        val sequences = state.play?.let { it.finished + listOf(it.sequence) }.orEmpty()
        assertEquals<List<List<PlayedCard>>>(reference.sequences, sequences)
        if (reference.phase == Phase.PLAY) assertSameTurn()
        val nextCount = ShowTurn.entries.getOrNull(reference.counted)
        assertEquals(nextCount.takeIf { reference.phase == Phase.SHOW }, state.nextCount)
    }

    private fun assertSameTurn() {
        val play = checkNotNull(state.play)
        val turn = checkNotNull(reference.turn)
        assertEquals(turn, play.turn)
        assertEquals(reference.saidGo, play.saidGo)
        assertEquals(reference.count, play.count)
        for (seat in Seat.entries) {
            assertEquals(reference.inHand.getValue(seat).toSet(), state.inHand(seat).toSet())
            assertEquals(reference.canPlay(seat).toSet(), state.playable(seat).toSet())
            assertEquals(seat == turn && reference.canPlay(seat).isEmpty(), state.mustSayGo(seat))
        }
    }
}
