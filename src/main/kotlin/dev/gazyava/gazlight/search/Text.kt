package dev.gazyava.gazlight.search

import java.text.Normalizer
import java.util.Locale

private val whitespace = Regex("[\\p{Z}\\s]+")
private val words = Regex("[\\p{L}\\p{M}\\p{N}]+")

internal fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT).replace("ß", "ss").replace('ς', 'σ').trim().replace(whitespace, " ")

internal fun tokens(value: String) = words.findAll(value).map { it.value }.toList()

private const val LATIN = "qwertyuiop[]asdfghjkl;'zxcvbnm,."
private const val CYRILLIC = "йцукенгшщзхъфывапролджэячсмитьбю"
private const val RUSSIAN = "абвгдеёжзийклмнопрстуфхцчшщъыьэюя"
private val transliteration = listOf(
    "a", "b", "v", "g", "d", "e", "yo", "zh", "z", "i", "y", "k", "l", "m", "n", "o",
    "p", "r", "s", "t", "u", "f", "kh", "ts", "ch", "sh", "shch", "", "y", "", "e", "yu", "ya"
)
private val latinToRussian = mapOf(
    "shch" to 'щ', "sch" to 'щ', "yo" to 'ё', "zh" to 'ж', "kh" to 'х', "ts" to 'ц',
    "ch" to 'ч', "sh" to 'ш', "yu" to 'ю', "ya" to 'я', "iy" to 'и', "yy" to 'ы'
)
private const val SINGLE = "абцдефгхийклмнопкрстуввхыз"

private fun layout(text: String, from: String, to: String) = buildString {
    for (char in text) {
        val i = from.indexOf(char)
        append(if (i < 0) char else to[i])
    }
}

private fun transliterate(text: String): String = buildString {
    var i = 0
    while (i < text.length) {
        val char = text[i]
        val cyrillic = RUSSIAN.indexOf(char)
        when {
            cyrillic >= 0 -> append(transliteration[cyrillic])
            char in 'a'..'z' -> {
                val pair = latinToRussian.entries.firstOrNull { text.startsWith(it.key, i) }
                if (pair != null) {
                    append(pair.value)
                    i += pair.key.length - 1
                } else append(SINGLE[char - 'a'])
            }
            else -> append(char)
        }
        i++
    }
}

enum class MatchKind(val tier: Int, val lexical: Double) {
    ID(0, 1.0), NAME(1, 1.0),
    TOKEN(2, 0.9), PREFIX(2, 0.83), SUBSTRING(2, 0.77),
    INITIALS(3, 0.75), YO(3, 0.95), LAYOUT(3, 0.9), TRANSLITERATION(3, 0.86),
    LAYOUT_TRANSLITERATION(3, 0.8), SYNONYM(3, 0.8), INTENT(3, 0.75),
    FUZZY(4, 0.65), BROWSE(5, 0.0)
}

internal data class Variant(val text: String, val kind: MatchKind)

/** Two steps at most: фдьфя → almaz → алмаз. No recursive synonym or layout expansion. */
internal fun alternatives(query: String, synonyms: List<String>): List<Variant> {
    val result = mutableListOf<Variant>()
    fun add(text: String, kind: MatchKind) {
        if (result.size < 8 && text != query && text.length in 2..128 && result.none { it.text == text }) {
            result.add(Variant(text, kind))
        }
    }
    if (query.length >= 3 && query.any(Char::isLetter)) {
        val switched = if (query.any { it in 'а'..'я' }) layout(query, CYRILLIC, LATIN)
            else layout(query, LATIN, CYRILLIC)
        add(switched, MatchKind.LAYOUT)
        add(transliterate(query), MatchKind.TRANSLITERATION)
        add(transliterate(switched), MatchKind.LAYOUT_TRANSLITERATION)
    }
    for (word in synonyms.take(5)) add(word, MatchKind.SYNONYM)
    return result
}

/** Banded optimal string alignment distance. Only called for shortlisted dictionary words. */
internal fun closeEnough(a: String, b: String, max: Int): Boolean {
    if (kotlin.math.abs(a.length - b.length) > max) return false
    val inf = max + 1
    var prev2 = IntArray(b.length + 1)
    var prev = IntArray(b.length + 1) { it }
    var row = IntArray(b.length + 1)
    for (i in 1..a.length) {
        val start = maxOf(1, i - max)
        val end = minOf(b.length, i + max)
        row[start - 1] = if (start == 1) i else inf
        if (end < b.length) row[end + 1] = inf
        var best = inf
        for (j in start..end) {
            var cost = minOf(prev[j] + 1, row[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                cost = minOf(cost, prev2[j - 2] + 1)
            }
            row[j] = cost
            best = minOf(best, cost)
        }
        if (best > max) return false
        val swap = prev2
        prev2 = prev
        prev = row
        row = swap
    }
    return prev[b.length] <= max
}
