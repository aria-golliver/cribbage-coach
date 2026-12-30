package app.cribbagecoach.rules

import kotlin.random.Random

sealed interface GameAction {
    /** Both players cut for the first deal. Repeat it when they cut the same rank. */
    data object CutForDeal : GameAction

    /** Deals the first hand once the cut is settled, or the next one when a show is finished. */
    data object Deal : GameAction

    data class Discard(val seat: Seat, val cards: List<Card>) : GameAction
    data object CutStarter : GameAction
    data class PlayCard(val seat: Seat, val card: Card) : GameAction
    data class SayGo(val seat: Seat) : GameAction

    /** Takes the next of the three counts in the show. */
    data object Count : GameAction
}

/** What an action caused, in order, so the screen can show it one step at a time. */
sealed interface GameEvent {
    /** [dealer] is null when both players cut the same rank. */
    data class DealCut(val cards: PerSeat<Card>, val dealer: Seat?) : GameEvent
    data class Dealt(val dealer: Seat) : GameEvent
    data class Discarded(val seat: Seat) : GameEvent
    data class StarterCut(val card: Card) : GameEvent
    data class CardPlayed(val seat: Seat, val card: Card, val count: Int) : GameEvent
    data class SaidGo(val seat: Seat) : GameEvent

    /** Points scored by the starter or in the play, but not in the show. */
    data class Pegged(val seat: Seat, val items: List<PegItem>) : GameEvent {
        val points: Int get() = items.sumOf { it.points }
    }

    /** The count went back to zero and [lead] plays next. */
    data class CountRestarted(val lead: Seat) : GameEvent
    data object PlayFinished : GameEvent
    data class HandCounted(val hand: ShownHand) : GameEvent
    data class GameWon(val winner: Seat, val skunk: Skunk) : GameEvent
}

data class Step(val state: GameState, val events: List<GameEvent>)

/**
 * The rules of two-player, six-card cribbage. [apply] takes a state and an action and returns the
 * new state; it throws [IllegalArgumentException] or [IllegalStateException] if the rules forbid
 * the action.
 */
class GameEngine(private val random: Random = Random.Default) {

    fun newGame(): GameState = GameState(Phase.CUT_FOR_DEAL, dealer = Seat.YOU)

    /**
     * Starts a game with the first hand dealt from [deck] as it lies, so a lesson can choose the
     * cards. The non-dealer gets the first card, the dealer the second, and so on.
     */
    fun newGame(dealer: Seat, deck: List<Card>): GameState =
        GameState(Phase.CUT_FOR_DEAL, dealer).dealFrom(deck, dealer)

    fun apply(state: GameState, action: GameAction): Step {
        val turn = Turn(state)
        when (action) {
            GameAction.CutForDeal -> turn.cutForDeal()
            GameAction.Deal -> turn.deal()
            is GameAction.Discard -> turn.discard(action.seat, action.cards)
            GameAction.CutStarter -> turn.cutStarter()
            is GameAction.PlayCard -> turn.playCard(action.seat, action.card)
            is GameAction.SayGo -> turn.sayGo(action.seat)
            GameAction.Count -> turn.count()
        }
        return Step(turn.state, turn.events)
    }

