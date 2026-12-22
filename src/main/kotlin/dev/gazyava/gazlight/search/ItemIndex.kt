package dev.gazyava.gazlight.search

import java.util.BitSet
import java.util.PriorityQueue

data class ItemHit(
    val id: String, val title: String, val block: Boolean = false,
    val translations: List<String> = emptyList()
)

data class ItemSnapshot(val index: ItemIndex? = null, val failed: Boolean = false)
data class SearchPage(val results: List<RankedItem>, val total: Int)

class ItemIndex(items: List<ItemHit>) {
    private val entries = items.sortedBy { it.id }
    private val postings = Postings(entries)

    fun filter(input: String): List<ItemHit> =
        search(input, limit = entries.size.coerceAtLeast(1)).results.map { it.hit }

    fun search(input: String, context: SearchContext = SearchContext(), limit: Int = 256): SearchPage {
        require(limit > 0)
        val query = normalize(input)
        val matches = postings.lookup(query, emptyList(), false)
        return rank(matches, context, limit)
    }

    private fun rank(matches: List<Matches>, context: SearchContext, limit: Int): SearchPage {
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
                if (context.permits(hit)) {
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
        return SearchPage(best.sortedWith(bestFirst), total)
    }
}
