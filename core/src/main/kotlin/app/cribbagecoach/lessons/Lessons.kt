package app.cribbagecoach.lessons

/** Every lesson, in the order a beginner should take them. */
object Lessons {
    val all: List<Lesson> = listOf(
        howAGameGoes,
        fifteens,
        pairs,
        runs,
        flushesAndJacks,
        countingAHand,
        countingTo31,
        scoringInThePlay,
        winningTheGame,
        choosingWhatToKeep,
        whoseCrib,
        leadingAndAnswering,
        playingToTheScore,
    )

    fun byId(id: String): Lesson? = all.find { it.id == id }
}
