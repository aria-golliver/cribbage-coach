# Correctness log

Things the app got wrong, kept apart from the [proposals](proposals.md). The numbered ones were in version code 8 (commit `11da7ff`) and are fixed in version 1.1. One more is [not fixed yet](#not-fixed-yet).

| # | Problem | Fixed in |
|---|---|---|
| 1 | The discard coach ignored the score, and contradicted lesson 13 | `13e498b`, `0425f2d` |
| 2 | The play coach mostly ignored the score too | `0425f2d`, `ec8f993`, `b33b214` |
| 3 | A guided explanation was lost if the app closed while it was showing | `79dcc1a` |
| 4 | Turning the coach off left its last words on screen | `941911d` |
| 5 | The quiz "A sure thing" didn't say how many points the computer has | `ef97ed6` |
| 6 | A finished lesson only said "Lesson done" until the app was restarted | `41edfc8` |
| 7 | A comment on the last card read like advice for the next one | `36ee8a9` |
| 8 | A finished game came back as a new one if Android had closed the app | `e0894f8` |
| 9 | Two quick taps on "Back" in a lesson could crash the app | `672c0ea` |
| 10 | The scoring chart read as if reaching 31 were worth 3 points | `d1324ac` |
| 11 | The sums under "On average" were often off by 0.1 | `1e97061` |
| 12 | The guide told new players to bring the count to 15 when it was already higher | `9a76f2e` |

"Wins in 100" below comes from simulated games between two players as good as the Standard computer.

## 1. The discard coach ignored the score

**What happened.** Lesson 13, "Playing to the score", has a hand where you have 115 points, need 6 and count first. The right answer is to keep ace-4-4-king, because it is always worth at least 6. With the same hand in a real game at 115–112, the coach's hint was to toss the ace and king, and it called the lesson's answer a mistake. The lesson was right: its toss wins 99.7 in 100, and the coach's 92.9.

**Why.** It ranked tosses by average points and never looked at either score. Once either player had 105 or more, that gave up at least 5 wins in 100 in about 1 of 18 discards.

**Now.** Once either player has 100 or more, the coach goes by the chance of winning. It plays each toss out 8,000 times, and a table of 121 × 121 numbers says how often a game is won from the scores that come out. It explains the choice by what each player needs.

**Tests.** "A sure thing" is now a hand to toss from, checked by the same rating. So are the four hands of the endgame level.

## 2. The play coach mostly ignored the score too

**What happened.** You deal at 119–113, hold 2♦ 2♥ 4♠ 9♠, and the computer leads J♣. The coach suggested a 2, which wins about 72 in 100. The 9 wins 97.

**Why.** It went by average points, unless a card won or lost the game at once. With either player at 105 or more, about 1 choice in 50 gave up at least 5 wins in 100.

**Now.** It uses the same chance of winning. It also takes into account which cards the computer has laid so far, because they say something about the ones it still holds.

**One more mistake on the way.** The first version could suggest a card that lost at once. In hand 3 of the endgame level, after tossing the ace and a 4, the hint was to lead the 5, which wins 6 games in 100. A 6 wins 34. It forgot that a reply that leaves you no card that fits is a point for the computer.

**Still not exact.** Compared with hands played out by two Standard computers, a stated chance is typically off by 2 in 100 for a toss and 5 for a card, and now and then by much more. The coach's suggestion was at least 3 wins in 100 worse than the best choice in 7 of 154 late tosses and 12 of 387 late cards.

## 3. A guided explanation was lost if the app closed while it was showing

It was recorded as read when it appeared. Now that happens when the player presses "Got it".

## 4. Turning the coach off left its last words on screen

Now the hint or comment goes at once.

## 5. "A sure thing" didn't say how many points the computer has

The answer depends on it. With the computer at 112 the lesson's toss is clearly right, and at 116 the two choices are about even. The lesson now shows both scores.

## 6. A finished lesson only said "Lesson done" until the app was restarted

Now it starts over.

## 7. A comment on the last card read like advice for the next one

"Slightly better: 7♥" stayed up while the next card was chosen, right above the hand. Following it was a costly mistake about every second time. It now says "7♥ was slightly better".

## 8. A finished game came back as a new one if Android had closed the app

Coming back to the final score after a while showed a new game at 0–0. Now it shows how the finished game went.

## 9. Two quick taps on "Back" in a lesson could crash the app

It took two taps on the second page before the screen had changed. The second one is now ignored.

## 10. The scoring chart read as if reaching 31 were worth 3 points

It listed 2 points for 31, and 1 for being the last to play before the count restarts, which also happens at 31. Now it says that the 1 point is for a go or the last card, unless it makes 31. The game itself always gave 2.

## 11. The sums under "On average" were often off by 0.1

For example "Hand 7.5, minus 4.7 for the crib, comes to 2.9". Each number was rounded by itself, so about 1 line in 4 did not add up. Now they all do.

## 12. The guide told new players to bring the count to 15 when it was already higher

In the guided first game, if you led a king and the computer answered with another, the note said to bring the count to 15 or 31. From 20, no card does either. Now it only names what one card can do.

## Not fixed yet

**In the first guided game, the end of a longer note can be hidden.** This happens on small screens (720 by 1280) and with large text. The note scrolls, but nothing shows that it goes on, and it can't be called back after "Got it". At normal text size every note fits on a Pixel 11 Pro.

New in version 1.1, and parked while small screens are not being tested. A likely fix, not tried yet: let the note take up 70% of the height instead of half until cards have been played (`Note` in `GameScreen.kt`).

## Checked and found right

In version code 8:

- **Rules and scoring.** The existing tests count all 12,994,800 possible hands against the published figures, and check thousands of random games step by step. They pass.
- **The hand-counting lessons.** Every worked answer was checked by hand.
- **The numbers in the strategy lessons.** In 40,000 simulated deals the dealer averaged 16.3 points and the other player 10.3. The lesson says 16 or 17, and 10 or 11.
- **Discard advice early in a game.** Even with the play counted in, the coach's toss gave up only 0.04 points a hand on average.
- **The crib averages it quotes.** Typically within 0.1 points of simulated deals, and within 0.4 at worst.
- **The deal.** With equal players, your seat won 50.3 in 100 of 6,000 games.

In version 1.1:

- **Advice below 100 points.** In 12,000 positions the coach suggests the same cards as before and judges every possible move the same. Only some of the wording is new.
- **The computer player.** It makes the same choices as before.

**Not checked:** a real phone, and the build on GitHub.
