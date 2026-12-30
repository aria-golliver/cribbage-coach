package app.cribbagecoach.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.ui.theme.Palette
import app.cribbagecoach.ui.theme.palette

private const val STREET = 30
private const val STREETS = 4

/** Space between groups of five holes, in holes. */
private const val GROUP_GAP = 0.6f
private const val STREET_GAP = 0.8f
private const val MARGIN = 0.9f

/** The start hole and hole 121 sit in a column of their own at the left. */
private const val END_COLUMN = 1.5f

/** Room at the right for the arrows around the bends. */
private const val TURN_COLUMN = 1.1f
private const val COLUMNS = MARGIN * 2 + END_COLUMN + STREET + GROUP_GAP * 5 + TURN_COLUMN
private const val ROWS = MARGIN * 2 + STREETS * 2 + STREET_GAP * (STREETS - 1)

/**
 * A cribbage board as one track that snakes through four streets of thirty holes, finishing at the
 * left of the bottom street, with arrows where it turns. The computer has the upper lane of each street.
 */
@Composable
fun Board(scores: PerSeat<Int>, backPegs: PerSeat<Int>, modifier: Modifier = Modifier) {
    val yours by animateFloatAsState(scores.you.toFloat(), tween(PEG_MILLIS), label = "your peg")
    val theirs by animateFloatAsState(scores.computer.toFloat(), tween(PEG_MILLIS), label = "computer's peg")
    val shape = RoundedCornerShape(10.dp)
    val colors = palette
    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(COLUMNS / ROWS)
            .shadow(4.dp, shape)
            .clip(shape)
            .background(Brush.verticalGradient(colors.board))
            .semantics {
                contentDescription = "Board. You have ${scores.you}, the computer has ${scores.computer}, " +
                    "first to $GAME_POINTS wins."
            },
    ) {
        val hole = size.width / COLUMNS
        drawGrain()
        drawArrows(hole, colors.arrow)
        for (seat in Seat.entries) {
            val color = colors.peg(seat)
            for (n in 0..GAME_POINTS) {
                val center = holeAt(n, seat) * hole
                val isEnd = n == 0 || n == GAME_POINTS
                if (isEnd) drawCircle(color.copy(alpha = 0.35f), hole * 0.42f, center)
                drawCircle(colors.hole, hole * 0.21f, center)
                if (n % 5 == 0 && !isEnd) drawCircle(color.copy(alpha = 0.55f), hole * 0.12f, center)
            }
        }
        for (seat in Seat.entries) {
            val front = if (seat == Seat.YOU) yours else theirs
            drawPeg(pointAt(backPegs[seat].toFloat(), seat) * hole, hole, colors.peg(seat), isFront = false)
            drawPeg(pointAt(front, seat) * hole, hole, colors.peg(seat), isFront = true)
        }
    }
}

private const val PEG_MILLIS = 700

fun Palette.peg(seat: Seat): Color = if (seat == Seat.YOU) you else computer

private fun DrawScope.drawGrain() {
    for (i in 1..9) {
        val y = size.height * i / 10f
        drawLine(Color(0x14000000), Offset(0f, y), Offset(size.width, y + size.height * 0.05f), size.height * 0.012f)
    }
}

/** Shows the way from the start, around each bend and into the last hole. */
private fun DrawScope.drawArrows(hole: Float, color: Color) {
    fun middleOf(street: Int) = laneY(street, 0) + 0.5f
    val first = middleOf(0)
    val last = middleOf(STREETS - 1)
    // Halfway between the end column and the holes next to it.
    val gap = MARGIN + 0.5f + END_COLUMN / 2
    drawArrow(hole, color, Offset(gap + 0.35f, first), forward = 1f) { moveTo(gap - 0.25f, first) }
    for (street in 0 until STREETS - 1) {
        val side = if (street % 2 == 0) 1f else -1f
        val edge = if (side > 0) COLUMNS - MARGIN - TURN_COLUMN + 0.1f else MARGIN + END_COLUMN - 0.1f
        // Bends out past the holes and comes back pointing along the next street.
        drawArrow(hole, color, Offset(edge, middleOf(street + 1)), forward = -side) {
            moveTo(edge, middleOf(street))
            cubicTo(
                edge + side * 1.5f, middleOf(street),
                edge + side * 1.5f, middleOf(street + 1),
                edge + side * 0.1f, middleOf(street + 1),
            )
        }
    }
    drawArrow(hole, color, Offset(gap - 0.25f, last), forward = -1f) { moveTo(gap + 0.35f, last) }
}

/** An arrow along [path] to [tip], measured in holes. [forward] is 1 to point right and -1 to point left. */
private fun DrawScope.drawArrow(hole: Float, color: Color, tip: Offset, forward: Float, path: Path.() -> Unit) {
    val line = Path().apply {
        path()
        lineTo(tip.x, tip.y)
        moveTo(tip.x - forward * ARROWHEAD, tip.y - ARROWHEAD)
        lineTo(tip.x, tip.y)
        lineTo(tip.x - forward * ARROWHEAD, tip.y + ARROWHEAD)
        transform(Matrix().apply { scale(hole, hole) })
    }
    drawPath(line, color, style = Stroke(hole * 0.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private const val ARROWHEAD = 0.42f

private fun DrawScope.drawPeg(center: Offset, hole: Float, color: Color, isFront: Boolean) {
    val radius = hole * if (isFront) 0.52f else 0.42f
    drawCircle(Color(0x66000000), radius, center + Offset(hole * 0.08f, hole * 0.14f))
    drawCircle(if (isFront) color else lerp(Color.Black, color, 0.72f), radius, center)
    drawCircle(Color(0x99FFFFFF), radius * 0.3f, center - Offset(radius * 0.3f, radius * 0.35f))
}

/** Where a peg on its way between holes is drawn. */
private fun pointAt(score: Float, seat: Seat): Offset {
    val from = score.toInt().coerceIn(0, GAME_POINTS)
    val to = (from + 1).coerceAtMost(GAME_POINTS)
    return lerp(holeAt(from, seat), holeAt(to, seat), score - from)
}

private fun laneY(street: Int, lane: Int): Float = MARGIN + street * (2 + STREET_GAP) + lane + 0.5f

/** The center of a hole, measured in holes from the top left corner of the board. */
private fun holeAt(n: Int, seat: Seat): Offset {
    val street = when (n) {
        0 -> 0
        GAME_POINTS -> STREETS - 1
        else -> (n - 1) / STREET
    }
    val lane = if (seat == Seat.COMPUTER) 0 else 1
    val y = laneY(street, lane)
    if (n == 0 || n == GAME_POINTS) return Offset(MARGIN + 0.5f, y)
    val along = (n - 1) % STREET
    val column = if (street % 2 == 0) along else STREET - 1 - along
    return Offset(MARGIN + END_COLUMN + column + (column / 5) * GROUP_GAP + 0.5f, y)
}
