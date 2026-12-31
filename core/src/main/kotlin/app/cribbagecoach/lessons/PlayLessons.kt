package app.cribbagecoach.lessons

import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf

internal val countingTo31 = Lesson(
    id = "counting-to-31",
    track = Track.RULES,
    title = "The play: counting to 31",
    summary = "Taking turns, saying go, and starting again.",
    steps = listOf(
        ReadStep(
            title = "Taking turns",
            text = paragraphs(
                "After the starter is turned up, you play your four cards one at a time. The player who did not deal " +
                    "goes first, which is called leading.",
                "Each player lays a card and says the new total. This running total is called the count.",
            ),
            figure = Figure.Play(laid(Seat.YOU, "4C KD 8H"), caption = "The count goes 4, 14, 22."),
        ),
        QuizStep(
            title = "Keep the count",
            text = "The computer plays a queen, you play a 7 and the computer plays a 4. What is the count?",
            figure = Figure.Cards(cardsOf("QS 7D 4C")),
            options = listOf("19", "21", "23"),
            answer = 1,
            explanation = "The queen counts 10, so the count goes 10, 17, 21.",
        ),
        ReadStep(
            title = "Never past 31",
            text = paragraphs(
                "The count can never go past 31. If every card you have left would take it over, you say \"go\". " +
                    "That means you pass.",
                "If you do have a card that fits, you must play it, even if you would rather keep it.",
            ),
            figure = Figure.Play(
                sequence = laid(Seat.COMPUTER, "KC 9H 8S"),
                caption = "The count is 27, so only a 4 or lower fits now.",
            ),
        ),
        PlayStep(
            title = "What fits?",
            text = "The count is 26 and it is your turn. Which card can you play?",
            sequence = laid(Seat.COMPUTER, "KS 7C 9D"),
            hand = cardsOf("3C 6D JH"),
            answers = setOfCards("3C"),
            hint = "You have 5 left before you reach 31.",
            explanation = "The 3 takes the count to 29. The 6 would make 32 and the jack would make 36, so they have " +
                "to wait.",
        ),
        ReadStep(
            title = "The end of a count",
            text = paragraphs(
                "When neither of you can play another card, whoever laid the last one pegs 1 point. This point is " +
                    "also called a go.",
                "If you say go and the computer still has a card that fits, it keeps playing until it is stuck too. " +
                    "When the computer says go, you do the same.",
            ),
            figure = Figure.Table(
                listOf(
                    "Last card before the count ends" to "1 point",
                    "Reaching exactly 31" to "2 points instead",
                ),
            ),
        ),
        PlayStep(
            title = "Hit 31",
            text = "Making exactly 31 is worth 2 points. The count is 23. Can you get there?",
            sequence = laid(Seat.COMPUTER, "QC 9S 4D"),
            hand = cardsOf("2H 6S 8C"),
            answers = setOfCards("8C"),
            hint = "That card fits, but it leaves you short of 31. How far is it from 23?",
            explanation = "23 + 8 = 31, for 2 points. The 2 and the 6 would fit as well, but they score nothing.",
        ),
        ReadStep(
            title = "Back to zero",
            text = paragraphs(
                "Then the count starts again from 0. The player who did not lay the last card goes next, if they " +
                    "have any left.",
                "You carry on until all eight cards are down. If one of you runs out, the other plays on alone. The " +
                    "very last card pegs 1 point, or 2 if it makes exactly 31.",
            ),
        ),
        QuizStep(
            title = "Who gets the point?",
            text = "The count is 28 and you say go. The computer plays a 2 to make 30. Now neither of you can play. " +
                "What happens?",
            options = listOf(
                "The computer pegs 1 and you go next",
                "You peg 1 and the computer goes next",
                "Nobody pegs and you go next",
            ),
            answer = 0,
            explanation = "The computer laid the last card, so it pegs 1. The count goes back to 0, and you go next " +
                "because you did not lay that card.",
        ),
    ),
)

