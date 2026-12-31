package app.cribbagecoach.lessons

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.cardsOf

internal val fifteens = Lesson(
    id = "fifteens",
    track = Track.RULES,
    title = "Fifteens",
    summary = "What cards are worth, and your first way to score.",
    steps = listOf(
        ReadStep(
            title = "What cards are worth",
            text = "Every card has a value for adding up. A 10, a jack, a queen and a king all count the same, so we " +
                "will call them ten-cards.",
            figure = Figure.Table(
                listOf(
                    "Ace" to "1",
                    "2 to 10" to "The number on the card",
                    "Jack, queen, king" to "10",
                ),
            ),
        ),
        ReadStep(
            title = "Make fifteen, score 2",
            text = paragraphs(
                "Any set of cards that adds up to 15 is called a fifteen. Each one is worth 2 points.",
                "Here is the simplest kind, a 5 and a ten-card.",
            ),
            figure = Figure.Cards(
                cards = cardsOf("5D KS"),
                highlight = setOfCards("5D KS"),
                caption = "5 + 10 = 15, for 2 points",
            ),
        ),
        FindStep(
            title = "Find a fifteen",
            text = "There is one fifteen here. Tap the cards that add up to 15.",
            cards = cardsOf("7C 3H 8D"),
            answers = listOf(setOfCards("7C 8D")),
            hint = "You want two cards that reach exactly 15.",
            success = "7 + 8 = 15, for 2 points.",
        ),
        FindStep(
            title = "More than two cards",
            text = "A fifteen can use three cards, four or even five. There is one fifteen here, and it uses three.",
            cards = cardsOf("2C 3S 7H KD"),
            answers = listOf(setOfCards("2C 3S KD")),
            hint = "Start with the king, which counts 10. What else do you need?",
            success = "10 + 3 + 2 = 15. The number of cards does not matter, so this is 2 points as well.",
        ),
        ReadStep(
            title = "Use a card more than once",
            text = "One card can be part of several fifteens. Here the 5 goes with the jack, and it goes with the " +
                "queen too. That is two fifteens, for 4 points.",
            figure = Figure.Cards(
                cards = cardsOf("5H JC QS"),
                highlight = setOfCards("5H"),
                caption = "5 + jack, and 5 + queen",
            ),
        ),
        FindStep(
            title = "Find them all",
            text = "There are three fifteens here.",
            cards = cardsOf("5S 10D JH KC"),
            answers = listOf(setOfCards("5S 10D"), setOfCards("5S JH"), setOfCards("5S KC")),
            hint = "Every fifteen here needs the 5.",
            success = "Three fifteens at 2 points each make 6.",
        ),
        FindStep(
            title = "Use the starter too",
            text = "The starter counts as your fifth card. With it, there are three fifteens here.",
            cards = cardsOf("AD 6H 9S KC"),
            starter = Card.parse("5C"),
            answers = listOf(setOfCards("6H 9S"), setOfCards("5C KC"), setOfCards("AD 5C 9S")),
            hint = "Two of the fifteens use two cards. The other one uses three.",
            success = "6 + 9, then 5 + 10, then 1 + 5 + 9. That is 6 points.",
        ),
        QuizStep(
            title = "How many points?",
            text = "Count every fifteen in these five cards. What are they worth?",
            figure = Figure.Cards(cardsOf("2H 3S 5D JC"), starter = Card.parse("QD")),
            options = listOf("4 points", "6 points", "8 points"),
            answer = 2,
            explanation = "The 5 makes fifteen with the jack and with the queen. The 2 and 3 add up to 5, so " +
                "together they do the same. Four fifteens are worth 8.",
        ),
    ),
)

