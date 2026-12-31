package app.cribbagecoach.lessons

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf

/** The level after the lessons: four last hands to win, and then a game that is nearly over. */
object Endgame {
    val hands: List<LastHand> = listOf(surePoints, bestChance, playFirst, countSecond)

    /** A real game from here on, starting with the cut for the deal. */
    fun closingGame(): GameState = GameEngine().newGame().withScores(PerSeat(CLOSING_SCORE, CLOSING_SCORE))
}

/** Nearly all games from here end with the first hand, and dealing it is hardly an advantage. At 104 it wins 4 in 5. */
private const val CLOSING_SCORE = 110

private val surePoints = LastHand(
    id = "endgame-sure-points",
    title = "Take the sure points",
    intro = "You have 115 points and the computer has 110. The computer is the dealer, so you count first. " +
        "How many points do you need, and which four cards are sure to bring them?",
    dealer = Seat.COMPUTER,
    scores = PerSeat(you = 115, computer = 110),
    hands = PerSeat(you = cardsOf("2D 4D 4S 6C 7D 9H"), computer = cardsOf("2H 8D 9D JC QS KD")),
    starter = Card.parse("KS"),
    best = setOfCards("6C 7D"),
    tempting = setOfCards("2D 9H"),
    takeaway = "When you count first, look for four cards that are sure to be enough. 2-4-4-9 always gives you the " +
        "6 you needed, while 4-4-6-7 falls short with 20 of the 46 starters. The 6 and 7 help the computer's crib, " +
        "but that is counted last.",
)

private val bestChance = LastHand(
    id = "endgame-best-chance",
    title = "Go for the hand that can get there",
    intro = "You have 107 points and the computer has 115. The computer is the dealer, so you count first. It needs " +
        "only 6, so this is probably your last count. How many points do you need, and which four cards could bring " +
        "that many?",
    dealer = Seat.COMPUTER,
    scores = PerSeat(you = 107, computer = 115),
    hands = PerSeat(you = cardsOf("5C 5H 7C 8D JS KS"), computer = cardsOf("2D 4C 4D 6H 9S KH")),
    starter = Card.parse("10C"),
    best = setOfCards("7C 8D"),
    tempting = setOfCards("8D KS"),
    takeaway = "You needed 14 points. 5-5-jack-king gets there if the starter is a 5 or a ten-card. It wins only " +
        "about 4 games in 10, but nothing else comes close. The 7 and 8 help the computer's crib, but that is " +
        "counted last. When you are behind, take the best chance there is.",
)

private val playFirst = LastHand(
    id = "endgame-play-first",
    title = "The play comes before the show",
    intro = "You have 118 points and the computer has 119. The computer is the dealer, so you count first. But it " +
        "needs only 2. What could happen before you count, and which four cards would you want then?",
    dealer = Seat.COMPUTER,
    scores = PerSeat(you = 118, computer = 119),
    hands = PerSeat(you = cardsOf("AS 4C 4D 5S 6D 6H"), computer = cardsOf("3D 8H 10C JH QC KC")),
    starter = Card.parse("3S"),
    best = setOfCards("6D 6H"),
    tempting = setOfCards("AS 6D"),
    takeaway = "You needed 3 points, and the computer only 2. It can easily peg those before anyone counts, so the " +
        "12 points in 4-4-5-6 usually come too late. Keep cards for the play instead. If you lead a 4 and a " +
        "ten-card follows, the ace makes 15 for 2. The third point can come from a go or the last card.",
)

private val countSecond = LastHand(
    id = "endgame-count-second",
    title = "You count second, so win it in the play",
    intro = "You have 118 points and the computer has 117. You are the dealer, so the computer counts first, and it " +
        "needs only 4. Where will your last 3 points come from?",
    dealer = Seat.YOU,
    scores = PerSeat(you = 118, computer = 117),
    hands = PerSeat(you = cardsOf("2C 4D 5C KC KD KS"), computer = cardsOf("3C 3S 6C 6H 10C QH")),
    starter = Card.parse("QS"),
    best = setOfCards("KC KD"),
    tempting = setOfCards("2C 4D"),
    takeaway = "The 5 and three kings are worth 12, but the computer counts first, and nearly every hand is worth " +
        "the 4 it needed. Look for your last points in the play. Small cards help there, because they still fit " +
        "when the count is high.",
)
