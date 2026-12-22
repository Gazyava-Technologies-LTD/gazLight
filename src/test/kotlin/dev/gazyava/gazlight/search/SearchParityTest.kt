package dev.gazyava.gazlight.search

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class SearchParityTest {
    private val random = Random(2603)
    private val documents = List(480) { i ->
        val tool = i % 3 == 0
        val facts = if (i % 7 == 0) null else ItemFacts(
            tags = if (tool) setOf("minecraft:swords") else emptySet(),
            stack = if (tool) 1 else 64,
            damage = if (tool) i / 30.0 else null,
            food = if (i % 5 == 0) i % 8 else null,
            enchantable = if (i % 19 == 0) null else tool
        )
        ItemHit("pack${i % 3}:item_$i", when (i % 4) {
            0 -> "Diamond"
            1 -> "Diamond ore $i"
            2 -> "Diamonds $i"
            else -> "Rediamond $i"
        }, i % 2 == 0, listOf("Алмаз $i"), facts)
    }.shuffled(random)
    private val index = ItemIndex(documents)

    @Test fun limitedResultsEqualExhaustiveScoringWithLateBoostsAndTies() {
        fun keys(count: Int) = List(count) { documents.random(random).id }.toSet()
        repeat(150) { n ->
            val query = listOf("", "d", "diamond", "алмаз", "diamnd", "type:sword damage:>4", "mod:pack1 d",
                "enchantable:false stack:>=2", "i", "0", "алм").random(random)
            val limit = random.nextInt(1, 23)
            val context = SearchContext(ItemScope.entries.random(random), keys(60), keys(3), keys(12),
                keys(24).associateWith { Usage(random.nextInt(1, 256), random.nextLong(10000)) }, 10000,
                if (n % 3 == 0) Weights(lexical = 0.0) else Weights())
            val all = index.search(query, context, documents.size)
            val page = index.search(query, context, limit)
            assertEquals("totals $query", all.results.size, page.total)
            assertEquals("order $query", all.results.take(limit), page.results)
        }
    }

    @Test fun categoricalPostingsAndNumericColumnsAgreeWithScan() {
        for (min in listOf(-1, 0, 3, 10, 20)) {
            val expected = documents.filter {
                val facts = it.facts
                facts != null && "minecraft:swords" in facts.tags && facts.damage != null && facts.damage > min
            }.sortedBy { it.id }
            assertEquals(expected, index.filter("damage:>$min type:sword"))
        }
        assertEquals(documents.filter { it.facts?.enchantable == false && it.facts.stack == 64 }.sortedBy { it.id },
            index.filter("stack:64 enchantable:false"))
        assertEquals(documents.filter { it.id.startsWith("pack1:") && it.block }.sortedBy { it.id },
            index.filter("mod:pack1 type:block"))
        assertEquals(documents.filter { (it.facts?.food ?: -1) >= 0 }.sortedBy { it.id }, index.filter("food:>=0"))
    }
}
