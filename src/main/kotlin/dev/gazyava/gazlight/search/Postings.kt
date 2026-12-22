package dev.gazyava.gazlight.search

import java.util.BitSet
import java.util.concurrent.CancellationException
import kotlin.math.abs

internal fun checkSearchActive() {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded search")
}

// IDs arrive in strictly increasing order except for a repeated alias of the same item.
internal class Ids {
    private var data = IntArray(1)
    var size = 0
        private set

    fun add(id: Int) {
        if (size > 0 && data[size - 1] == id) return
        if (data.size == size) data = data.copyOf(size * 2)
        data[size++] = id
    }

    inline fun each(visit: (Int) -> Unit) {
        for (i in 0 until size) {
            if (i and 1023 == 1023) checkSearchActive()
            visit(data[i])
        }
    }

    fun includeIn(result: BitSet) = each { result.set(it) }
}

internal data class Matches(
    val kind: MatchKind, val text: String, val ids: BitSet, val lexical: Double = kind.lexical
)

/** Immutable after construction. Postings contain ordinals in the sorted registry snapshot. */
internal class Postings(private val items: List<ItemHit>) {
    private val names = HashMap<String, Ids>()
    private val words = HashMap<String, Ids>()
    private val initials = HashMap<String, Ids>()
    private val yo = HashMap<String, Ids>()
    private val grams = HashMap<Int, Ids>()
    private val single = HashMap<Char, BitSet>()
    private val categories = ItemIntent.entries.associateWith { BitSet() }
    private val vocabulary: Array<String>

    init {
        for ((ordinal, item) in items.withIndex()) {
            if (ordinal % 256 == 0) checkSearchActive()
            require(ordinal == 0 || items[ordinal - 1].id != item.id) { "Duplicate registry ID" }
            for ((category, ids) in categories) if (category.accepts(item)) ids.set(ordinal)
            val rawPath = item.id.substringAfter(':')
            val path = rawPath.replace('_', ' ')
            if (path != rawPath) names.getOrPut(rawPath) { Ids() }.add(ordinal)
            words.getOrPut(item.id.substringBefore(':')) { Ids() }.add(ordinal)
            val labels = linkedSetOf(path, normalize(item.title))
            for (name in item.translations) labels.add(normalize(name))
            for (label in labels) {
                if (label.isBlank()) continue
                names.getOrPut(label) { Ids() }.add(ordinal)
                val tokens = tokens(label)
                for (word in tokens) {
                    words.getOrPut(word) { Ids() }.add(ordinal)
                    if ('ё' in word) yo.getOrPut(word.replace('ё', 'е')) { Ids() }.add(ordinal)
                }
                if (tokens.size in 2..12) {
                    val key = buildString { for (word in tokens) append(word.first()) }
                    initials.getOrPut(key) { Ids() }.add(ordinal)
                }
            }
        }
        vocabulary = words.keys.toTypedArray().apply { sort() }
        // Index bigrams once per distinct word, never once per document.
        for ((id, word) in vocabulary.withIndex()) {
            if (id % 1024 == 0) checkSearchActive()
            val ids = words.getValue(word)
            for (char in word) {
                // Limit dense postings to the two target alphabets and digits.
                if (char in 'a'..'z' || char in 'а'..'я' || char in '0'..'9' || char == 'ё') {
                    ids.includeIn(single.getOrPut(char) { BitSet() })
                }
            }
            for (i in 1 until word.length) grams.getOrPut(gram(word, i)) { Ids() }.add(id)
        }
    }

    private fun gram(value: String, i: Int) = (value[i - 1].code shl 16) or value[i].code

    fun exactName(query: String) = names.containsKey(query)

    fun target(id: String): Matches? {
        val ordinal = items.binarySearchBy(id) { it.id }
        return if (ordinal < 0) null else Matches(MatchKind.ID, id, BitSet().apply { set(ordinal) })
    }