internal val pairs = Lesson(
    id = "pairs",
    track = Track.RULES,
    title = "Pairs",
    summary = "Two, three or four cards of the same rank.",
    steps = listOf(
        ReadStep(
            title = "A pair scores 2",
            text = paragraphs(
                "A card's rank is the number or letter in its corner. Two cards of the same rank are a pair, worth 2 " +
                    "points.",
                "The rank has to match, not just the value. A jack and a king both count 10, but they are not a pair.",
            ),
            figure = Figure.Cards(
                cards = cardsOf("6C 6H"),
                highlight = setOfCards("6C 6H"),
                caption = "A pair of sixes, for 2 points",
            ),
        ),
        FindStep(
            title = "Find the pair",
            text = "There is one pair here. Tap both of its cards.",
            cards = cardsOf("9C JD 9D KS"),
            answers = listOf(setOfCards("9C 9D")),
            hint = "Look for the same number or letter twice.",
            success = "Two nines, for 2 points.",
        ),
        ReadStep(
            title = "Three of a kind",
            text = "Three cards of the same rank hide three different pairs. At 2 points each, that makes 6. Some " +
                "players call it a pair royal.",
            figure = Figure.Cards(
                cards = cardsOf("8C 8D 8S"),
                caption = "Club and diamond, club and spade, diamond and spade",
            ),
        ),
        FindStep(
            title = "See for yourself",
            text = "There are three pairs hiding here. Tap two cards at a time.",
            cards = cardsOf("7C 7D KH 7S"),
            answers = listOf(setOfCards("7C 7D"), setOfCards("7C 7S"), setOfCards("7D 7S")),
            hint = "Use two sevens at a time. Each seven goes with both of the others.",
            success = "Three pairs, so three of a kind is worth 6.",
        ),
        QuizStep(
            title = "Four of a kind",
            text = "Four of a kind works the same way. How many points is it worth?",
            figure = Figure.Cards(cardsOf("3C 3D 3H 3S")),
            options = listOf("8 points", "10 points", "12 points"),
            answer = 2,
            explanation = "Four cards make six different pairs. At 2 points each, that is 12. You will not see it " +
                "often.",
        ),
        CountStep(
            title = "Fifteens, then pairs",
            text = "Time to count a hand. Find the fifteens, then the pairs, and add them up. The starter counts too.",
            hand = cardsOf("2S 5C 5D KH"),
            starter = Card.parse("9C"),
            explanation = "Each 5 makes fifteen with the king, for 4. The two fives are a pair, for 2 more. That is " +
                "6 in all.",
        ),
        CountStep(
            title = "Match the starter",
            text = "The starter can make a pair with a card in your hand. Fifteens first, then pairs.",
            hand = cardsOf("6D 6S 9C KH"),
            starter = Card.parse("KD"),
            explanation = "The 9 makes fifteen with each 6, for 4. Then there are two pairs: your sixes, and your " +
                "king with the starter. That is 8 in all.",
        ),
        CountStep(
            title = "Sevens and eights",
            text = "This one is better than it looks. Remember that a card can be used more than once.",
            hand = cardsOf("7H 7S 8C 8D"),
            starter = Card.parse("QS"),
            explanation = "Each 7 makes fifteen with each 8. That is four fifteens, for 8. The two pairs add 4. That " +
                "is 12 in all, a very good hand.",
        ),
    ),
)

internal val runs = Lesson(
    id = "runs",
    track = Track.RULES,
    title = "Runs",
    summary = "Cards in order, and what a pair does to them.",
    steps = listOf(
        ReadStep(
            title = "Cards in order",
            text = paragraphs(
                "Three or more cards in order are a run. A run scores 1 point for each card in it, and suits do not " +
                    "matter.",
                "The ace is always low. Ace-2-3 is a run, but queen-king-ace is not.",
            ),
            figure = Figure.Cards(
                cards = cardsOf("2S 3H 4C"),
                highlight = setOfCards("2S 3H 4C"),
                caption = "A run of three, for 3 points",
            ),
        ),
        FindStep(
            title = "Find the run",
            text = "The cards can sit in any order. There is one run here, and it has three cards.",
            cards = cardsOf("9D 2C JS 10H"),
            answers = listOf(setOfCards("9D 10H JS")),
            hint = "Put the cards in order in your head. Which three have no gap between them?",
            success = "9-10-jack, for 3 points.",
        ),
        QuizStep(
            title = "A longer run",
            text = "This is a run of four. It has 6-7-8 and 7-8-9 inside it. What do you score for the run?",
            figure = Figure.Cards(cardsOf("6C 7D 8S 9H")),
            options = listOf("4 points", "6 points", "10 points"),
            answer = 0,
            explanation = "Only the longest run counts, so this is one run of four for 4 points. The shorter runs " +
                "inside it do not score again.",
        ),
        ReadStep(
            title = "Double runs",
            text = paragraphs(
                "What if a run has a pair in it? Then you can make the run twice, once with each matching card. This " +
                    "is called a double run.",
                "Here you have two runs of three for 6, and a pair for 2. That is 8 points.",
            ),
            figure = Figure.Cards(
                cards = cardsOf("3C 4D 4S 5H"),
                highlight = setOfCards("4D 4S"),
                caption = "3-4-5 with one 4, then again with the other",
            ),
        ),
        FindStep(
            title = "Find both runs",
            text = "Here is another double run. There are two runs to find.",
            cards = cardsOf("9C 10D 10S JH"),
            answers = listOf(setOfCards("9C 10D JH"), setOfCards("9C 10S JH")),
            hint = "Each run uses the 9, the jack and only one of the tens.",
            success = "Two runs for 6 and a pair for 2. This shape is always worth at least 8.",
        ),
        CountStep(
            title = "Count a double run",
            text = "Now add the fifteens. Count fifteens first, then pairs, then runs.",
            hand = cardsOf("6D 7C 7H 8S"),
            starter = Card.parse("QD"),
            explanation = "The 8 makes fifteen with each 7, for 4. The pair of sevens is 2 more. You can make 6-7-8 " +
                "twice, for 6. That is 12 in all.",
        ),
        QuizStep(
            title = "Two pairs in a run",
            text = "Each run here needs a 2, a 3 and the 4. How many different runs can you make?",
            figure = Figure.Cards(cardsOf("2C 2D 3H 3S"), starter = Card.parse("4C")),
            options = listOf("Two", "Three", "Four"),
            answer = 2,
            explanation = "Two choices of 2 and two choices of 3 make four runs, for 12 points. The two pairs add 4, " +
                "so the whole hand is worth 16. A run with three of a kind in it works the same way: that makes " +
                "three runs.",
        ),
        CountStep(
            title = "A run of four",
            text = "Take your time. Fifteens, then pairs, then runs.",
            hand = cardsOf("5H 6C 7D 8S"),
            starter = Card.parse("KC"),
            explanation = "7 + 8 is fifteen, and so is the 5 with the king, for 4. There are no pairs. The run " +
                "5-6-7-8 is worth 4 more. That is 8 in all.",
        ),
    ),
)

