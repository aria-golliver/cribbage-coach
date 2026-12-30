package app.cribbagecoach.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cribbagecoach.R
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Suit
import app.cribbagecoach.session.Look
import app.cribbagecoach.ui.theme.LocalLook
import app.cribbagecoach.ui.theme.headingStyle
import app.cribbagecoach.ui.theme.palette

private const val CARD_RATIO = 1.42f

/** How a card is drawn when it means something to the task at hand. */
enum class CardMark { NONE, SELECTED, HIGHLIGHTED, ANSWER, FADED }

fun cardHeight(width: Dp): Dp = width * CARD_RATIO

/** Cards are a little rounder in the cute look. */
@Composable
@ReadOnlyComposable
private fun cardShape(width: Dp): Shape =
    RoundedCornerShape(width * if (LocalLook.current == Look.CUTE) 0.17f else 0.12f)

@Composable
fun CardFace(card: Card, width: Dp, modifier: Modifier = Modifier, mark: CardMark = CardMark.NONE) {
    val look = LocalLook.current
    val shape = cardShape(width)
    val thick = width * 0.05f + 1.dp
    val outline = when (mark) {
        CardMark.SELECTED, CardMark.HIGHLIGHTED -> Modifier.border(thick, palette.action, shape)
        CardMark.ANSWER -> Modifier.border(thick, palette.good, shape)
        else -> Modifier.border(if (look == Look.CUTE) 1.dp else 0.5.dp, card.edgeColor(look), shape)
    }
    Box(
        modifier
            .size(width, cardHeight(width))
            .shadow(if (mark == CardMark.FADED) 0.dp else 3.dp, shape)
            .clip(shape)
            .background(palette.paper)
            .then(outline)
            .clearAndSetSemantics { contentDescription = card.spokenName },
    ) {
        // Card text follows the size of the card, not the font setting, so it always fits.
        val rankSize = with(LocalDensity.current) { (width * 0.46f).toSp() }
        Text(
            card.rank.label,
            Modifier.offset(x = width * 0.12f, y = width * 0.04f),
            color = if (card.suit.isRed) palette.suitRed else palette.ink,
            style = look.headingStyle.copy(
                fontSize = rankSize,
                lineHeight = rankSize * 1.15f,
                letterSpacing = rankSize * if (look == Look.CUTE) -0.03f else -0.06f,
            ),
            maxLines = 1,
            softWrap = false,
        )
        when (look) {
            Look.CUTE -> CutePicture(card, width)
            Look.CLASSIC -> SuitMark(
                card.suit,
                if (card.suit.isRed) palette.suitRed else palette.ink,
                Modifier.align(Alignment.BottomEnd).padding(width * 0.1f).size(width * 0.52f),
            )
        }
        if (mark == CardMark.FADED) {
            val alpha = if (palette.isLight) 0.62f else 0.48f
            Box(Modifier.matchParentSize().background(palette.table.copy(alpha = alpha)))
        }
    }
}

private fun Card.edgeColor(look: Look): Color = when {
    look == Look.CLASSIC -> Color(0x33000000)
    suit.isRed -> Color(0xFFFFC4D6)
    else -> Color(0xFFCFC4EE)
}

/** A big suit with a face, or on a court card an animal with the suit in the corner above it. */
@Composable
private fun BoxScope.CutePicture(card: Card, width: Dp) {
    val suit = painterResource(card.suit.cutePicture)
    val court = card.rank.cutePicture
    if (court == null) {
        Image(suit, null, Modifier.align(Alignment.BottomEnd).padding(width * 0.09f).size(width * 0.58f))
    } else {
        Image(suit, null, Modifier.align(Alignment.TopEnd).padding(width * 0.1f).size(width * 0.3f))
        Image(
            painterResource(court),
            null,
            Modifier.align(Alignment.BottomCenter).padding(bottom = width * 0.07f).size(width * 0.74f),
        )
    }
}

private val Suit.cutePicture: Int
    get() = when (this) {
        Suit.CLUBS -> R.drawable.cute_suit_club
        Suit.DIAMONDS -> R.drawable.cute_suit_diamond
        Suit.HEARTS -> R.drawable.cute_suit_heart
        Suit.SPADES -> R.drawable.cute_suit_spade
    }

/** A kitten, a bunny and a lion for the jack, queen and king. */
private val Rank.cutePicture: Int?
    get() = when (this) {
        Rank.JACK -> R.drawable.cute_court_jack
        Rank.QUEEN -> R.drawable.cute_court_queen
        Rank.KING -> R.drawable.cute_court_king
        else -> null
    }

@Composable
fun CardBack(width: Dp, modifier: Modifier = Modifier) {
    val isCute = LocalLook.current == Look.CUTE
    val shape = cardShape(width)
    Box(
        modifier
            .size(width, cardHeight(width))
            .shadow(2.dp, shape)
            .clip(shape)
            .background(palette.paper)
            .padding(width * 0.08f)
            .clip(RoundedCornerShape(width * if (isCute) 0.12f else 0.07f))
            .background(if (isCute) Color(0xFFB9A6EE) else Color(0xFF8C2F2A))
            .drawBehind { if (isCute) drawDots() else drawLattice() },
        contentAlignment = Alignment.Center,
    ) {
        if (isCute) Image(painterResource(R.drawable.cute_back_cat), null, Modifier.size(width * 0.66f))
    }
}

private fun DrawScope.drawDots() {
    val step = size.width / 4
    for (row in 0..(size.height / (step * 0.6f)).toInt()) {
        for (column in 0..4) {
            val x = step * (column + if (row % 2 == 0) 0.5f else 0f)
            drawCircle(Color(0x8CFFFFFF), step * 0.11f, Offset(x, step * (0.4f + row * 0.6f)))
        }
    }
}

