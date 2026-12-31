package app.cribbagecoach.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Test
import kotlin.test.assertTrue

/** Everything has to be easy to read, by the contrast that WCAG asks for. */
class PaletteTest {

    @Test
    fun `text stands out from what is behind it`() = with(Palette) {
        for (behind in background + raised) {
            check("onTable", onTable, behind, TEXT)
            check("onTableSoft", onTableSoft, behind, TEXT)
        }
        for (behind in background) {
            check("suitRedOnTable", suitRedOnTable, behind, TEXT)
            check("you", you, behind, TEXT)
            check("computer", computer, behind, TEXT)
        }
        for (behind in listOf(paper, paperLine)) {
            check("ink", ink, behind, TEXT)
            check("inkSoft", inkSoft, behind, TEXT)
        }
        for (text in listOf(suitRed, good, caution)) check("$text", text, paper, TEXT)
        check("onAction", onAction, action, TEXT)
        check("onPeg on you", onPeg, you, TEXT)
        check("onPeg on computer", onPeg, computer, TEXT)
    }

    @Test
    fun `pegs stand out from the board`() = with(Palette) {
        for (wood in board) {
            check("you", you, wood, SHAPE)
            check("computer", computer, wood, SHAPE)
        }
    }

    /** The first lesson calls them that. */
    @Test
    fun `your pegs are red and the computer's are blue`() = with(Palette) {
        assertTrue(you.red > maxOf(you.green, you.blue), "Yours are $you")
        assertTrue(computer.blue > maxOf(computer.red, computer.green), "The computer's are $computer")
    }

    private fun check(name: String, front: Color, behind: Color, needed: Float) {
        val (dark, light) = listOf(front.luminance(), behind.luminance()).sorted()
        val contrast = (light + 0.05f) / (dark + 0.05f)
        assertTrue(contrast >= needed, "$name has a contrast of $contrast on $behind")
    }

    private companion object {
        const val TEXT = 4.5f
        const val SHAPE = 3f
    }
}