    fun lookup(query: String, synonyms: List<String>, literal: Boolean, intent: ItemIntent?): List<Matches> {
        if (query.isEmpty()) return listOf(Matches(MatchKind.BROWSE, "", BitSet().apply { set(0, items.size) }))
        val groups = mutableListOf<Matches>()
        fun exact(value: String, kind: MatchKind, lexical: Double = kind.lexical) {
            val ids = names[value] ?: return
            groups.add(Matches(kind, value, BitSet().also(ids::includeIn), lexical))
        }
        target(query)?.let(groups::add)
        exact(query, MatchKind.NAME)
        if (intent != null) {
            groups.add(Matches(MatchKind.INTENT, intent.name.lowercase(), categories.getValue(intent).clone() as BitSet))
        }
        val parts = tokens(query).distinct()
        val punctuation = query.any { !it.isLetterOrDigit() && it != ' ' }
        if (literal || punctuation) {
            // A namespace or path separator is significant. Do not turn "mod:ore" into two loose words.
            val candidates = if (parts.isEmpty()) BitSet().apply { set(0, items.size) }
                else matching(parts, MatchKind.SUBSTRING)
            var i = candidates.nextSetBit(0)
            var checked = 0
            while (i >= 0) {
                if (checked++ and 255 == 0) checkSearchActive()
                val hit = items[i]
                if (query !in hit.id && query !in normalize(hit.title) &&
                    hit.translations.none { query in normalize(it) }) candidates.clear(i)
                i = candidates.nextSetBit(i + 1)
            }
            groups.add(Matches(MatchKind.SUBSTRING, query, candidates))
            // Punctuation can also be a Cyrillic letter typed on a Latin keyboard (e.g. ;tktpj).
            if (literal || query.any { !it.isLetter() && it !in " [];',." }) return groups
        } else {
            if (parts.isEmpty()) return groups
            for (kind in listOf(MatchKind.TOKEN, MatchKind.PREFIX, MatchKind.SUBSTRING)) {
                groups.add(Matches(kind, query, matching(parts, kind)))
            }
            if (parts.size == 1) {
                initials[query]?.let { groups.add(Matches(MatchKind.INITIALS, query, BitSet().also(it::includeIn))) }
            }
            if (query.any { it == 'е' || it == 'ё' }) {
                val folded = query.replace('ё', 'е')
                groups.add(Matches(MatchKind.YO, folded, matching(tokens(folded), MatchKind.YO)))
            }
        }
        for ((text, kind) in alternatives(query, synonyms)) {
            checkSearchActive()
            exact(text, kind)
            val alternate = tokens(text)
            if (alternate.isNotEmpty() && alternate.joinToString(" ") == text) {
                groups.add(Matches(kind, text, matching(alternate, MatchKind.PREFIX), kind.lexical - 0.1))
            }
        }
        if (parts.size == 1 && query.length in 4..40 && query.all(Char::isLetter) &&
            !names.containsKey(query) && !words.containsKey(query)) {
            for ((word, distance) in fuzzy(query)) {
                val score = MatchKind.FUZZY.lexical - 0.1 * (distance - 1)
                exact(word, MatchKind.FUZZY, score)
                groups.add(Matches(MatchKind.FUZZY, word, BitSet().also(words.getValue(word)::includeIn), score - 0.05))
            }
        }
        return groups
    }

    private fun matching(parts: List<String>, kind: MatchKind): BitSet {
        var result: BitSet? = null
        for (part in parts) {
            val ids = BitSet()
            when (kind) {
                MatchKind.TOKEN -> words[part]?.includeIn(ids)
                MatchKind.YO -> {
                    words[part]?.includeIn(ids)
                    yo[part]?.includeIn(ids)
                }
                MatchKind.PREFIX -> {
                    val start = vocabulary.binarySearch(part)
                    var i = if (start >= 0) start else -start - 1
                    while (i < vocabulary.size && vocabulary[i].startsWith(part)) {
                        if (i and 1023 == 0) checkSearchActive()
                        words.getValue(vocabulary[i++]).includeIn(ids)
                    }
                }
                MatchKind.SUBSTRING -> {
                    if (part.length == 1) {
                        val indexed = single[part[0]]
                        if (indexed != null) ids.or(indexed) else {
                            for ((index, word) in vocabulary.withIndex()) {
                                if (index and 1023 == 0) checkSearchActive()
                                if (part in word) words.getValue(word).includeIn(ids)
                            }
                        }
                    } else {
                        var rarest: Ids? = null
                        for (i in 1 until part.length) {
                            val postings = grams[gram(part, i)] ?: return BitSet()
                            if (rarest == null || rarest.size > postings.size) rarest = postings
                        }
                        rarest?.each { i ->
                            val word = vocabulary[i]
                            if (part in word) words.getValue(word).includeIn(ids)
                        }
                    }
                }
                else -> error("Invalid posting lookup")
            }
            if (result == null) result = ids else result.and(ids)
            if (result.isEmpty) return result
        }
        return result ?: BitSet()
    }

    private fun fuzzy(query: String): List<Pair<String, Int>> {
        val max = if (query.length >= 8) 2 else 1
        val counts = ByteArray(vocabulary.size)
        val candidates = BitSet()
        val visited = HashSet<Int>()
        for (i in 1 until query.length) {
            val key = gram(query, i)
            if (!visited.add(key)) continue
            grams[key]?.each { id ->
                if (abs(vocabulary[id].length - query.length) <= max) {
                    candidates.set(id)
                    counts[id]++
                }
            }
        }
        val hits = mutableListOf<Pair<String, Int>>()
        var budget = 96
        for (overlap in visited.size downTo maxOf(1, visited.size - 3 * max)) {
            checkSearchActive()
            var id = candidates.nextSetBit(0)
            while (id >= 0) {
                if (counts[id].toInt() == overlap) {
                    val word = vocabulary[id]
                    if (closeEnough(query, word, 1)) hits.add(word to 1)
                    else if (max == 2 && closeEnough(query, word, 2)) hits.add(word to 2)
                    if (--budget == 0 || hits.size == 8) return hits
                }
                id = candidates.nextSetBit(id + 1)
            }
        }
        return hits
    }
}
