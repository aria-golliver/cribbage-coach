package app.cribbagecoach.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.cribbagecoach.session.Look
import org.junit.Test
import kotlin.test.assertTrue

/** Every look has to be easy to read, by the contrast that WCAG asks for. */
class PaletteTest {

    @Test
    fun `text stands out from what is behind it`() = forEachLook { look, colors ->
        with(colors) {
            for (behind in background + raised) {
                check(look, "onTable", onTable, behind, TEXT)
                check(look, "onTableSoft", onTableSoft, behind, TEXT)
            }
            for (behind in background) {
                check(look, "suitRedOnTable", suitRedOnTable, behind, TEXT)
                check(look, "you", you, behind, TEXT)
                check(look, "computer", computer, behind, TEXT)
            }
            for (behind in listOf(paper, paperLine)) {
                check(look, "ink", ink, behind, TEXT)
                check(look, "inkSoft", inkSoft, behind, TEXT)
            }
            for (text in listOf(suitRed, good, caution)) check(look, "$text", text, paper, TEXT)
            check(look, "onAction", onAction, action, TEXT)
            check(look, "onPeg on you", onPeg, you, TEXT)
            check(look, "onPeg on computer", onPeg, computer, TEXT)
        }
    }

    @Test
    fun `pegs stand out from the board`() = forEachLook { look, colors ->
        for (wood in colors.board) {
            check(look, "you", colors.you, wood, SHAPE)
            check(look, "computer", colors.computer, wood, SHAPE)
        }
    }

    private fun forEachLook(test: (Look, Palette) -> Unit) = Look.entries.forEach { test(it, it.palette) }

    private fun check(look: Look, name: String, front: Color, behind: Color, needed: Float) {
        val (dark, light) = listOf(front.luminance(), behind.luminance()).sorted()
        val contrast = (light + 0.05f) / (dark + 0.05f)
        assertTrue(contrast >= needed, "$look: $name has a contrast of $contrast on $behind")
    }

    private companion object {
        const val TEXT = 4.5f
        const val SHAPE = 3f
    }
}
