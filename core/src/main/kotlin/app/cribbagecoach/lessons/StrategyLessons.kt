package app.cribbagecoach.lessons

import app.cribbagecoach.ai.CribAverages
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf
import java.util.Locale

internal val choosingWhatToKeep = Lesson(
    id = "choosing-what-to-keep",
    track = Track.STRATEGY,
    title = "Choosing what to keep",
    summary = "Which four cards to hold on to.",
    steps = listOf(
        ReadStep(
            title = "Keep what works together",
            text = paragraphs(
                "Before you discard, look for fifteens, pairs and runs in your six cards. Try to keep four cards " +
                    "that already score.",
                "Then think about the starter. Which cards would make your hand better, and how many of them are " +
                    "there?",
            ),
            figure = Figure.Cards(
                cards = cardsOf("3D 6H 7S 7D 8C KC"),
                highlight = setOfCards("6H 7S 7D 8C"),
                caption = "6-7-7-8 is worth 12 before the starter.",
            ),
        ),
        DiscardStep(
            title = "Find the four",
            text = "You are the dealer. Which two cards can you do without?",
            hand = cardsOf("2S 5H 7D 9C 10C JD"),
            isDealer = true,
            best = setOfCards("2S 7D"),
            explanation = "9-10-jack is a run, and the 5 makes fifteen with the 10 and with the jack. That is 7 " +
                "points before the starter. The 2 and the 7 add nothing to it.",
        ),
        ReadStep(
            title = "Look after your fives",
            text = paragraphs(
                "Sixteen of the 52 cards are ten-cards, and a 5 makes fifteen with every one of them. No other card " +
                    "has so many partners.",
                "So a 5 is usually worth keeping. A ten-card for the starter then gives you 2 points or more.",
            ),
            figure = Figure.Cards(
                cards = cardsOf("5C 10H JS QD KC"),
                highlight = setOfCards("5C"),
                caption = "The 5 makes fifteen with each of the others.",
            ),
        ),
        DiscardStep(
            title = "A pair and a five",
            text = "The computer is the dealer. Which two cards do you give up?",
            hand = cardsOf("AH 3D 3C 5S 7H KS"),
            isDealer = false,
            best = setOfCards("AH KS"),
            explanation = "3 + 5 + 7 is fifteen, and you can make it with either 3. Add the pair and you have 6 " +
                "points. Any ten-card for the starter goes with your 5, for 2 more.",
        ),
        ReadStep(
            title = "Leave room to grow",
            text = paragraphs(
                "Cards that sit close together can turn into runs. And a 2 and a 3 work like a 5: together they make " +
                    "fifteen with any ten-card.",
                "So four cards that score less now can end up worth more.",
            ),
            figure = Figure.Cards(
                cards = cardsOf("2H 3S"),
                starter = Card.parse("QC"),
                caption = "2 + 3 + 10 = 15",
            ),
        ),
        DiscardStep(
            title = "Now or later?",
            text = "You are the dealer. You could keep 2-2-5-8, which is worth 6 points right now. Can you see " +
                "something better?",
            hand = cardsOf("2D 2S 3H 3S 5D 8C"),
            isDealer = true,
            best = setOfCards("5D 8C"),
            explanation = "2-2-3-3 is worth only 4 now, but it averages about 10 with a starter. 2-2-5-8 averages " +
                "about 8. Any ten-card lifts 2-2-3-3 to 12, and an ace or a 4 makes 16. The 5 is not wasted either: " +
                "this crib is yours.",
        ),
        DiscardStep(
            title = "Not much to keep",
            text = "The computer is the dealer. Some hands are just poor. Which two cards are the least use to you?",
            hand = cardsOf("AH 2S 6C 7D 10S KD"),
            isDealer = false,
            best = setOfCards("10S KD"),
            explanation = "2 + 6 + 7 is fifteen. A 5 or an 8 would add a run to the 6 and 7, and a 3 would make " +
                "ace-2-3. The 10 and the king have nothing to work with, so let them go.",
        ),
    ),
)

