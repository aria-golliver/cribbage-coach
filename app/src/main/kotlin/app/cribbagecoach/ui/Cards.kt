package app.cribbagecoach.ui

import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cribbagecoach.R
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Suit
import app.cribbagecoach.ui.theme.HeadingStyle
import app.cribbagecoach.ui.theme.Palette

private const val CARD_RATIO = 1.42f

/** How a card is drawn when it means something to the task at hand, and what it says below the card. */
enum class CardMark(val caption: String? = null, val isChosen: Boolean = false) {
    NONE,
    SELECTED(isChosen = true),
    HIGHLIGHTED,
    ANSWER,
    FADED,

    /** The player's choice, when it was as good as any. */
    GOOD_CHOICE(isChosen = true),

    /** The player's choice next to a better one. A card can belong to both. */
    YOURS("Yours", isChosen = true),
    BETTER("Better"),
    BOTH("Both", isChosen = true),
}

fun cardHeight(width: Dp): Dp = width * CARD_RATIO

private fun cardShape(width: Dp): Shape = RoundedCornerShape(width * 0.17f)

@Composable
fun CardFace(card: Card, width: Dp, modifier: Modifier = Modifier, mark: CardMark = CardMark.NONE) {
    val shape = cardShape(width)
    val thick = width * 0.05f + 1.dp
    val outline = when (mark) {
        CardMark.SELECTED, CardMark.HIGHLIGHTED, CardMark.YOURS -> Modifier.border(thick, Palette.action, shape)
        CardMark.ANSWER, CardMark.GOOD_CHOICE, CardMark.BETTER, CardMark.BOTH ->
            Modifier.border(thick, Palette.good, shape)
        else -> Modifier.border(1.dp, if (card.suit.isRed) Color(0xFFFFC4D6) else Color(0xFFCFC4EE), shape)
    }
    Box(
        modifier
            .size(width, cardHeight(width))
            .shadow(if (mark == CardMark.FADED) 0.dp else 3.dp, shape)
            .clip(shape)
            .background(Palette.paper)
            .then(outline)
            .clearAndSetSemantics { contentDescription = card.spokenName },
    ) {
        // Card text follows the size of the card, not the font setting, so it always fits.
        val rankSize = with(LocalDensity.current) { (width * 0.46f).toSp() }
        Text(
            card.rank.label,
            Modifier.offset(x = width * 0.12f, y = width * 0.04f),
            color = if (card.suit.isRed) Palette.suitRed else Palette.ink,
            style = HeadingStyle.copy(
                fontSize = rankSize,
                lineHeight = rankSize * 1.15f,
                letterSpacing = rankSize * -0.03f,
            ),
            maxLines = 1,
            softWrap = false,
        )
        Picture(card, width)
        if (mark == CardMark.FADED) Box(Modifier.matchParentSize().background(Palette.table.copy(alpha = 0.62f)))
    }
}

/** A big suit with a face, or on a court card an animal with the suit in the corner above it. */
@Composable
private fun BoxScope.Picture(card: Card, width: Dp) {
    val suit = painterResource(card.suit.picture)
    val court = card.rank.picture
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

private val Suit.picture: Int
    get() = when (this) {
        Suit.CLUBS -> R.drawable.suit_club
        Suit.DIAMONDS -> R.drawable.suit_diamond
        Suit.HEARTS -> R.drawable.suit_heart
        Suit.SPADES -> R.drawable.suit_spade
    }

/** A kitten, a bunny and a lion for the jack, queen and king. */
private val Rank.picture: Int?
    get() = when (this) {
        Rank.JACK -> R.drawable.court_jack
        Rank.QUEEN -> R.drawable.court_queen
        Rank.KING -> R.drawable.court_king
        else -> null
    }

@Composable
fun CardBack(width: Dp, modifier: Modifier = Modifier) {
    val shape = cardShape(width)
    Box(
        modifier
            .size(width, cardHeight(width))
            .shadow(2.dp, shape)
            .clip(shape)
            .background(Palette.paper)
            .padding(width * 0.08f)
            .clip(RoundedCornerShape(width * 0.12f))
            .background(Color(0xFFB9A6EE))
            .drawBehind { drawDots() },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.card_back_cat), null, Modifier.size(width * 0.66f))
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

/** An outline where a card will go. */
@Composable
fun CardSlot(width: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(width, cardHeight(width)).border(1.dp, Palette.onTable.copy(alpha = 0.33f), cardShape(width)))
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
        CaptionedCard(card, width, mark)
        return
    }
    val lift by animateDpAsState(if (mark == CardMark.SELECTED) LIFT else 0.dp, label = "lift")
    Box(
        Modifier
            .offset(y = -lift)
            .clip(cardShape(width))
            .selectable(
                selected = mark.isChosen,
                enabled = mark != CardMark.FADED,
                role = Role.Checkbox,
                onClick = { onTap(card) },
            ),
    ) {
        CardFace(card, width, mark = mark)
    }
}

@Composable
private fun CaptionedCard(card: Card, width: Dp, mark: CardMark) {
    val spoken = listOfNotNull(card.spokenName, mark.caption).joinToString(", ")
    Column(
        Modifier.clearAndSetSemantics {
            contentDescription = spoken
            if (mark.isChosen) selected = true
        },
        Arrangement.spacedBy(4.dp),
        Alignment.CenterHorizontally,
    ) {
        CardFace(card, width, mark = mark)
        if (mark.caption != null) {
            val style = MaterialTheme.typography.labelMedium
            // As large as the font setting asks for, as long as it stays below its card.
            val size = with(LocalDensity.current) { minOf(style.fontSize.toDp(), width * 0.3f).toSp() }
            Text(
                mark.caption,
                style = style.copy(fontSize = size, lineHeight = size * 1.3f, letterSpacing = 0.sp),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** Something on the table with its name underneath. */
@Composable
fun Labelled(label: String, content: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        content()
        Text(label, style = MaterialTheme.typography.labelMedium, color = Palette.onTableSoft)
    }
}
