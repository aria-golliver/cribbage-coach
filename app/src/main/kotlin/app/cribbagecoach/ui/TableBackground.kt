package app.cribbagecoach.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.cribbagecoach.R
import app.cribbagecoach.session.Look
import app.cribbagecoach.ui.theme.LocalLook
import app.cribbagecoach.ui.theme.palette

/** What everything lies on. The cute look scatters faint hearts, paws, stars and clouds over it. */
@Composable
fun Modifier.tableBackground(): Modifier {
    val plain = background(Brush.verticalGradient(palette.background))
    if (LocalLook.current != Look.CUTE) return plain
    val pattern = painterResource(R.drawable.cute_pattern)
    return plain.drawBehind {
        val tile = TILE.toPx()
        for (row in 0..(size.height / tile).toInt()) {
            for (column in 0..(size.width / tile).toInt()) {
                translate(column * tile, row * tile) { with(pattern) { draw(Size(tile, tile)) } }
            }
        }
    }
}

private val TILE = 190.dp