internal val whoseCrib = Lesson(
    id = "whose-crib",
    track = Track.STRATEGY,
    title = "Whose crib is it?",
    summary = "Feed your own crib. Starve the computer's.",
    steps = listOf(
        ReadStep(
            title = "A gift, but to whom?",
            text = paragraphs(
                "When you deal, the two cards you discard come back to you in the crib. Choose two that can score.",
                "When the computer deals, you are giving it a present. Make it a dull one.",
            ),
        ),
        DiscardStep(
            title = "Your crib",
            text = "You are the dealer, so this crib is yours. Which two cards do you put in it?",
            hand = cardsOf("3D 4C 5S 8C 9D QH"),
            isDealer = true,
            best = setOfCards("8C 9D"),
            explanation = "Keep the run 3-4-5, and the queen that makes fifteen with the 5. The 8 and 9 sit side by " +
                "side, so they give your crib a good start.",
        ),
        DiscardStep(
            title = "The computer's crib",
            text = "These are the same six cards, but now the computer is the dealer. Which two do you give it?",
            hand = cardsOf("3D 4C 5S 8C 9D QH"),
            isDealer = false,
            best = setOfCards("9D QH"),
            explanation = "The 8 and 9 would help the computer, so split them up. In your hand the 8 is as good as " +
                "the queen: 3 + 4 + 8 is fifteen too. The 9 and the queen do little for the crib.",
        ),
        ReadStep(
            title = "What your crib likes",
            text = "Here is what your crib scores on average when you put these two cards in it. Fives, pairs, " +
                "neighbors and cards that make fifteen all do well. Look after your hand first, though.",
            figure = cribTable(
                ownCrib = true,
                Rank.FIVE to Rank.FIVE,
                Rank.TWO to Rank.THREE,
                Rank.SEVEN to Rank.EIGHT,
                Rank.EIGHT to Rank.EIGHT,
                Rank.TEN to Rank.KING,
            ),
        ),
        DiscardStep(
            title = "Points in both places",
            text = "You are the dealer. Can you find a good hand and a good start for your crib?",
            hand = cardsOf("2C 3H 3S 7S 8D KD"),
            isDealer = true,
            best = setOfCards("7S 8D"),
            explanation = "2 + 3 + 10 is fifteen with either 3, and the threes are a pair. That is 6 points in your " +
                "hand. The 7 and 8 are a fifteen already, so your crib starts with 2.",
        ),
        ReadStep(
            title = "What to give the computer",
            text = "Now the computer's crib. Hold on to your fives. Give it two cards that are far apart and do not " +
                "add up to 5 or 15. The averages run higher here, because the computer adds good cards of its own.",
            figure = cribTable(
                ownCrib = false,
                Rank.SEVEN to Rank.EIGHT,
                Rank.FIVE to Rank.JACK,
                Rank.THREE to Rank.THREE,
                Rank.SIX to Rank.QUEEN,
                Rank.NINE to Rank.KING,
            ),
        ),
        QuizStep(
            title = "The safest gift",
            text = "The computer is the dealer. Which two cards would you rather give it?",
            options = listOf("A 5 and a 10", "A 7 and an 8", "Two threes", "A 9 and a king"),
            answer = 3,
            explanation = "The 9 and the king do not match, do not make fifteen and are too far apart for a run of " +
                "three. Each of the others is worth 2 points before the crib is even full.",
        ),
        DiscardStep(
            title = "A hard choice",
            text = "The computer is the dealer. You could keep 6-6-7-8, worth 10 points. But look at what that would " +
                "give the computer.",
            hand = cardsOf("5C 6H 6S 7D 8H QS"),
            isDealer = false,
            best = setOfCards("8H QS"),
            explanation = "Keeping 6-6-7-8 hands over the 5 and the queen, which is a fifteen with plenty of ways to " +
                "grow. 5-6-6-7 is still worth 8, and the 8 and the queen are a much poorer gift.",
        ),
    ),
)

