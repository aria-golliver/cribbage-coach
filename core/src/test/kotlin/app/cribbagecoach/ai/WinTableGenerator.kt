package app.cribbagecoach.ai

import java.io.DataOutputStream
import java.io.File
import kotlin.math.roundToInt
import kotlin.test.Test
import org.junit.Assume.assumeTrue

/**
 * Writes the file that [WinTable] reads. Run it again if the Standard computer ever plays differently.
 *
 * It is skipped in a normal test run. This takes a few minutes:
 *
 *     WIN_TABLE=1 gradle :core:test --rerun --tests '*WinTableGenerator*'
 */
class WinTableGenerator {

    @Test
    fun `generate the table`() {
        assumeTrue(System.getenv("WIN_TABLE") != null)

        val file = File("src/main/resources${WinTable.PATH}")
        file.parentFile.mkdirs()
        DataOutputStream(file.outputStream().buffered()).use { numbers ->
            for (row in WinSimulation.run(DEALS, seed = 1)) for (chance in row) {
                numbers.writeShort((chance * WinTable.SCALE).roundToInt())
            }
        }
    }

    private companion object {
        const val DEALS = 200_000
    }
}
