package app.cribbagecoach.ai

import app.cribbagecoach.rules.Rank

/**
 * How much a crib is worth on average, given the ranks of two of the cards in it. The other two
 * come from a player who discards well, which means keeping good cards out of a crib that is not
 * theirs. The numbers are simulated: CribAveragesGenerator in the tests makes them.
 */
object CribAverages {

    /** The average crib with [a] and [b] in it. [ownCrib] is true if the crib belongs to whoever threw them. */
    fun of(a: Rank, b: Rank, ownCrib: Boolean): Double {
        val table = if (ownCrib) YourCrib else TheirCrib
        return table[maxOf(a, b).ordinal][minOf(a, b).ordinal]
    }

    // Rows and columns both run A, 2, 3 and so on up to K, so a row ends with its pair.
    private val YourCrib = tableOf(
        """
        5.21
        4.10 5.59
        4.36 6.88 5.80
        5.39 4.42 4.73 5.58
        5.46 5.41 5.97 6.41 8.81
        3.76 3.80 3.65 3.76 6.53 5.66
        3.69 3.78 3.63 3.68 5.99 4.82 5.89
        3.69 3.57 3.81 3.81 5.44 4.62 6.51 5.36
        3.35 3.60 3.60 3.67 5.43 5.05 4.00 4.64 5.04
        3.36 3.45 3.54 3.54 6.61 3.08 3.08 3.77 4.14 4.67
        3.64 3.74 3.82 3.83 6.95 3.35 3.40 3.37 3.92 4.49 5.30
        3.36 3.46 3.55 3.55 6.62 3.05 3.13 3.14 2.96 3.33 4.78 4.59
        3.37 3.47 3.56 3.56 6.60 3.07 3.15 3.16 3.02 2.81 3.97 3.41 4.53
        """,
    )

    private val TheirCrib = tableOf(
        """
        6.05
        5.00 6.35
        5.08 7.22 6.69
        5.72 5.34 5.97 6.54
        6.04 6.13 6.73 7.19 9.26
        4.88 5.03 4.83 5.36 7.45 7.04
        4.85 5.02 5.05 4.80 6.93 6.44 7.07
        4.85 4.96 4.98 4.94 6.26 5.86 7.68 6.58
        4.65 4.76 4.74 4.72 6.12 6.21 5.30 5.77 6.32
        4.45 4.60 4.64 4.50 7.37 4.35 4.36 4.96 5.44 6.05
        4.70 4.85 4.89 4.75 7.62 4.56 4.65 4.59 4.95 5.52 6.48
        4.39 4.53 4.58 4.43 7.29 4.23 4.33 4.30 4.11 4.62 5.47 5.82
        4.30 4.45 4.50 4.36 7.19 4.16 4.25 4.22 4.08 3.93 4.83 4.50 5.63
        """,
    )

    private fun tableOf(rows: String): List<List<Double>> =
        rows.trim().lines().map { row -> row.trim().split(' ').map(String::toDouble) }
}