internal val leadingAndAnswering = Lesson(
    id = "leading-and-answering",
    track = Track.STRATEGY,
    title = "Leading and answering",
    summary = "Small habits that win points in the play.",
    steps = listOf(
        ReadStep(
            title = "The first card",
            text = paragraphs(
                "Playing the first card of a count is called leading. The computer answers it, so choose a card that " +
                    "gives it little to work with.",
                "Try not to lead a 5. Any ten-card makes it 15, and the deck is full of ten-cards.",
            ),
            figure = Figure.Play(laid(Seat.YOU, "5H KC"), caption = "You led a 5. The computer pegs 2."),
        ),
        PlayStep(
            title = "A safe lead",
            text = "You go first. Which lead stops the computer from making 15 right away?",
            sequence = emptyList(),
            hand = cardsOf("4H 5C 6D 7S"),
            answers = setOfCards("4H"),
            hint = "Think of the one card that would take your lead to 15. Is there one?",
            explanation = "From 4, even a ten-card only reaches 14. The 5 can be hit by a ten-card, the 6 by a 9 and " +
                "the 7 by an 8. A lead below 5 is a good habit.",
        ),
        PlayStep(
            title = "Lead from a pair",
            text = "You go first again, and this time you hold a pair. Which card do you lead?",
            sequence = emptyList(),
            hand = cardsOf("2C 2H 10S QD"),
            answers = setOfCards("2C 2H"),
            hint = "Suppose the computer pairs your lead. Which lead would let you hit back?",
            explanation = "Lead a 2. If the computer pairs it for 2 points, your other 2 makes three in a row for 6.",
        ),
        ReadStep(
            title = "Two counts to avoid",
            text = "The card the computer is most likely to have is a ten-card. So try not to leave the count where " +
                "a ten-card scores.",
            figure = Figure.Table(
                listOf(
                    "You leave 5" to "A ten-card makes 15 for 2",
                    "You leave 21" to "A ten-card makes 31 for 2",
                ),
            ),
        ),
        PlayStep(
            title = "Mind the count",
            text = "The count is 11 and you cannot score. Which card is safest?",
            sequence = laid(Seat.YOU, "9C 2D"),
            hand = cardsOf("7S QS KH"),
            answers = setOfCards("7S"),
            hint = "What would the count be after that card? Could a ten-card score on it?",
            explanation = "The queen or king would make 21, and then any ten-card gives the computer 31. The 7 makes " +
                "18, which is much harder to score on.",
        ),
        PlayStep(
            title = "Do not start a run",
            text = "The computer leads a 9. You cannot score on it. Which card gives the computer the least to work " +
                "with?",
            sequence = laid(Seat.COMPUTER, "9H"),
            hand = cardsOf("2D 3S 10C KD"),
            answers = setOfCards("KD"),
            hint = "What could the computer do next? Watch for runs, and for cards that make 15.",
            explanation = "The king is too far from the 9 to start a run. After the 10, an 8 or a jack would make a " +
                "run of three. After the 2 or the 3, the computer could make 15.",
        ),
        PlayStep(
            title = "Save your small cards",
            text = "The count is 18. Think about what happens when it gets close to 31. Which card do you play?",
            sequence = laid(Seat.YOU, "KC 8D"),
            hand = cardsOf("2S 3H QC"),
            answers = setOfCards("QC"),
            hint = "Small cards still fit when the count is high. Big ones do not.",
            explanation = "The queen makes 28, and the computer needs a 3 or lower to go on. If it says go, you can " +
                "add your 3 for exactly 31. Small cards are worth saving for moments like that.",
        ),
    ),
)

