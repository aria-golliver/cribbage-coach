package app.cribbagecoach.review

import app.cribbagecoach.ai.Level
import app.cribbagecoach.coach.Choice
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Seat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class GameRecordTest {

    private fun record(choices: List<Choice> = emptyList(), scores: PerSeat<Int> = PerSeat(121, 98)) =
        GameRecord(endedAt = 1_798_000_000_000, scores, Level.STANDARD, choices)

    @Test
    fun `whoever got to 121 won`() {
        assertEquals(Seat.YOU, record(scores = PerSeat(121, 120)).winner)
        assertEquals(Seat.COMPUTER, record(scores = PerSeat(60, 121)).winner)
    }

    @Test
    fun `a move that was taken back only counts as that`() {
        val choices = listOf(
            choice(1, Verdict.COSTLY, cost = 0.3, takenBack = true),
            choice(1, Verdict.BEST),
            choice(2, Verdict.FINE),
            choice(3, Verdict.COSTLY, cost = 0.1),
            choice(4, Verdict.BEST),
        )
        val record = record(choices)
        assertEquals(choices.drop(1), record.stood)
        assertEquals(1, record.takenBack)
        assertEquals(2, record.asGoodAsAny)
        assertEquals(listOf(choices[3]), record.costliest)
    }

    @Test
    fun `a hint counts where the player asked for it, not after a move was taken back`() {
        val choices = listOf(
            choice(1, Verdict.BEST, hinted = true),
            choice(2, Verdict.COSTLY, takenBack = true),
            choice(2, Verdict.BEST, hinted = true),
            choice(3, Verdict.BEST, hinted = true, takenBack = true),
            choice(3, Verdict.FINE, hinted = true),
            choice(4, Verdict.BEST),
        )
        assertEquals(2, record(choices).hints)
    }

    @Test
    fun `the summary goes with what there is to look at below it`() {
        val best = choice(1, Verdict.BEST)
        val fine = choice(2, Verdict.FINE)
        val costly = choice(3, Verdict.COSTLY, cost = 0.1)
        val hinted = choice(4, Verdict.BEST, hinted = true)
        val takenBack = choice(5, Verdict.COSTLY, takenBack = true)
        val good = listOf(best, best, best)
        val said = mapOf(
            good to "All 3 of your choices were as good as any.",
            good + fine to "3 of your 4 choices were as good as any. The other one did not cost you much.",
            good + fine + fine to "3 of your 5 choices were as good as any. None of the others cost you much.",
            good + costly to "3 of your 4 choices were as good as any. This one cost you the most.",
            good + costly + fine + costly to "3 of your 6 choices were as good as any. These 2 cost you the most.",
            good + hinted to "All 4 of your choices were as good as any. You asked for a hint once.",
            good + hinted + hinted + hinted + takenBack to
                "All 6 of your choices were as good as any. You asked for a hint 3 times. You took one move back.",
            emptyList<Choice>() to "This game began in an older version of the app, which did not keep your choices.",
        )
        assertEquals(said, said.mapValues { (choices) -> record(choices).summary() })
    }

    @Test
    fun `the three costliest choices are the ones to look at again`() {
        val costs = listOf(0.02, 0.07, 0.01, 0.09, 0.04)
        val record = record(costs.mapIndexed { number, cost -> choice(number, Verdict.COSTLY, cost) })
        assertEquals(listOf(0.09, 0.07, 0.04), record.costliest.map { it.feedback.cost })
    }

    @Test
    fun `each position with a costly choice is there to practice on, once`() {
        val choices = listOf(
            choice(1, Verdict.COSTLY, cost = 0.02, takenBack = true),
            choice(1, Verdict.COSTLY, cost = 0.03),
            choice(2, Verdict.FINE),
            choice(3, Verdict.COSTLY, cost = 0.04, takenBack = true),
            choice(3, Verdict.BEST),
        )
        assertEquals(listOf(1, 3).map { Question(position(it), isFromGame = true) }, record(choices).mistakes)
        assertEquals(emptyList(), record().mistakes)
    }

    @Test
    fun `a game can be without costly choices, or without any`() {
        val careful = record(listOf(choice(1, Verdict.BEST), choice(2, Verdict.FINE, cost = 0.01)))
        assertEquals(2, careful.stood.size)
        assertEquals(emptyList(), careful.costliest)

        val old = record()
        assertEquals(listOf(0, 0, 0), listOf(old.stood.size, old.asGoodAsAny, old.takenBack))
        assertEquals(emptyList(), old.costliest)
    }

    @Test
    fun `a finished game can be stored and read back`() {
        val serializer = GameRecord.serializer()
        val record = record(randomGame(seed = 1))
        assertTrue(record.choices.any { it.isDiscard } && record.choices.any { !it.isDiscard })
        assertEquals(record, Json.decodeFromString(serializer, Json.encodeToString(serializer, record)))

        val withoutChoices = """{"endedAt":5,"scores":{"you":121,"computer":70},"level":"EASY"}"""
        assertEquals(GameRecord(5, PerSeat(121, 70), Level.EASY), Json.decodeFromString(serializer, withoutChoices))
    }
}
