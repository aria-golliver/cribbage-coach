package app.cribbagecoach.session

import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.rules.cardsOf
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

/** Which choices are kept with a game, and what comes back when it is opened again. */
class RecordTest {

    @Test
    fun `it tells which moves were hinted and which were taken back`() = runTest {
        val sitting = Sitting(this, SavedGame(Hand.toss))
        sitting.session.askForHint()
        sitting.settle()
        sitting.choose("KH KS")
        sitting.settle()
        sitting.session.takeBack()
        sitting.choose("2S 3H")
        sitting.settle()

        val (first, second) = sitting.choices
        assertEquals(cardsOf("KH KS"), first.cards)
        assertEquals(Verdict.COSTLY, first.feedback.verdict)
        assertTrue(first.hinted && first.takenBack)
        assertEquals(cardsOf("2S 3H"), second.cards)
        assertEquals(Verdict.BEST, second.feedback.verdict)
        assertTrue(second.hinted && !second.takenBack)
        assertEquals(first.view, second.view)
    }

    @Test
    fun `games saved by the first version carry on`() = runTest {
        for (text in listOf(PLAIN_GAME, GUIDED_GAME)) {
            val saved = Json.decodeFromString<SavedGame>(text)
            assertEquals(text == GUIDED_GAME, saved.guided)
            assertEquals(emptyList(), saved.choices)

            val sitting = Sitting(this, saved)
            assertEquals(saved.game, sitting.table.game)
            assertTrue(sitting.table.canChoose)
            RandomPlayer(sitting, Random(1)).playToTheEnd()
            assertInStep(sitting.saves)
            assertEquals(1, sitting.choices.first().hand)
            assertNotEquals(1, sitting.choices.last().hand)
        }
    }

    /** Two games as the first version of the app wrote them. Only the line breaks are new. */
    private companion object {
        const val PLAIN_GAME = """{"game":{"phase":"PLAY","dealer":"COMPUTER","scores":{"you":22,"computer":29},
"backPegs":{"you":20,"computer":22},"hands":{"you":["2S","4C","5D","8H"],"computer":["3C","6C","JH","JS"]},
"tossed":{"you":["AH","KD"],"computer":["4H","8D"]},"deck":["3H","9D","5S","7D","9S","4S","9H","QS","6H","7S","3S",
"7C","4D","JC","9C","AC","2C","8C","KS","KH","JD","AS","6S","5C","KC","QD","10H","AD","5H","8S","2H","QH","10S","7H",
"3D","2D","QC","10D","10C"],"starter":"6D","play":{"turn":"YOU","sequence":[{"seat":"YOU","card":"4C"},
{"seat":"COMPUTER","card":"3C"},{"seat":"YOU","card":"8H"},{"seat":"COMPUTER","card":"6C"}]}}}"""

        const val GUIDED_GAME = """{"game":{"phase":"PLAY","dealer":"COMPUTER","scores":{"you":0,"computer":1},
"hands":{"you":["3C","6D","QS","KH"],"computer":["JD","QH","KC","KD"]},"tossed":{"you":["KS","2S"],
"computer":["3H","10D"]},"deck":["AC","2C","4C","5C","6C","7C","8C","9C","10C","JC","QC","AD","2D","3D","4D","5D","7D",
"8D","9D","QD","AH","2H","4H","5H","6H","7H","8H","9H","10H","JH","3S","4S","5S","6S","7S","8S","9S","10S","JS"],
"starter":"AS","play":{"turn":"YOU","finished":[[{"seat":"YOU","card":"6D"},{"seat":"COMPUTER","card":"KD"},
{"seat":"YOU","card":"3C"},{"seat":"COMPUTER","card":"JD"}]]}},"guided":true,
"seenNotes":["discard-non-dealer","starter","lead","second-card","go","restart"]}"""
    }
}