    /** One action in progress: collects events while the state moves along. */
    private inner class Turn(var state: GameState) {
        val events = mutableListOf<GameEvent>()

        fun cutForDeal() {
            check(state.phase == Phase.CUT_FOR_DEAL && !state.dealSettled) { "The deal is already settled" }
            val (yours, theirs) = FullDeck.shuffled(random)
            val dealer = when {
                yours.rank < theirs.rank -> Seat.YOU
                theirs.rank < yours.rank -> Seat.COMPUTER
                else -> null
            }
            val cut = PerSeat(yours, theirs)
            state = state.copy(dealCut = cut, dealer = dealer ?: state.dealer)
            events += GameEvent.DealCut(cut, dealer)
        }

        fun deal() {
            val dealer = when (state.phase) {
                Phase.CUT_FOR_DEAL -> state.dealer.also { check(state.dealSettled) { "Cut for deal first" } }
                Phase.SHOW -> state.nonDealer.also { check(state.nextCount == null) { "Hands are left to count" } }
                else -> error("Cannot deal during ${state.phase}")
            }
            state = state.dealFrom(FullDeck.shuffled(random), dealer)
            events += GameEvent.Dealt(dealer)
        }

        fun discard(seat: Seat, cards: List<Card>) {
            check(state.phase == Phase.DISCARD && !state.hasTossed(seat)) { "$seat has nothing to discard" }
            require(cards.size == 2 && cards.distinct().size == 2 && state.hands[seat].containsAll(cards)) {
                "$seat must discard two cards from their hand, not $cards"
            }
            state = state.copy(
                hands = state.hands.with(seat, state.hands[seat] - cards.toSet()),
                tossed = state.tossed.with(seat, cards.toList()),
            )
            events += GameEvent.Discarded(seat)
            if (state.hasTossed(seat.other)) state = state.copy(phase = Phase.CUT_STARTER)
        }

        fun cutStarter() {
            check(state.phase == Phase.CUT_STARTER) { "Cannot cut the starter during ${state.phase}" }
            val starter = state.deck.first()
            state = state.copy(
                phase = Phase.PLAY,
                starter = starter,
                deck = state.deck.drop(1),
                play = PlayState(turn = state.nonDealer),
            )
            events += GameEvent.StarterCut(starter)
            if (starter.rank == Rank.JACK) {
                peg(state.dealer, listOf(PegItem(PegKind.HEELS, 2, listOf(starter))))
            }
        }

        fun playCard(seat: Seat, card: Card) {
            check(state.phase == Phase.PLAY && play.turn == seat) { "It is not $seat's turn" }
            require(card in state.playable(seat)) { "$seat cannot play $card on ${play.count}" }

            play = play.copy(sequence = play.sequence + PlayedCard(seat, card))
            events += GameEvent.CardPlayed(seat, card, play.count)
            peg(seat, PegScorer.score(play.sequence.map { it.card }))

            val other = seat.other
            val otherHasCards = state.inHand(other).isNotEmpty()
            when {
                state.winner != null -> return
                !otherHasCards && state.inHand(seat).isEmpty() -> finishPlay(seat)
                play.count == COUNT_LIMIT -> restartCount()
                // The other player answers, even if all they can say is "go".
                otherHasCards && play.saidGo == null -> play = play.copy(turn = other)
                // They have said "go" or run out of cards, so this player carries on alone.
                state.playable(seat).isNotEmpty() -> Unit
                else -> awardGo()
            }
        }

        fun sayGo(seat: Seat) {
            check(state.phase == Phase.PLAY && play.turn == seat) { "It is not $seat's turn" }
            check(state.playable(seat).isEmpty()) { "$seat still has a card to play" }
            play = play.copy(saidGo = seat, turn = seat.other)
            events += GameEvent.SaidGo(seat)
            if (state.playable(seat.other).isEmpty()) awardGo()
        }

        fun count() {
            val turn = checkNotNull(state.nextCount) { "There is nothing to count" }
            val hand = state.shownHand(turn)
            state = state.copy(counted = state.counted + 1)
            events += GameEvent.HandCounted(hand)
            score(hand.owner, hand.score.total)
        }

        private var play: PlayState
            get() = checkNotNull(state.play)
            set(value) {
                state = state.copy(play = value)
            }

        /** Nobody can play under 31, so whoever laid the last card pegs one. */
        private fun awardGo() {
            val last = play.sequence.last()
            peg(last.seat, listOf(PegItem(PegKind.GO, 1, listOf(last.card))))
            if (state.winner == null) restartCount()
        }

        /** The player who did not lay the last card leads the next count, if they have any left. */
        private fun restartCount() {
            val last = play.sequence.last().seat
            val lead = if (state.inHand(last.other).isNotEmpty()) last.other else last
            play = PlayState(turn = lead, finished = play.finished + listOf(play.sequence))
            events += GameEvent.CountRestarted(lead)
        }

        private fun finishPlay(seat: Seat) {
            // Reaching exactly 31 has already pegged two and replaces the point for last card.
            if (play.count < COUNT_LIMIT) {
                peg(seat, listOf(PegItem(PegKind.LAST_CARD, 1, listOf(play.sequence.last().card))))
            }
            if (state.winner != null) return
            state = state.copy(phase = Phase.SHOW)
            events += GameEvent.PlayFinished
        }

        private fun peg(seat: Seat, items: List<PegItem>) {
            if (items.isEmpty()) return
            events += GameEvent.Pegged(seat, items)
            score(seat, items.sumOf { it.points })
        }

        private fun score(seat: Seat, points: Int) {
            if (points == 0) return
            val before = state.scores[seat]
            val after = minOf(before + points, GAME_POINTS)
            state = state.copy(
                scores = state.scores.with(seat, after),
                backPegs = state.backPegs.with(seat, before),
            )
            if (after == GAME_POINTS) {
                state = state.copy(phase = Phase.GAME_OVER, winner = seat)
                events += GameEvent.GameWon(seat, state.skunk)
            }
        }
    }

    private fun GameState.dealFrom(deck: List<Card>, dealer: Seat): GameState {
        require(deck.size == FullDeck.size && deck.toSet() == FullDeck.toSet()) { "Not a full deck" }
        val dealt = deck.take(12).withIndex()
        val nonDealerHand = dealt.filter { it.index % 2 == 0 }.map { it.value }.sortedWith(Card.ByRank)
        val dealerHand = dealt.filter { it.index % 2 == 1 }.map { it.value }.sortedWith(Card.ByRank)
        return GameState(
            phase = Phase.DISCARD,
            dealer = dealer,
            scores = scores,
            backPegs = backPegs,
            hands = PerSeat(nonDealerHand, nonDealerHand).with(dealer, dealerHand),
            deck = deck.drop(12),
        )
    }
}
