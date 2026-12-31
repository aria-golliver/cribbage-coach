package app.cribbagecoach.coach

import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.ShowTurn
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GuideTest {

    /** The order the notes can come up in during one hand. Those in a group take turns or never meet. */
    private val stages = listOf(
        setOf("discard-dealer", "discard-non-dealer"),
        setOf("starter"),
        setOf("heels", "lead", "answer-lead", "second-card", "go", "computer-go", "restart"),
        setOf("count-non-dealer"),
        setOf("count-dealer"),
        setOf("count-crib"),
        setOf("next-deal"),
    )

    @Test
    fun `notes follow the course of every hand`() {
        val shown = mutableSetOf<String>()
        randomGames(200).forEach { game ->
            game.splitIntoHands().forEach { hand ->
                val notes = hand.mapNotNull { Guide.noteFor(it) }
                val order = notes.map { note -> stages.indexOfFirst { note.id in it } }
                assertEquals(order.sorted(), order, "$notes")
                assertTrue(order.first() == 0 && 1 in order, "$notes")
                if (hand.last().phase == Phase.SHOW) assertEquals(stages.indices.toList(), order.distinct())
                notes.mapTo(shown) { it.id }
            }
        }
        assertEquals(stages.flatten().toSet(), shown)
    }

    @Test
    fun `notes read well and are true when they appear`() {
        randomGames(200).flatten().forEach { state ->
            val note = Guide.noteFor(state) ?: return@forEach
            assertReadable(note.title, note.text)
            assertTrue(isTimely(note, state), "$note\n$state")
            check(note, state)
        }
    }

    @Test
    fun `there is nothing to explain once the game is over or before it starts`() {
        randomGames(20).forEach { game ->
            assertNull(Guide.noteFor(game.last()))
            assertNull(Guide.noteFor(game.first()))
        }
    }

    @Test
    fun `nothing is said about cards the player cannot see`() {
        randomGames(200).flatten().forEach { state ->
            val note = Guide.noteFor(state) ?: return@forEach
            val seen = state.hands.you + state.play?.played.orEmpty().map { it.card } + listOfNotNull(state.starter)
            assertTrue(seen.containsAll(cardsIn(note.text)), "$note\n$state")
        }
    }

    private fun isTimely(note: GuideNote, state: GameState): Boolean {
        val play = state.play
        val isYourTurn = play?.turn == Seat.YOU
        return when (note.id) {
            "discard-dealer" -> state.phase == Phase.DISCARD && state.dealer == Seat.YOU
            "discard-non-dealer" -> state.phase == Phase.DISCARD && state.dealer == Seat.COMPUTER
            "starter" -> state.crib.size == 4 && state.starter == null
            "heels" -> state.starter?.rank == Rank.JACK && play?.played?.size == 0
            "lead" -> isYourTurn && state.nonDealer == Seat.YOU && play.played.isEmpty()
            "answer-lead" -> isYourTurn && play.sequence.single().seat == Seat.COMPUTER
            "second-card" -> isYourTurn && play.played.size == 2
            "go" -> state.mustSayGo(Seat.YOU)
            "computer-go" -> isYourTurn && play.saidGo == Seat.COMPUTER && state.playable(Seat.YOU).isNotEmpty()
            "restart" -> play?.count == 0 && play.finished.isNotEmpty()
            "count-non-dealer" -> state.nextCount == ShowTurn.NON_DEALER_HAND
            "count-dealer" -> state.nextCount == ShowTurn.DEALER_HAND
            "count-crib" -> state.nextCount == ShowTurn.CRIB
            "next-deal" -> state.phase == Phase.SHOW && state.nextCount == null
            else -> false
        }
    }

    private fun check(note: GuideNote, state: GameState) {
        // It lies at the bottom of the table then, away from the starter.
        assertEquals(note.id in listOf("starter", "heels"), note.isAboutStarter, note.id)
        val spoken = Spoken(note.text, state)
        val youDeal = state.dealer == Seat.YOU
        val lastRound = state.play?.finished?.lastOrNull().orEmpty()

        spoken.claim("You are the dealer|That is you this time|You dealt|the computer deals next") { youDeal }
        spoken.claim("computer is dealing|The computer dealt|you deal next|did not deal starts") { !youDeal }
        spoken.claim("You go first") { !youDeal }
        spoken.claim("The computer goes first") { youDeal }
        spoken.claim("dealer's hand, which is (yours|the computer's)") { (whose) -> (whose == "yours") == youDeal }
        spoken.claim("count is (\\d+)|cards fit on (\\d+)") { counts -> state.play?.count.toString() in counts }
        spoken.claim("bring(?:ing)? it to 15") { state.play?.count in 5..14 }
        spoken.claim("No single card makes 15") { state.play?.count !in 5..14 }
        spoken.claim("No single card makes 15 or 31") { state.play?.count !in 21..30 }
        spoken.claim("The count reached 31") { lastRound.sumOf { it.card.rank.value } == 31 }
        spoken.claim("because (you|the computer) laid the last card") { (who) ->
            val last = lastRound.last().seat
            last == (if (who == "you") Seat.YOU else Seat.COMPUTER) && state.play?.turn == last.other
        }
        spoken.claim("You lead this time") { state.play?.turn == Seat.YOU }
        spoken.claim("The computer leads this time") { state.play?.turn == Seat.COMPUTER }
        spoken.claim("The computer has no cards left") { state.inHand(Seat.COMPUTER).isEmpty() }
        spoken.claim("You have no cards left") { state.inHand(Seat.YOU).isEmpty() }
    }

    private fun randomGames(count: Int): List<List<GameState>> {
        val random = Random(31)
        val engine = GameEngine(random)
        val players = randomPlayers(random)
        return List(count) { engine.stepsFrom(engine.newGame(), players, players).map { it.state }.toList() }
    }

    /** Leaves out the cut for deal, and starts a new list at each state with a fresh deal. */
    private fun List<GameState>.splitIntoHands(): List<List<GameState>> {
        val starts = indices.filter { this[it].phase == Phase.DISCARD && this[it].crib.isEmpty() }
        return starts.zip(starts.drop(1) + size).map { (from, to) -> subList(from, to) }
    }
}
