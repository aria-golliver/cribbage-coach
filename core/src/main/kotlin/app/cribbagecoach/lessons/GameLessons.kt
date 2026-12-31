package app.cribbagecoach.lessons

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf

internal val howAGameGoes = Lesson(
    id = "how-a-game-goes",
    track = Track.RULES,
    title = "How a game goes",
    summary = "The race to 121, and what happens in a hand.",
    steps = listOf(
        ReadStep(
            title = "A race to 121",
            text = paragraphs(
                "Cribbage is a race. You and the computer score points with cards, and the first to reach 121 wins.",
                "Pegs on a board keep the score, so scoring is often called pegging. Each player has two pegs. The " +
                    "front one is the score. The back one shows where it was before.",
            ),
            figure = Figure.Board(
                you = 28,
                computer = 19,
                caption = "Red is you, with 28 points. Blue is the computer, with 19.",
                youBefore = 22,
                computerBefore = 12,
            ),
        ),
        QuizStep(
            title = "Who deals first?",
            text = paragraphs(
                "A game is made up of hands, and each hand has a dealer. To choose the first one, you both turn up a " +
                    "card from the deck. The lower card deals.",
                "You turn up a king and the computer turns up an ace. Who deals?",
            ),
            figure = Figure.Cards(cardsOf("KH AC"), caption = "Your king and the computer's ace"),
            options = listOf("You", "The computer"),
            answer = 1,
            explanation = "The ace is the lowest card in cribbage, so the computer deals the first hand. If the " +
                "cards had matched, you would both turn up another. After the first hand, the deal swaps every time.",
        ),
        ReadStep(
            title = "Six cards, keep four",
            text = paragraphs(
                "You each get six cards. You keep four and discard two, face down. Discarding is also called tossing.",
                "The four discards, two from you and two from the computer, make an extra hand called the crib. It " +
                    "belongs to the dealer.",
            ),
            figure = Figure.Cards(
                cards = cardsOf("AS 6H 7S 8C 9D KC"),
                highlight = setOfCards("AS KC"),
                caption = "Keep the four in the middle. The ace and the king go to the crib.",
            ),
        ),
        QuizStep(
            title = "Whose crib is it?",
            text = "This time you are the dealer. The crib turns out to be full of points. Who scores them?",
            options = listOf("You", "The computer", "You split them"),
            answer = 0,
            explanation = "The crib always belongs to the dealer, no matter who put the cards there. Next hand the " +
                "computer deals, so that crib will be the computer's.",
        ),
        ReadStep(
            title = "The starter",
            text = paragraphs(
                "Once the crib is full, one more card is turned up from the deck. This is the starter, and you both " +
                    "share it.",
                "At the end of the hand it counts as a fifth card in your hand, in the computer's hand and in the " +
                    "crib.",
            ),
            figure = Figure.Cards(
                cards = cardsOf("6H 7S 8C 9D"),
                starter = Card.parse("2S"),
                caption = "Your four cards, with the starter set apart",
            ),
        ),
        ReadStep(
            title = "First comes the play",
            text = paragraphs(
                "Now you take turns laying your cards face up. The player who did not deal goes first. You add up " +
                    "the cards as you go.",
                "Some totals and matches score a few points on the spot. This stage is called the play.",
            ),
            figure = Figure.Play(
                sequence = laid(Seat.COMPUTER, "8D 7S"),
                caption = "Your 7 brings the total to 15, so you peg 2 points.",
            ),
        ),
        ReadStep(
            title = "Then comes the show",
            text = "When all the cards are played, you each pick your four back up and count the points in them. " +
                "This is called the show, and it is where most points are scored. You count in a fixed order.",
            figure = Figure.Table(
                listOf(
                    "First" to "The hand of the player who did not deal",
                    "Second" to "The dealer's hand",
                    "Third" to "The crib, for the dealer",
                ),
            ),
        ),
        QuizStep(
            title = "Put it together",
            text = "You have both discarded, and the starter has just been turned up. What happens next?",
            options = listOf(
                "The play: you lay cards in turn",
                "The show: you count your hands",
                "The deal swaps and you start again",
            ),
            answer = 0,
            explanation = "Every hand goes deal, discard, starter, play, show. Then the deal swaps and you go again, " +
                "until someone reaches 121.",
        ),
    ),
)

