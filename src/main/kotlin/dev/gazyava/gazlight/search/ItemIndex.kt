package dev.gazyava.gazlight.search

import java.util.BitSet
import java.util.PriorityQueue

data class ItemHit(
    val id: String, val title: String, val block: Boolean = false,
    val translations: List<String> = emptyList(), val facts: ItemFacts? = null
)

data class ItemSnapshot(val index: ItemIndex? = null, val failed: Boolean = false, val rebuilding: Boolean = false)
data class SearchPage(
    val query: Query, val results: List<RankedItem> = emptyList(), val total: Int = results.size, val engineNanos: Long = 0
)

class ItemIndex(items: List<ItemHit>, private val dictionary: IntentDictionary = IntentDictionary.bundled) {
    private val entries = items.sortedBy { it.id }
    private val postings = Postings(entries)
    private val filters = FilterPostings(entries)
    private val namespaces = entries.mapTo(mutableSetOf("minecraft")) { it.id.substringBefore(':') }
    private val hasFacts = entries.any { it.facts != null }

    fun filter(input: String): List<ItemHit> =
        search(input, limit = entries.size.coerceAtLeast(1)).results.map { it.hit }

    fun search(input: String, context: SearchContext = SearchContext(), limit: Int = 256): SearchPage {
        require(limit > 0)
        val parsed = Query.parse(input, namespaces)
        if (parsed.issue != null || parsed.route == Route.HELP) return SearchPage(parsed)
        val query = if (postings.exactName(parsed.text)) parsed
            else dictionary.resolve(parsed, context.scope == ItemScope.ALL)
        if (query.issue != null || query.proposals.isNotEmpty()) return SearchPage(query)
        if (query.route !in listOf(Route.SEARCH, Route.ITEMS, Route.ACTIONS, Route.DIAGNOSTICS)) {
            return SearchPage(query.copy(issue = SearchIssue.UNAVAILABLE))
        }
        if (!hasFacts && query.filters.any { it.needsWorld }) return SearchPage(query.copy(issue = SearchIssue.WORLD))
        query.alias?.let { alias ->
            val target = postings.target(alias.item) ?: return SearchPage(query.copy(issue = SearchIssue.UNAVAILABLE))
            return rank(query, listOf(target), context, limit)
        }
        val category = dictionary.category(query)
        val matches = postings.lookup(query.text, dictionary.synonyms(query), query.literal, category)
        if (!hasFacts && (category == ItemIntent.FOOD || category == ItemIntent.LIGHT) && matches.all { it.ids.isEmpty }) {
            return SearchPage(query.copy(issue = SearchIssue.WORLD))
        }
        return rank(query, matches, context, limit)
    }

    private fun rank(query: Query, matches: List<Matches>, context: SearchContext, limit: Int): SearchPage {
        val ordered = matches.sortedWith(compareBy<Matches> { it.kind.tier }.thenByDescending { it.lexical })
        val seen = BitSet()
        val allowed = filters.allowed(matches, query.filters, context)
        val best = PriorityQueue(minOf(limit, 256), bestFirst.reversed())
        var boosted: BitSet? = null
        var total = 0
        for (match in ordered) {
            checkSearchActive()
            match.ids.andNot(seen)
            seen.or(match.ids)
            val ids = match.ids
            if (allowed != null) ids.and(allowed)
            total += ids.cardinality()
            if (best.size == limit && best.peek().trace.kind.tier < match.kind.tier) continue
            var id = ids.nextSetBit(0)
            var retained = 0
            while (id >= 0) {
                if (retained and 255 == 0) checkSearchActive()
                val hit = entries[id]
                val result = RankedItem(hit, context.trace(hit, match))
                if (best.size < limit) best.add(result)
                else if (bestFirst.compare(result, best.peek()) < 0) {
                    best.remove()
                    best.add(result)
                }
                // A group shares its lexical score and is already in ID order. Only explicit
                // boosts can lift a later item above the first limit eligible members.
                if (++retained == limit && ids.length() > id + 1) {
                    if (boosted == null) boosted = boostSet(context)
                    ids.and(boosted)
                }
                id = ids.nextSetBit(id + 1)
            }
        }
        return SearchPage(query, best.sortedWith(bestFirst), total)
    }

    private fun boostSet(context: SearchContext): BitSet {
        val result = BitSet()
        for (keys in listOf(context.held, context.carried, context.pins, context.usage.keys)) {
            for (key in keys) {
                val id = entries.binarySearchBy(key) { it.id }
                if (id >= 0) result.set(id)
            }
        }
        return result
    }
}
