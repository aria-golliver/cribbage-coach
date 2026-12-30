package app.cribbagecoach.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Strawberry milk and lavender. Every color is named for what it is used on, and anything to read is on the table
 * or on paper.
 */
object Palette {
    /** From the top of the screen to the bottom. */
    val background = listOf(Color(0xFFFFE3EC), Color(0xFFF3E6FB), Color(0xFFDDEBFF))
    val table = background.first()
    val raised = Color(0xFFFFFFFF)

    /** Behind a button that cannot be pressed yet. */
    val idle = Color(0xFFE3D9F3)
    val onTable = Color(0xFF4B3C78)
    val onTableSoft = Color(0xFF6A5B94)
    val suitRedOnTable = Color(0xFFC2255C)

    /** Over the table while a note is in front of it. */
    val shade = Color(0x99241A45)
    val outline = Color(0xFF8D7DB8)
    val outlineFaint = Color(0xFFDCD0EE)

    val paper = Color(0xFFFFFDFB)
    val paperLine = Color(0xFFF6E8F2)
    val ink = Color(0xFF3F3266)
    val inkSoft = Color(0xFF6E5F8F)
    val suitRed = Color(0xFFCF2A66)
    val good = Color(0xFF1F7A5A)
    val caution = Color(0xFFA34700)

    /** The main button, and whatever is selected. */
    val action = Color(0xFFCF2A66)
    val onAction = Color(0xFFFFFFFF)

    val board = listOf(Color(0xFFFFDDBF), Color(0xFFF8C79F))
    val hole = Color(0xFFA0623F)

    /** The arrows that show which way the pegs go. */
    val arrow = Color(0xFF8A4F30)

    /** Peg colors, told apart by hue as well as by lane. */
    val you = Color(0xFFC2255C)
    val computer = Color(0xFF1F6AA8)
    val onPeg = Color(0xFFFFFFFF)
}
