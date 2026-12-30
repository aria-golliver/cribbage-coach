package app.cribbagecoach.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import app.cribbagecoach.session.Look

/** Every color of a look, named for what it is used on. Anything to read is on the table or on paper. */
@Immutable
class Palette(
    val isLight: Boolean,

    /** From the top of the screen to the bottom. */
    val background: List<Color>,
    val raised: Color,
    /** Behind a button that cannot be pressed yet. */
    val idle: Color,
    val onTable: Color,
    val onTableSoft: Color,
    val suitRedOnTable: Color,
    val outline: Color,
    val outlineFaint: Color,

    val paper: Color,
    val paperLine: Color,
    val ink: Color,
    val inkSoft: Color,
    val suitRed: Color,
    val good: Color,
    val caution: Color,

    /** The main button, and whatever is selected. */
    val action: Color,
    val onAction: Color,

    val board: List<Color>,
    val hole: Color,
    /** The arrows that show which way the pegs go. */
    val arrow: Color,
    /** Peg colors, told apart by lightness or hue as well as by lane. */
    val you: Color,
    val computer: Color,
    val onPeg: Color,
) {
    val table: Color get() = background.first()
}

val Look.palette: Palette
    get() = when (this) {
        Look.CUTE -> Cute
        Look.CLASSIC -> Classic
    }

/** Strawberry milk and lavender. */
private val Cute = Palette(
    isLight = true,
    background = listOf(Color(0xFFFFE3EC), Color(0xFFF3E6FB), Color(0xFFDDEBFF)),
    raised = Color(0xFFFFFFFF),
    idle = Color(0xFFE3D9F3),
    onTable = Color(0xFF4B3C78),
    onTableSoft = Color(0xFF6A5B94),
    suitRedOnTable = Color(0xFFC2255C),
    outline = Color(0xFF8D7DB8),
    outlineFaint = Color(0xFFDCD0EE),
    paper = Color(0xFFFFFDFB),
    paperLine = Color(0xFFF6E8F2),
    ink = Color(0xFF3F3266),
    inkSoft = Color(0xFF6E5F8F),
    suitRed = Color(0xFFCF2A66),
    good = Color(0xFF1F7A5A),
    caution = Color(0xFFA34700),
    action = Color(0xFFCF2A66),
    onAction = Color(0xFFFFFFFF),
    board = listOf(Color(0xFFFFDDBF), Color(0xFFF8C79F)),
    hole = Color(0xFFA0623F),
    arrow = Color(0xFF8A4F30),
    you = Color(0xFFC2255C),
    computer = Color(0xFF1F6AA8),
    onPeg = Color(0xFFFFFFFF),
)

/** Green felt, paper and a walnut board. */
private val Classic = Palette(
    isLight = false,
    background = listOf(Color(0xFF17392F), Color(0xFF0F2922)),
    raised = Color(0xFF22503F),
    idle = Color(0xFF22503F),
    onTable = Color(0xFFF3EFE3),
    onTableSoft = Color(0xFFBACDC3),
    suitRedOnTable = Color(0xFFFF9C8F),
    outline = Color(0xFF6F9484),
    outlineFaint = Color(0xFF35614F),
    paper = Color(0xFFFAF5E9),
    paperLine = Color(0xFFEBE1CB),
    ink = Color(0xFF231F1A),
    inkSoft = Color(0xFF5E564B),
    suitRed = Color(0xFFB3261E),
    good = Color(0xFF276343),
    caution = Color(0xFF8A4B00),
    action = Color(0xFFEFB84F),
    onAction = Color(0xFF231F1A),
    board = listOf(Color(0xFF74492D), Color(0xFF4D2D1B)),
    hole = Color(0xFF24130A),
    arrow = Color(0xFFE8CFAE),
    you = Color(0xFFEFB84F),
    computer = Color(0xFF9CD0F5),
    onPeg = Color(0xFF231F1A),
)
