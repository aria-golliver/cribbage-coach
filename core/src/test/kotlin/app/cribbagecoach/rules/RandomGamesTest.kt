package app.cribbagecoach.rules

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Plays whole games of random legal moves. [RefereedGame] checks every step against the rules. */
class RandomGamesTest {

    @Test
    fun `thousands of games follow the rules at every step`() {
        val seen = mutableMapOf<String, Int>()
        repeat(2_000) { seed -> playToTheEnd(RefereedGame(seed), seen) }
        repeat(6_000) { seed ->
            val random = Random(seed)
            val ahead = Seat.entries.random(random)
            val start = PerSeat(random.nextInt(50, 121), random.nextInt(50, 121)).with(ahead, random.nextInt(100, 121))
            playToTheEnd(RefereedGame(seed, start), seen)
        }

        val expected = listOf(
            "won by HEELS", "won by a card", "won by GO", "won by LAST_CARD",
            "won by NON_DEALER_HAND", "won by DEALER_HAND", "won by CRIB",
            "NONE", "SKUNK", "DOUBLE_SKUNK",
            "heels", "31 with the final card", "31 after a go", "pair or run after a go",
            "go when the opponent has no cards", "go called with no cards opposite",
            "same player leads again", "hand worth nothing",
        )
        assertEquals(emptyList(), expected - seen.keys, "$seen")
    }

    private fun playToTheEnd(game: RefereedGame, seen: MutableMap<String, Int>) {
        while (!game.isOver) {
            val before = game.state
            situations(before, game.step()).forEach { seen.merge(it, 1, Int::plus) }
        }
        assertEquals(GAME_POINTS, game.state.scores[checkNotNull(game.state.winner)])
    }

    /** Names the unusual things in a step, to prove that the random games really reach them. */
    private fun situations(before: GameState, step: Step): List<String> {
        val state = step.state
        val pegged = step.events.filterIsInstance<GameEvent.Pegged>().flatMap { it.items }.map { it.kind }
        val counted = step.events.filterIsInstance<GameEvent.HandCounted>().singleOrNull()?.hand
        val played = step.events.filterIsInstance<GameEvent.CardPlayed>().singleOrNull()
        val lead = step.events.filterIsInstance<GameEvent.CountRestarted>().singleOrNull()?.lead
        val isAfterGo = before.play?.saidGo != null

        return buildList {
            if (state.winner != null) {
                add(state.skunk.name)
                val bonus = pegged.lastOrNull { it in setOf(PegKind.HEELS, PegKind.GO, PegKind.LAST_CARD) }
                add("won by " + (counted?.turn ?: bonus ?: "a card"))
            }
            if (PegKind.HEELS in pegged && state.winner == null) add("heels")
            if (counted?.score?.total == 0) add("hand worth nothing")
            if (played != null) {
                val opponentIsOut = state.inHand(played.seat.other).isEmpty()
                if (played.count == COUNT_LIMIT && state.phase == Phase.SHOW) add("31 with the final card")
                if (played.count == COUNT_LIMIT && isAfterGo) add("31 after a go")
                if (isAfterGo && (PegKind.PAIR in pegged || PegKind.RUN in pegged)) add("pair or run after a go")
                if (PegKind.GO in pegged && opponentIsOut) add("go when the opponent has no cards")
                if (lead == played.seat) add("same player leads again")
            }
            val caller = step.events.filterIsInstance<GameEvent.SaidGo>().singleOrNull()?.seat
            if (caller != null && before.inHand(caller.other).isEmpty()) add("go called with no cards opposite")
        }
    }

    @Test
    fun `a saved game carries on exactly where it was`() {
        repeat(150) { seed ->
            val game = RefereedGame(seed)
            while (!game.isOver) {
                game.step()
                val restored = Json.decodeFromString<GameState>(Json.encodeToString(game.state))
                assertEquals(game.state, restored)
                game.state = restored
            }
        }
    }

    @Test
    fun `every illegal action is refused and every legal one accepted`() {
        repeat(40) { seed ->
            val random = Random(seed)
            val game = RefereedGame(seed)
            while (!game.isOver) {
                assertOnlyLegalActionsWork(game, random)
                game.step()
            }
            assertOnlyLegalActionsWork(game, random)
        }
    }

