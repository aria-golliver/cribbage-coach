package app.cribbagecoach.session

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class NarratorTest {

    private fun assertButton(label: String, game: GameState, selected: String = "", enabled: Boolean = true) =
        assertEquals(TableAction(label, enabled), Narrator.mainButton(game, cardsOf(selected)))

    @Test
    fun `the main button says what it does before the play`() {
        val (seven, eight) = cardsOf("7C 8C")
        val start = NewGame.game
        assertButton("Cut for deal", start)
        assertButton("Cut again", start.copy(dealCut = PerSeat(seven, Card.parse("7D"))))
        assertButton("Deal the cards", start.copy(dealCut = PerSeat(seven, eight)))

        assertButton("Choose two for the crib", Hand.toss, selected = "KH", enabled = false)
        assertButton("Toss to the computer's crib", Hand.toss, selected = "KH KS")
        assertButton("Toss to your crib", Hand.toss.copy(dealer = Seat.YOU), selected = "KH KS")
        assertButton("Cut the starter", Hand.lead.copy(phase = Phase.CUT_STARTER))
    }

    @Test
    fun `the main button says what it does in the play`() {
        val ten = Card.parse("10C")
        assertButton("Choose a card to play", Hand.lead, enabled = false)
        assertButton("Play $ten to make 10", Hand.lead, selected = "10C")
        assertButton("Play $ten to make 31", Hand.twentyOne, selected = "10C")

        // At 26, all that is left to play is the ten.
        val play = assertNotNull(Hand.twentyOne.play)
        val five = PlayedCard(Seat.YOU, Card.parse("5D"))
        assertButton("Say \"go\"", Hand.twentyOne.copy(play = play.copy(sequence = play.sequence + five)))
    }

    @Test
    fun `the main button says what it does after the play`() {
        val show = Hand.lead.copy(phase = Phase.SHOW)
        assertButton("Count your hand", show)
        assertButton("Count the computer's hand", show.copy(counted = 1))
        assertButton("Count the computer's crib", show.copy(counted = 2))
        assertButton("Deal the next hand", show.copy(counted = 3))
        assertButton("Count your crib", show.copy(dealer = Seat.YOU, counted = 2))
        assertButton("Play again", show.copy(phase = Phase.GAME_OVER))
    }
}