internal val flushesAndJacks = Lesson(
    id = "flushes-and-jacks",
    track = Track.RULES,
    title = "Flushes and jacks",
    summary = "Where suits matter: flushes, nobs and heels.",
    steps = listOf(
        ReadStep(
            title = "Flushes",
            text = paragraphs(
                "Until now suits have not mattered. If all four cards in your hand are the same suit, you have a " +
                    "flush, worth 4 points.",
                "If the starter is that suit too, the flush is worth 5.",
            ),
            figure = Figure.Cards(
                cards = cardsOf("2H 7H 9H QH"),
                starter = Card.parse("KC"),
                highlight = setOfCards("2H 7H 9H QH"),
                caption = "Four hearts in your hand, for 4 points",
            ),
        ),
        QuizStep(
            title = "Is this a flush?",
            text = "You hold three hearts and a club, and the starter is a heart. What do you score for a flush?",
            figure = Figure.Cards(cardsOf("6C 3H 8H KH"), starter = Card.parse("10H")),
            options = listOf("Nothing", "4 points", "5 points"),
            answer = 0,
            explanation = "All four cards in your own hand have to match. The starter can add a fifth card to a " +
                "flush, but it cannot complete one.",
        ),
        QuizStep(
            title = "A flush in the crib",
            text = paragraphs(
                "The crib is stricter. All five cards have to match: the four in the crib and the starter.",
                "These four spades are in your crib. What do you score for a flush?",
            ),
            figure = Figure.Cards(cardsOf("3S 7S 9S QS"), starter = Card.parse("4D")),
            options = listOf("Nothing", "4 points", "5 points"),
            answer = 0,
            explanation = "The starter is a diamond, so there is no flush. With a spade for the starter it would " +
                "have been worth 5.",
        ),
        ReadStep(
            title = "Nobs",
            text = "A jack can earn a bonus. If you hold the jack of the same suit as the starter, you score 1 extra " +
                "point. This is called nobs, or his nobs.",
            figure = Figure.Cards(
                cards = cardsOf("4H 8C JS KD"),
                starter = Card.parse("2S"),
                highlight = setOfCards("JS 2S"),
                caption = "The jack of spades with a spade starter: 1 point",
            ),
        ),
        QuizStep(
            title = "Which jack?",
            text = "You hold two jacks. Which one scores nobs?",
            figure = Figure.Cards(cardsOf("4D 9S JC JH"), starter = Card.parse("7H")),
            options = listOf("The jack of clubs", "The jack of hearts", "Both of them"),
            answer = 1,
            explanation = "The starter is a heart, so the jack of hearts scores 1. The two jacks are still a pair, " +
                "for 2 points as usual.",
        ),
        QuizStep(
            title = "Heels",
            text = paragraphs(
                "If the starter itself is a jack, the dealer pegs 2 points right away. This is called heels, or his " +
                    "heels.",
                "The computer is the dealer, and the starter is the jack of diamonds. Who scores?",
            ),
            figure = Figure.Cards(cardsOf("JD"), caption = "The starter"),
            options = listOf("You peg 2", "The computer pegs 2", "You each peg 1"),
            answer = 1,
            explanation = "Heels always goes to the dealer. It is pure luck, and it is scored before any cards are " +
                "played.",
        ),
        CountStep(
            title = "Suits and all",
            text = "Count fifteens, pairs and runs. Then look at the suits.",
            hand = cardsOf("3D 8D JD QD"),
            starter = Card.parse("10D"),
            explanation = "There are no fifteens or pairs. The run 10-jack-queen is 3. Five diamonds are a flush, " +
                "for 5. Your jack is the same suit as the starter, so nobs adds 1. That is 9 in all.",
        ),
    ),
)