internal val playingToTheScore = Lesson(
    id = "playing-to-the-score",
    track = Track.STRATEGY,
    title = "Playing to the score",
    summary = "What changes when 121 is close.",
    steps = listOf(
        ReadStep(
            title = "Look at the board first",
            text = paragraphs(
                "For most of the game you want the best score on average. Near the end, getting to 121 first is all " +
                    "that matters.",
                "Before each hand, ask two things. How many points do I need? And who counts first?",
            ),
            figure = Figure.Board(you = 113, computer = 109, caption = "You need 8. The computer needs 12."),
        ),
        ReadStep(
            title = "What a hand brings in",
            text = "On average, this is roughly what each player scores in one hand, counting the play, the show and " +
                "the crib. Use it to guess who will get home first.",
            figure = Figure.Table(
                listOf(
                    "The dealer" to "16 or 17 points",
                    "The other player" to "10 or 11 points",
                ),
            ),
        ),
        DiscardStep(
            title = "A sure thing",
            text = "You have 115 points and the computer has 112. The computer is the dealer, so you count first. " +
                "Which two cards do you give up?",
            board = Figure.Board(you = 115, computer = 112, caption = "You need 6. The computer needs 9."),
            hand = cardsOf("AS 3C 3H 4C 4D KH"),
            isDealer = false,
            best = setOfCards("3C 3H"),
            explanation = "Ace-4-4-king is worth at least 6 whatever the starter is, and the computer will hardly " +
                "ever peg 9 before you count it. 3-3-4-4 could reach 20, but it stays at 4 if the starter is a " +
                "ten-card, and ten-cards are common.",
        ),
        DiscardStep(
            title = "Guaranteed",
            text = "You have 113 points and the computer has 112. The computer is the dealer, so you count first. " +
                "Which two cards do you give up this time?",
            board = Figure.Board(you = 113, computer = 112, caption = "You need 8. The computer needs 9."),
            hand = cardsOf("AD 5S 6H 7C 8D KS"),
            isDealer = false,
            best = setOfCards("AD KS"),
            explanation = "5-6-7-8 is worth 6 now, and every starter in the deck adds at least 2. So you will have " +
                "the 8 you need, unless the computer pegs 9 first. Ace-6-7-8 is worth 7 now, but some starters " +
                "add nothing.",
        ),
        QuizStep(
            title = "When you count second",
            text = "You are the dealer with 117 points. The computer has 116 and counts its hand before yours. Where " +
                "should you look for your last 4 points?",
            options = listOf("In the play", "In your hand", "In your crib"),
            answer = 0,
            explanation = "The computer needs only 5, and most hands are worth that much. You may never get to count " +
                "yours. So try to peg 4 in the play, and give the computer as little as you can.",
        ),
        ReadStep(
            title = "Ahead or behind",
            text = paragraphs(
                "If you are well ahead, play it safe. Do not leave 5 or 21, stay away from runs, and give the " +
                    "computer's crib nothing.",
                "If you are behind, take chances. Pair the computer's cards, start runs, and keep hands that could " +
                    "grow big.",
            ),
        ),
        PlayStep(
            title = "Bring it home",
            text = "You have 117 points and the computer has 118. The count is 23. One of your cards wins the game " +
                "right now.",
            sequence = laid(Seat.COMPUTER, "6S 9D 8C"),
            hand = cardsOf("2C 7H JD"),
            answers = setOfCards("7H"),
            hint = "Put the three cards on the table in order. What is missing?",
            explanation = "The 7 completes 6-7-8-9, a run of four for 4 points. That takes you to 121, and you win " +
                "before the computer can lay another card.",
        ),
    ),
)

private fun cribTable(ownCrib: Boolean, vararg discards: Pair<Rank, Rank>) = Figure.Table(
    discards
        .map { (a, b) -> "${nameOf(a)} and ${nameOf(b)}" to CribAverages.of(a, b, ownCrib) }
        .sortedByDescending { (_, average) -> average }
        .map { (cards, average) -> cards to String.format(Locale.US, "%.1f points", average) },
)

/** "7" or "queen", as the lessons write them in a sentence. */
private fun nameOf(rank: Rank): String = if (rank.order in 2..10) rank.label else rank.longName
