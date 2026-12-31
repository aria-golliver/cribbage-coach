package app.cribbagecoach.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.cribbagecoach.R
import app.cribbagecoach.ui.theme.Palette

private val RedCard = Regex("(10|[2-9AJQK])?[♥♦]\uFE0E?")

/** Colors hearts and diamonds red wherever cards are named in [text]. */
fun withRedSuits(text: String, red: Color): AnnotatedString = buildAnnotatedString {
    var end = 0
    for (match in RedCard.findAll(text)) {
        append(text.substring(end, match.range.first))
        withStyle(SpanStyle(color = red)) { append(match.value) }
        end = match.range.last + 1
    }
    append(text.substring(end))
}

fun inPoints(n: Int): String = if (n == 1) "1 point" else "$n points"

fun inCards(n: Int): String = if (n == 1) "1 card" else "$n cards"

/** Has a screen reader read this out as soon as it changes. */
fun Modifier.announced(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }

/**
 * Has a screen reader say [text] once for each new [occasion], after what it is still saying. Android now advises to
 * have a part of the screen [announced] instead, but that is read out again whenever anything in it moves, and its
 * words are dropped if newer ones come before their turn, as they do when the computer answers a move.
 */
@Composable
fun Announcement(text: String, occasion: String = text) {
    val view = LocalView.current
    // Kept while another page is open, or the same would be said again on the way back.
    var last by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(text, occasion) {
        @Suppress("DEPRECATION")
        if (text.isNotEmpty() && occasion != last) view.announceForAccessibility(text)
        last = if (text.isEmpty()) "" else occasion
    }
}

/** Text on the table that may name cards. */
@Composable
fun TableText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Palette.onTable,
    textAlign: TextAlign? = null,
) = Text(withRedSuits(text, Palette.suitRedOnTable), modifier, color = color, style = style, textAlign = textAlign)

/** Gets smaller rather than longer when there is little room or the text is large. */
@Composable
fun OneLine(text: String, style: TextStyle, color: Color = Color.Unspecified) {
    val smallest = with(LocalDensity.current) { 8.dp.toSp() }
    Text(text, color = color, style = style, autoSize = TextAutoSize.StepBased(smallest, style.fontSize), maxLines = 1)
}

/** Text on paper that may name cards. */
@Composable
fun PaperText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Palette.ink,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
) = Text(
    withRedSuits(text, Palette.suitRed),
    modifier,
    color = color,
    fontWeight = fontWeight,
    style = style,
    textAlign = textAlign,
)

/** A sheet of paper: anything the app has to say goes on one. */
@Composable
fun Paper(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = Palette.paper,
        contentColor = Palette.ink,
        shadowElevation = 3.dp,
    ) {
        Column(Modifier.padding(16.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

/** The top of a page. Its [title] is also what a screen reader says when the page opens. */
@Composable
fun TopBar(title: String, onClose: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().semantics { paneTitle = title }.padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(R.drawable.ic_back, "Back", onClose)
        Text(
            title,
            Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        actions()
    }
}

@Composable
fun BarIcon(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    IconButton(onClick) { Icon(painterResource(icon), label, tint = Palette.onTable) }
}

/** The title of a part of a page. */
@Composable
fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(top = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
}

@Composable
fun MainButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick,
        modifier.heightIn(min = 52.dp),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = Palette.idle,
            disabledContentColor = Palette.onTableSoft,
        ),
    ) {
        Text(label, textAlign = TextAlign.Center)
    }
}

@Composable
fun SideButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick,
        modifier.heightIn(min = 52.dp),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        border = BorderStroke(1.dp, Palette.onTableSoft),
        colors = ButtonDefaults.outlinedButtonColors(
            // Keeps a patterned table from showing through behind the label.
            containerColor = Palette.table.copy(alpha = 0.7f),
            contentColor = Palette.onTable,
        ),
    ) {
        Text(label, textAlign = TextAlign.Center)
    }
}

/** Every score a hand can have, to tap as an answer. */
@Composable
fun ScorePad(onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        maxItemsInEachRow = 6,
    ) {
        for (points in 0..MOST_IN_A_HAND) {
            Surface(
                onClick = { onPick(points) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                    contentDescription = inPoints(points)
                    role = Role.Button
                },
                shape = RoundedCornerShape(10.dp),
                color = Palette.raised,
                contentColor = Palette.onTable,
            ) {
                Row(
                    Modifier.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("$points", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

private const val MOST_IN_A_HAND = 29

/** What the app says to a score picked on the [ScorePad]. */
fun countReply(said: Int, total: Int): String =
    if (said == total) "$total is right!" else "You said $said. It's $total."