    private fun assertOnlyLegalActionsWork(game: RefereedGame, random: Random) {
        val simple = listOf(GameAction.CutForDeal, GameAction.Deal, GameAction.CutStarter, GameAction.Count)
        val bySeat = Seat.entries.flatMap { seat ->
            FullDeck.map { GameAction.PlayCard(seat, it) } +
                discardsToTry(game.state, seat, random).map { GameAction.Discard(seat, it) } +
                GameAction.SayGo(seat)
        }
        for (action in simple + bySeat) {
            val result = runCatching { game.engine.apply(game.state, action) }
            val message = "$action during ${game.state}"
            assertEquals(isLegal(game.reference, action), result.isSuccess, message)
            result.exceptionOrNull()?.let {
                assertTrue(it is IllegalArgumentException || it is IllegalStateException, "$it for $message")
            }
        }
    }

    private fun discardsToTry(state: GameState, seat: Seat, random: Random): List<List<Card>> {
        val own = state.hands[seat].shuffled(random)
        val theirs = state.hands[seat.other].random(random)
        return listOf(
            own.take(2), own.takeLast(2), own.take(1), own.take(3), emptyList(),
            listOf(own[0], own[0]), listOf(own[0], theirs), listOf(own[0], state.deck.random(random)),
        )
    }

    private fun isLegal(reference: ReferenceGame, action: GameAction): Boolean = when (action) {
        GameAction.CutForDeal -> false
        GameAction.Deal -> reference.phase == Phase.SHOW && reference.counted == 3
        GameAction.CutStarter -> reference.phase == Phase.CUT_STARTER
        GameAction.Count -> reference.phase == Phase.SHOW && reference.counted < 3
        is GameAction.Discard ->
            reference.phase == Phase.DISCARD && action.seat !in reference.tossed &&
                action.cards.size == 2 && action.cards[0] != action.cards[1] &&
                reference.kept.getValue(action.seat).containsAll(action.cards)
        is GameAction.PlayCard ->
            reference.phase == Phase.PLAY && reference.turn == action.seat &&
                action.card in reference.canPlay(action.seat)
        is GameAction.SayGo ->
            reference.phase == Phase.PLAY && reference.turn == action.seat &&
                reference.canPlay(action.seat).isEmpty()
    }

    @Test
    fun `a player's view shows everything they know and nothing hidden`() {
        repeat(200) { seed ->
            val random = Random(seed)
            val game = RefereedGame(seed)
            while (!game.isOver) {
                Seat.entries.forEach { assertViewIsFair(game.state, it, random) }
                game.step()
            }
            Seat.entries.forEach { assertViewIsFair(game.state, it, random) }
        }
    }

    private fun assertViewIsFair(state: GameState, seat: Seat, random: Random) {
        val view = state.viewFor(seat)
        val theirCards = state.inHand(seat.other)
        val hidden = theirCards + state.tossed[seat.other] + state.deck

        assertEquals(state.inHand(seat), view.hand)
        assertEquals(state.tossed[seat], view.tossed)
        assertEquals(state.starter, view.starter)
        assertEquals(state.play?.played.orEmpty(), view.finished.flatten() + view.sequence)
        assertEquals(theirCards.size, view.opponentCards)
        assertEquals(state.scores[seat] to state.scores[seat.other], view.score to view.opponentScore)
        assertEquals(state.dealer == seat, view.isDealer)
        if (state.phase == Phase.PLAY) {
            assertEquals(state.playable(seat), view.playable)
            assertEquals(state.play?.count, view.count)
            assertEquals(state.play?.saidGo == seat.other, view.opponentSaidGo)
        }

        assertEquals(hidden.toSet(), view.unseen.toSet())
        assertEquals(hidden.size, view.unseen.size)
        assertFalse(hidden.any { "$it" in "$view" }, "$view shows one of $hidden")

        // Swapping the hidden cards around must not change the view, not even the order of a list.
        val swapped = hidden.shuffled(random)
        val (theirNewHand, rest) = swapped.take(theirCards.size) to swapped.drop(theirCards.size)
        val tossedCount = state.tossed[seat.other].size
        val other = state.copy(
            hands = state.hands.with(seat.other, state.hands[seat.other] - theirCards.toSet() + theirNewHand),
            tossed = state.tossed.with(seat.other, rest.take(tossedCount)),
            deck = rest.drop(tossedCount),
        )
        assertEquals(view, other.viewFor(seat))
        assertEquals(view.unseen, other.viewFor(seat).unseen)
    }
}