internal val countingAHand = Lesson(
    id = "counting-a-hand",
    track = Track.RULES,
    title = "Counting a whole hand",
    summary = "One order to count in, so you do not miss points.",
    steps = listOf(
        ReadStep(
            title = "Always use the same order",
            text = "Points are easy to miss. Here is everything a hand can score. Count from the top of this list to " +
                "the bottom, the same way every time.",
            figure = Figure.Table(
                listOf(
                    "Each fifteen" to "2 points",
                    "A pair" to "2 points",
                    "Three of a kind" to "6 points",
                    "Four of a kind" to "12 points",
                    "Each run" to "1 point per card",
                    "Flush" to "4 points, or 5 with the starter",
                    "Nobs" to "1 point",
                ),
            ),
        ),
        ReadStep(
            title = "Say it out loud",
            text = "Players keep a running total as they count, and say it out loud. This hand goes: fifteen 2, " +
                "fifteen 4, and a pair is 6.",
            figure = Figure.Count(cardsOf("5C 5H 8S JD"), starter = Card.parse("9H")),
        ),
        FindStep(
            title = "Start with the fifteens",
            text = paragraphs(
                "Take the highest card and ask what it needs to reach 15. Then do the same with the next one down.",
                "There are two fifteens here.",
            ),
            cards = cardsOf("2C 4H 9D 10S"),
            starter = Card.parse("3C"),
            answers = listOf(setOfCards("2C 3C 10S"), setOfCards("2C 4H 9D")),
            hint = "The 10 needs 5 more. The 9 needs 6 more.",
            success = "10 + 3 + 2 and 9 + 4 + 2. That is 4 points so far.",
        ),
        CountStep(
            title = "Now finish that hand",
            text = "These are the same cards. You already have 4 points from the fifteens. Look for pairs, then runs.",
            hand = cardsOf("2C 4H 9D 10S"),
            starter = Card.parse("3C"),
            explanation = "Fifteen 2, fifteen 4. There are no pairs. The starter fills the gap between your 2 and 4, " +
                "so 2-3-4 is a run for 3. That is 7 in all.",
        ),
        CountStep(
            title = "A big one",
            text = "Same order again. There are more fifteens here than you might expect.",
            hand = cardsOf("4C 5D 5S 6H"),
            starter = Card.parse("KC"),
            explanation = "Each 5 makes fifteen with the king, and again with the 4 and the 6. That is 8. The pair " +
                "makes 10. The run 4-5-6 comes twice, for 6 more. That is 16 in all.",
        ),
        CountStep(
            title = "Count the crib",
            text = "The crib is counted just like a hand, apart from its stricter flush. This is your crib.",
            hand = cardsOf("3S 7S 8S QS"),
            starter = Card.parse("2H"),
            isCrib = true,
            explanation = "7 + 8 is fifteen, and so is the queen with the 3 and the 2. The four spades score " +
                "nothing, because the starter is not a spade. That is 4 in all.",
        ),
        CountStep(
            title = "One more hand",
            text = "It does not look like much, but go through every step to be sure.",
            hand = cardsOf("2H 6S 8D QC"),
            starter = Card.parse("KH"),
            explanation = "Every card has an even value, so nothing adds up to 15. Nothing else fits either. That is " +
                "0 in all. Players call it a nineteen hand, because 19 is a score no hand can make.",
        ),
        ReadStep(
            title = "The perfect hand",
            text = paragraphs(
                "The best hand there is scores 29: 16 for fifteens, 12 for four of a kind and 1 for nobs. You hold " +
                    "three fives and a jack. The starter is the last 5, in the same suit as your jack.",
                "Plenty of players never see one, so take a photo if you do.",
            ),
            figure = Figure.Count(cardsOf("5C 5D 5S JH"), starter = Card.parse("5H")),
        ),
    ),
)