internal val scoringInThePlay = Lesson(
    id = "scoring-in-the-play",
    track = Track.RULES,
    title = "The play: scoring as you go",
    summary = "Fifteens, pairs and runs on the table.",
    steps = listOf(
        ReadStep(
            title = "Fifteens on the table",
            text = paragraphs(
                "In the play you score with the cards on the table, no matter who laid them. Fifteens, pairs and " +
                    "runs count here. Flushes do not.",
                "If your card brings the count to exactly 15, you peg 2. Only the count matters, not other cards " +
                    "that add up to 15.",
            ),
            figure = Figure.Play(laid(Seat.COMPUTER, "JH 5C"), caption = "10 + 5 = 15, so you peg 2."),
        ),
        PlayStep(
            title = "Make fifteen",
            text = "The computer starts with a 6. Can you score?",
            sequence = laid(Seat.COMPUTER, "6D"),
            hand = cardsOf("3H 9C QS KD"),
            answers = setOfCards("9C"),
            hint = "What does the 6 need to reach 15?",
            explanation = "6 + 9 = 15, for 2 points.",
        ),
        ReadStep(
            title = "Pairs on the table",
            text = paragraphs(
                "Match the rank of the card just played and you peg 2 for a pair. A third in a row is worth 6, and a " +
                    "fourth is worth 12.",
                "They have to follow each other, with no other card in between.",
            ),
            figure = Figure.Play(
                sequence = laid(Seat.COMPUTER, "4H 4D 4S"),
                caption = "You peg 2 for the pair. Then the computer pegs 6.",
            ),
        ),
        PlayStep(
            title = "Make a pair",
            text = "The count is 19. One of your cards scores.",
            sequence = laid(Seat.YOU, "KD 9H"),
            hand = cardsOf("4S 9C JD"),
            answers = setOfCards("9C"),
            hint = "Look at the last card the computer played.",
            explanation = "Your 9 pairs the computer's 9, for 2 points. The count is now 28, so a third 9 cannot " +
                "follow. That makes this pair a safe one.",
        ),
        ReadStep(
            title = "Runs on the table",
            text = paragraphs(
                "If the latest cards can be put in order, they are a run, even if they were not played in order. It " +
                    "scores 1 point per card.",
                "Whoever adds a card that makes the run longer scores the whole longer run.",
                "When the count goes back to 0, you start fresh. Earlier cards cannot join a new pair or run.",
            ),
            figure = Figure.Play(
                sequence = laid(Seat.COMPUTER, "5D 7C 6S 4H"),
                caption = "The 6 makes a run of three. Then your 4 makes it four.",
            ),
        ),
        PlayStep(
            title = "Fill the gap",
            text = "The count is 20. Which card makes a run?",
            sequence = laid(Seat.YOU, "10D QC"),
            hand = cardsOf("2S 6H JC"),
            answers = setOfCards("JC"),
            hint = "What comes between a 10 and a queen?",
            explanation = "10, queen and jack can be put in order, so you peg 3. The count is now 30, and only an " +
                "ace could follow.",
        ),
        PlayStep(
            title = "Two at once",
            text = "A card can score in more than one way. The count is 24. What is your best play?",
            sequence = laid(Seat.COMPUTER, "QH 8S 6D"),
            hand = cardsOf("3C 5H 7D"),
            answers = setOfCards("7D"),
            hint = "How far is 24 from 31? And what sits between a 6 and an 8?",
            explanation = "The 7 makes 31, for 2 points. It also makes the run 6-7-8 with the last two cards, for 3 " +
                "more. That is 5 points with one card.",
        ),
        QuizStep(
            title = "A broken run",
            text = "The last cards played were 4, 5 and 5. You add a 6. What do you peg?",
            figure = Figure.Play(laid(Seat.COMPUTER, "4C 5S 5D")),
            options = listOf("3 for a run", "6 for two runs", "Nothing"),
            answer = 2,
            explanation = "There are no double runs in the play. Count back from your 6 and you meet two fives " +
                "before you reach the 4. The extra 5 breaks the run.",
        ),
    ),
)
