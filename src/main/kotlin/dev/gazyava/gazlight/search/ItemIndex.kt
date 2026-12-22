package dev.gazyava.gazlight.search

import java.util.BitSet
import java.util.PriorityQueue

data class ItemHit(
    val id: String, val title: String, val block: Boolean = false,
    val translations: List<String> = emptyList(), val facts: ItemFacts? = null
)

data class ItemSnapshot(val index: ItemIndex? = null, val failed: Boolean = false)
data class SearchPage(val query: Query, val results: List<RankedItem> = emptyList(), val total: Int = results.size)

class ItemIndex(items: List<ItemHit>) {
    private val entries = items.sortedBy { it.id }
    private val postings = Postings(entries)
    private val namespaces = entries.mapTo(mutableSetOf("minecraft")) { it.id.substringBefore(':') }
    private val hasFacts = entries.any { it.facts != null }

    fun filter(input: String): List<ItemHit> =
        search(input, limit = entries.size.coerceAtLeast(1)).results.map { it.hit }

    fun search(input: String, context: SearchContext = SearchContext(), limit: Int = 256): SearchPage {
        require(limit > 0)
        val query = Query.parse(input, namespaces)
        if (query.issue != null || query.route == Route.HELP) return SearchPage(query)
        if (query.route !in listOf(Route.SEARCH, Route.ITEMS, Route.ACTIONS, Route.DIAGNOSTICS)) {
            return SearchPage(query.copy(issue = SearchIssue.UNAVAILABLE))
        }
        if (!hasFacts && query.filters.any { it.needsWorld }) return SearchPage(query.copy(issue = SearchIssue.WORLD))
        val matches = postings.lookup(query.text, emptyList(), query.literal)
        return rank(query, matches, context, limit)
    }

    private fun rank(query: Query, matches: List<Matches>, context: SearchContext, limit: Int): SearchPage {
        val ordered = matches.sortedWith(compareBy<Matches> { it.kind.tier }.thenByDescending { it.lexical })
        val seen = BitSet()
        val best = PriorityQueue(minOf(limit, 256), bestFirst.reversed())
        var total = 0
        for (match in ordered) {
            checkSearchActive()
            match.ids.andNot(seen)
            seen.or(match.ids)
            var id = match.ids.nextSetBit(0)
            while (id >= 0) {
                if (id % 256 == 0) checkSearchActive()
                val hit = entries[id]
                if (context.permits(hit) && query.filters.all { it.accepts(hit) }) {
                    total++
                    val result = RankedItem(hit, context.trace(hit, match))
                    if (best.size < limit) best.add(result)
                    else if (bestFirst.compare(result, best.peek()) < 0) {
                        best.remove()
                        best.add(result)
                    }
                }
                id = match.ids.nextSetBit(id + 1)
            }
        }
        return SearchPage(query, best.sortedWith(bestFirst), total)
    }
}
