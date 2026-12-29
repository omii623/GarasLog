package io.github.omii623.garaslog.ui.about

/**
 * A 70–80 karakternél tördelt licencszöveg bekezdései: a bekezdésen belüli sortörések a telefonon rosszul törnének, ezért
 * szóközzé válnak. Új bekezdés üres sornál kezdődik; a szavak nem változnak.
 */
internal fun licenseParagraphs(text: String): List<String> {
    val paragraphs = mutableListOf<MutableList<String>>()
    var startNew = true
    text.lineSequence().map { it.trim() }.forEach { line ->
        if (line.isEmpty()) {
            startNew = true
        } else {
            if (startNew) paragraphs += mutableListOf<String>()
            paragraphs.last() += line
            startNew = false
        }
    }
    return paragraphs.map { it.joinToString(" ") }
}
