package io.github.omii623.garaslog.data.security

/**
 * Könnyen kitalálható PIN-kódok felismerése (TERV 3. „PIN beállítása”, K3): ilyenkor az app figyelmeztet, de nem tilt.
 * Gyenge: minden jegy azonos (0000), egyesével növekvő vagy csökkenő sor (1234, 4321, 0123, 9876), ismétlődő pár
 * (1212, 121212), illetve néhány közismert minta. A tömböt nem másolja és nem módosítja.
 */
object PinStrength {
    /** Közismert, nem szabályos minták (a billentyűzet középső oszlopa, gyakori dátumszerű kódok). */
    private val COMMON = setOf("2580", "0852", "1004", "2000", "1122", "6969", "1010", "0007")

    /** Az első [length] jegy ([pin]) gyenge-e. */
    fun isWeak(pin: CharArray, length: Int = pin.size): Boolean {
        if (length < 2) return false
        return allSame(pin, length) || isSequence(pin, length, 1) || isSequence(pin, length, -1) ||
            isRepeatedPair(pin, length) || isCommon(pin, length)
    }

    private fun allSame(pin: CharArray, length: Int) = (1 until length).all { pin[it] == pin[0] }

    private fun isSequence(pin: CharArray, length: Int, step: Int) = (1 until length).all { pin[it] - pin[it - 1] == step }

    private fun isRepeatedPair(pin: CharArray, length: Int) = length % 2 == 0 && (2 until length).all { pin[it] == pin[it - 2] }

    private fun isCommon(pin: CharArray, length: Int): Boolean {
        if (length != COMMON_LENGTH) return false
        return COMMON.any { common -> common.indices.all { common[it] == pin[it] } }
    }

    private const val COMMON_LENGTH = 4
}
