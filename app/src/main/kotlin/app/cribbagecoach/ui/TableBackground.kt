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
import app.cribbagecoach.ui.theme.Palette

/** What everything lies on, with faint hearts, paws, stars and clouds scattered over it. */
@Composable
fun Modifier.tableBackground(): Modifier {
    val pattern = painterResource(R.drawable.table_pattern)
    return background(Brush.verticalGradient(Palette.background)).drawBehind {
        val tile = TILE.toPx()
        for (row in 0..(size.height / tile).toInt()) {
            for (column in 0..(size.width / tile).toInt()) {
                translate(column * tile, row * tile) { with(pattern) { draw(Size(tile, tile)) } }
            }
        }
    }
}

private val TILE = 190.dp