private fun DrawScope.drawLattice() {
    val step = size.width / 4
    val line = Color(0x55FAF5E9)
    var x = -size.height
    while (x < size.width) {
        drawLine(line, Offset(x, 0f), Offset(x + size.height, size.height), step * 0.12f)
        drawLine(line, Offset(x + size.height, 0f), Offset(x, size.height), step * 0.12f)
        x += step
    }
}

/** An outline where a card will go. */
@Composable
fun CardSlot(width: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(width, cardHeight(width)).border(1.dp, palette.onTable.copy(alpha = 0.33f), cardShape(width)))
}

/** Suits are drawn rather than typed, because fonts disagree about how they look. */
@Composable
fun SuitMark(suit: Suit, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) { drawSuit(suit, color) }
}

private fun DrawScope.drawSuit(suit: Suit, color: Color) {
    val w = size.width
    val h = size.height
    fun stem() = drawPath(
        Path().apply {
            moveTo(w * 0.5f, h * 0.55f)
            quadraticTo(w * 0.5f, h * 0.9f, w * 0.3f, h)
            lineTo(w * 0.7f, h)
            quadraticTo(w * 0.5f, h * 0.9f, w * 0.5f, h * 0.55f)
            close()
        },
        color,
    )
    when (suit) {
        Suit.DIAMONDS -> drawPath(
            Path().apply {
                moveTo(w * 0.5f, 0f)
                quadraticTo(w * 0.66f, h * 0.28f, w * 0.9f, h * 0.5f)
                quadraticTo(w * 0.66f, h * 0.72f, w * 0.5f, h)
                quadraticTo(w * 0.34f, h * 0.72f, w * 0.1f, h * 0.5f)
                quadraticTo(w * 0.34f, h * 0.28f, w * 0.5f, 0f)
                close()
            },
            color,
        )
        Suit.HEARTS -> drawPath(
            Path().apply {
                moveTo(w * 0.5f, h * 0.98f)
                cubicTo(w * 0.36f, h * 0.76f, 0f, h * 0.58f, 0f, h * 0.29f)
                cubicTo(0f, h * -0.02f, w * 0.41f, h * -0.02f, w * 0.5f, h * 0.27f)
                cubicTo(w * 0.59f, h * -0.02f, w, h * -0.02f, w, h * 0.29f)
                cubicTo(w, h * 0.58f, w * 0.64f, h * 0.76f, w * 0.5f, h * 0.98f)
                close()
            },
            color,
        )
        Suit.SPADES -> {
            drawPath(
                Path().apply {
                    moveTo(w * 0.5f, 0f)
                    cubicTo(w * 0.62f, h * 0.22f, w, h * 0.38f, w, h * 0.62f)
                    cubicTo(w, h * 0.88f, w * 0.62f, h * 0.88f, w * 0.5f, h * 0.66f)
                    cubicTo(w * 0.38f, h * 0.88f, 0f, h * 0.88f, 0f, h * 0.62f)
                    cubicTo(0f, h * 0.38f, w * 0.38f, h * 0.22f, w * 0.5f, 0f)
                    close()
                },
                color,
            )
            stem()
        }
        Suit.CLUBS -> {
            val r = w * 0.235f
            drawCircle(color, r, Offset(w * 0.5f, h * 0.24f))
            drawCircle(color, r, Offset(w * 0.24f, h * 0.6f))
            drawCircle(color, r, Offset(w * 0.76f, h * 0.6f))
            drawCircle(color, r * 0.6f, Offset(w * 0.5f, h * 0.5f))
            stem()
        }
    }
}

/**
 * Cards side by side at the largest size that fits, up to [maxCardWidth]. With [onTap] they can be
 * selected; [starter] is set a little apart at the end.
 */
@Composable
fun CardRow(
    cards: List<Card>,
    modifier: Modifier = Modifier,
    starter: Card? = null,
    maxCardWidth: Dp = 64.dp,
    slots: Int = cards.size + if (starter == null) 0 else 1,
    markOf: (Card) -> CardMark = { CardMark.NONE },
    onTap: ((Card) -> Unit)? = null,
) {
    val gap = 6.dp
    val starterGap = if (starter == null) 0.dp else 14.dp
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        val width = minOf(maxCardWidth, (maxWidth - gap * (slots - 1) - starterGap) / slots)
        Row(
            Modifier.padding(top = if (onTap == null) 0.dp else LIFT),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            for (card in cards) TappableCard(card, width, markOf(card), onTap)
            if (starter != null) {
                Spacer(Modifier.width(starterGap - gap))
                TappableCard(starter, width, markOf(starter), onTap)
            }
        }
    }
}

private val LIFT = 14.dp

@Composable
private fun TappableCard(card: Card, width: Dp, mark: CardMark, onTap: ((Card) -> Unit)?) {
    if (onTap == null) {
        CardFace(card, width, mark = mark)
        return
    }
    val lift by animateDpAsState(if (mark == CardMark.SELECTED) LIFT else 0.dp, label = "lift")
    Box(
        Modifier
            .offset(y = -lift)
            .clip(cardShape(width))
            .selectable(
                selected = mark == CardMark.SELECTED,
                enabled = mark != CardMark.FADED,
                role = Role.Checkbox,
                onClick = { onTap(card) },
            ),
    ) {
        CardFace(card, width, mark = mark)
    }
}

/** Something on the table with its name underneath. */
@Composable
fun Labelled(label: String, content: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        content()
        Text(label, style = MaterialTheme.typography.labelMedium, color = palette.onTableSoft)
    }
}
