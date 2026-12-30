package app.cribbagecoach.rules

import kotlin.test.Test
import kotlin.test.assertEquals

class HandDistributionTest {

    /** Counts all 12,994,800 hand-and-starter combinations against the published distribution. */
    @Test
    fun `every possible hand scores as published`() {
        val expected = mapOf(
            0 to 1_009_008, 1 to 99_792, 2 to 2_813_796, 3 to 505_008, 4 to 2_855_676, 5 to 697_508,
            6 to 1_800_268, 7 to 751_324, 8 to 1_137_236, 9 to 361_224, 10 to 388_740, 11 to 51_680,
            12 to 317_340, 13 to 19_656, 14 to 90_100, 15 to 9_168, 16 to 58_248, 17 to 11_196,
            18 to 2_708, 20 to 8_068, 21 to 2_496, 22 to 444, 23 to 356, 24 to 3_680, 28 to 76, 29 to 4,
        )

        // Hands that differ only by swapping suits score the same, but counting them all is quick.
        val tally = IntArray(30)
        (0 until 49).toList().parallelStream().map { a ->
            val counts = IntArray(30)
            for (b in a + 1 until 52) for (c in b + 1 until 52) for (d in c + 1 until 52) {
                val hand = listOf(FullDeck[a], FullDeck[b], FullDeck[c], FullDeck[d])
                for (s in 0 until 52) {
                    if (s != a && s != b && s != c && s != d) counts[HandScorer.points(hand, FullDeck[s])]++
                }
            }
            counts
        }.toList().forEach { counts -> counts.forEachIndexed { points, n -> tally[points] += n } }

        assertEquals(expected, tally.withIndex().filter { it.value > 0 }.associate { it.index to it.value })
    }
}