internal val winningTheGame = Lesson(
    id = "winning-the-game",
    track = Track.RULES,
    title = "Winning the game",
    summary = "Crossing the line, and why counting first matters.",
    steps = listOf(
        ReadStep(
            title = "The finish line",
            text = paragraphs(
                "The first player to reach 121 wins. The game stops at that moment, even in the middle of a hand.",
                "You do not have to land on 121 exactly. If you need 2 points and you score 8, you have won.",
            ),
            figure = Figure.Board(you = 121, computer = 108, caption = "You are home. The computer stops at 108."),
        ),
        QuizStep(
            title = "The last two points",
            text = "You have 119 points. In the play, the count is 25 and you lay a 6 to make 31. What happens?",
            options = listOf(
                "You finish the play, then count hands",
                "You win on the spot",
                "You win only if your hand scores too",
            ),
            answer = 1,
            explanation = "Making 31 is worth 2 points, and that takes you to 121. The game is over. Nobody plays " +
                "another card or counts a hand.",
        ),
        ReadStep(
            title = "Counting first can win it",
            text = paragraphs(
                "Remember the order of the show: the player who did not deal, then the dealer's hand, then the crib.",
                "Near the end this can decide the game. If the player who counts first reaches 121, the other one " +
                    "never gets to count.",
            ),
        ),
        QuizStep(
            title = "You count first",
            text = "The computer dealt, so you count first. Your hand is worth 6 and the computer's is worth 14. Who " +
                "wins?",
            figure = Figure.Board(you = 115, computer = 110, caption = "You have 115 and the computer has 110."),
            options = listOf("You", "The computer"),
            answer = 0,
            explanation = "Your 6 points take you to 121 and the game ends. The computer's 14 would have been enough " +
                "too, but it never gets to count them.",
        ),
        QuizStep(
            title = "You count second",
            text = "Now you are the dealer. The computer's hand is worth 7. Your hand is worth 8 and your crib is " +
                "worth 4. Who wins?",
            figure = Figure.Board(you = 110, computer = 111, caption = "You have 110 and the computer has 111."),
            options = listOf("You", "The computer", "Nobody yet"),
            answer = 0,
            explanation = "The computer counts first and stops at 118. Your hand takes you to 118 as well. Then the " +
                "crib carries you over the line.",
        ),
        ReadStep(
            title = "Skunks",
            text = paragraphs(
                "If you win while the computer is still below 91, you have skunked it. If it is below 61, that is a " +
                    "double skunk.",
                "When friends keep track of games won, a skunk usually counts as two. Otherwise it is just something " +
                    "to tease each other about.",
            ),
            figure = Figure.Board(you = 121, computer = 84, caption = "The computer has not reached 91: a skunk."),
        ),
        QuizStep(
            title = "Skunked or not?",
            text = "Not your day. The computer wins, and you finish on 90. What do you call that?",
            options = listOf("An ordinary loss", "A skunk", "A double skunk"),
            answer = 1,
            explanation = "You need 91 to be safe, so 90 falls one point short. It would have been a double skunk at " +
                "60 or less.",
        ),
        ReadStep(
            title = "At a real table",
            text = paragraphs(
                "Those are the rules. With real cards, the dealer shuffles and deals, and the other player cuts the " +
                    "deck for the starter. Keep the cards you play in front of you, so you can pick them up for the " +
                    "show.",
                "When you score, count that many holes past your front peg and move your back peg there.",
            ),
        ),
    ),
)
