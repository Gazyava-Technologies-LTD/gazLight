package dev.gazyava.gazlight.search

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.exp
import kotlin.math.ln

class RankTest {
    private val a = ItemHit("m:a", "Diamond", translations = listOf("Алмаз"))
    private val b = ItemHit("m:b", "Diamond", translations = listOf("Алмаз"))
    private val c = ItemHit("m:c", "Diamond ore", block = true)
    private val literal = ItemHit("m:d", "фдьфя")
    private val index = ItemIndex(listOf(literal, c, b, a))
    private val used = SearchContext(held = setOf(b.id), carried = setOf(b.id),
        usage = mapOf(b.id to Usage(15, 5)), nowMs = 1_800_005)

    @Test fun contributionsUseBoundedLogFrequencyAndHalfHourDecay() {
        val page = index.search("diamond", used)
        val top = page.results.first()
        assertEquals(b, top.hit)
        with(top.trace) {
            assertEquals(0.6, lexical, 1e-12)
            assertEquals(0.15, context, 1e-12)
            assertEquals(0.1, availability, 1e-12)
            assertEquals(0.10 * ln(16.0) / ln(256.0), frequency, 1e-12)
            assertEquals(0.05 * exp(-1.0), recency, 1e-12)
            assertEquals(0.90 + recency, score, 1e-12)
        }
        val trace = index.search("diamond", used.copy(nowMs = 0, usage = mapOf(b.id to Usage(9000, 100)))).results.first().trace
        assertEquals(1.0, trace.score, 1e-12)
        assertTrue(trace.score in 0.0..1.0)
    }

    @Test fun exactHitsHaveAbsolutePriorityAndTiesAreStable() {
        val pinned = used.copy(pins = setOf(c.id, b.id))
        assertEquals(a, index.search("m:a", pinned).results.first().hit)
        assertEquals(literal, index.search("фдьфя", pinned).results.first().hit)
        assertEquals(listOf(a, b, c), index.filter("diamond"))
        assertEquals(b, index.search("diamond", SearchContext(pins = setOf(b.id))).results.first().hit)
        assertEquals(b, index.search("diamond", used.copy(pins = setOf(a.id))).results.first().hit)
        assertEquals(c, index.search("diamond", pinned.copy(scope = ItemScope.BLOCKS)).results.single().hit)
        assertTrue(index.search("m:a", pinned.copy(scope = ItemScope.FAVORITES)).results.isEmpty())
    }

    @Test fun pinnedThenRecentThenBrowse() {
        val context = used.copy(pins = setOf(c.id), usage = used.usage + (literal.id to Usage(1, 10)))
        assertEquals(listOf(c, literal, b, a), index.search("", context).results.map { it.hit })
        assertEquals(listOf(a, b, c, literal), index.filter(""))
    }

    @Test fun changingAndResettingWeightsKeepsComponentsFinite() {
        val lexicalOnly = Weights(0.2, 0.0, 0.0, 0.0, 0.0)
        val first = index.search("diamond", used.copy(weights = lexicalOnly)).results.first()
        assertEquals(a, first.hit)
        assertEquals(1.0, first.trace.score, 0.0)
        assertEquals(b, index.search("diamond", used.copy(weights = Weights())).results.first().hit)
        assertEquals(lexicalOnly, lexicalOnly.adjust(0, -20))
        assertEquals(1.0, lexicalOnly.adjust(0, 100).lexical, 0.0)
        for (invalid in listOf(-0.1, 1.1, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) { Weights(context = invalid) }
        }
        assertThrows(IllegalArgumentException::class.java) { Weights(0.0, 0.0, 0.0, 0.0, 0.0) }
    }

    @Test fun recordingRequiresExplicitCallsAndEvictsLeastRecent() {
        val history = ActivationHistory()
        repeat(300) { history.record(b.id, it.toLong()) }
        val snapshot = history.snapshot()
        assertEquals(Usage(255, 299), snapshot[b.id])
        index.search("diamond", SearchContext(usage = snapshot))
        assertEquals(snapshot, history.snapshot())
        repeat(128) { history.record("m:other_$it", 300L + it) }
        assertEquals(128, history.snapshot().size)
        assertFalse(history.snapshot().containsKey(b.id))
        history.clear()
        assertTrue(history.snapshot().isEmpty())
        assertEquals(Usage(255, 299), snapshot[b.id])
    }
}
