package app.cribbagecoach.ai

import app.cribbagecoach.rules.Rank
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.test.Test
import org.junit.Assume.assumeTrue

/**
 * Works out the numbers in [CribAverages]. Each round discards by the table from the round before,
 * starting with the one in the code, so run it again if the last round still moves anything much.
 *
 * It is skipped in a normal test run. This takes a couple of minutes and leaves the tables in
 * core/build/crib-averages.txt:
 *
 *     CRIB_AVERAGES=1 gradle :core:test --rerun --tests '*CribAveragesGenerator*'
 */
class CribAveragesGenerator {

    @Test
    fun `generate the tables`() {
        assumeTrue(System.getenv("CRIB_AVERAGES") != null)

        val report = StringBuilder()
        var tables = CribTables.embedded()
        for (round in 1..ROUNDS) {
            val next = CribSimulation.run(tables, DEALS, seed = round * 1_000_000)
            report.appendLine("Round $round moved an average by up to ${largestChange(tables, next).twoDecimals()}")
            tables = next
        }
        report.appendLine().appendLine("Your own crib").appendLine(tables.own.asRows())
        report.appendLine("The other player's crib").appendLine(tables.theirs.asRows())
        File("build/crib-averages.txt").writeText(report.toString())
    }

    private fun largestChange(before: CribTables, after: CribTables): Double = RankPairs.maxOf { (a, b) ->
        maxOf(
            abs(before.of(a, b, ownCrib = true) - after.of(a, b, ownCrib = true)),
            abs(before.of(a, b, ownCrib = false) - after.of(a, b, ownCrib = false)),
        )
    }

    private fun CribTable.asRows(): String = Rank.entries.joinToString("\n") { a ->
        Rank.entries.filter { it <= a }.joinToString(" ") { b -> this[a.order][b.order].twoDecimals() }
    }

    private fun Double.twoDecimals(): String = String.format(Locale.ROOT, "%.2f", this)

    private companion object {
        const val ROUNDS = 4
        const val DEALS = 400_000
    }
}
