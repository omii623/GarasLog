package io.github.omii623.garaslog.ui.lock

import java.util.Random

/** A számjegyek sorrendje a billentyűzeten (balról jobbra, fentről le; az utolsó az alsó sor közepe). */
object PinKeyOrder {
    /** A szokásos telefonos elrendezés: 1–9, alul a 0. */
    val NORMAL: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 0)

    /** Kevert elrendezés (TERV 2.10): a 0–9 véletlen sorrendben. Éles használatban a [random] egy `SecureRandom`. */
    fun scrambled(random: Random): List<Int> = (0..MAX_DIGIT).toMutableList().apply { shuffle(random) }

    /** A betűk a számok alatt (csak a normál elrendezésben). */
    fun letters(digit: Int): String = LETTERS.getOrElse(digit) { "" }

    const val MAX_DIGIT = 9

    private val LETTERS = listOf("", "", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ")
}
