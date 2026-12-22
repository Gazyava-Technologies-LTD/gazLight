package dev.gazyava.gazlight.search

import kotlin.math.exp
import kotlin.math.ln1p

data class Weights(
    val lexical: Double = 0.60, val context: Double = 0.15, val availability: Double = 0.10,
    val frequency: Double = 0.10, val recency: Double = 0.05
) {
    val total = lexical + context + availability + frequency + recency
    init {
        require(listOf(lexical, context, availability, frequency, recency).all { it in 0.0..1.0 })
        require(total > 0.0)
    }

    fun values() = listOf(lexical, context, availability, frequency, recency)

    fun adjust(index: Int, delta: Int): Weights {
        val next = values().toMutableList()
        val current = kotlin.math.round(next[index] * 100).toInt()
        next[index] = (current + delta).coerceIn(0, 100) / 100.0
        if (next.all { it == 0.0 }) return this
        return Weights(next[0], next[1], next[2], next[3], next[4])
    }
}

data class Usage(val count: Int, val lastMs: Long)

/** Session-only, bounded and keyed by registry ID. Recording is explicit, never triggered by ranking. */
class ActivationHistory {
    private val recent = linkedMapOf<String, Usage>()

    fun record(id: String, nowMs: Long) {
        val count = recent.remove(id)?.count ?: 0
        recent[id] = Usage((count + 1).coerceAtMost(255), nowMs)
        if (recent.size > 128) recent.remove(recent.keys.first())
    }

    fun snapshot() = recent.toMap()
    fun clear() = recent.clear()
}

enum class ItemScope { ALL, BLOCKS, ITEMS, FAVORITES }

data class SearchContext(
    val scope: ItemScope = ItemScope.ALL,
    val pins: Set<String> = emptySet(),
    val held: Set<String> = emptySet(),
    val carried: Set<String> = emptySet(),
    val usage: Map<String, Usage> = emptyMap(),
    val nowMs: Long = 0,
    val weights: Weights = Weights()
) {
    fun permits(hit: ItemHit) = when (scope) {
        ItemScope.ALL -> true
        ItemScope.BLOCKS -> hit.block
        ItemScope.ITEMS -> !hit.block
        ItemScope.FAVORITES -> hit.id in pins
    }

    internal fun trace(hit: ItemHit, match: Matches): RankTrace {
        val history = usage[hit.id]
        val frequency = if (history == null) 0.0 else ln1p(history.count.coerceIn(0, 255).toDouble()) / ln1p(255.0)
        val recency = if (history == null) 0.0 else exp(-(nowMs - history.lastMs).coerceAtLeast(0) / 1_800_000.0)
        val total = weights.total
        return RankTrace(
            match.kind, match.text, hit.id in pins,
            match.lexical * weights.lexical / total,
            if (hit.id in held) weights.context / total else 0.0,
            if (hit.id in carried) weights.availability / total else 0.0,
            frequency * weights.frequency / total, recency * weights.recency / total,
            if (match.kind == MatchKind.BROWSE) history?.lastMs else null
        )
    }
}

data class RankTrace(
    val kind: MatchKind, val matched: String, val pinned: Boolean,
    val lexical: Double, val context: Double, val availability: Double, val frequency: Double, val recency: Double,
    val lastActivation: Long? = null
) {
    val score = lexical + context + availability + frequency + recency
}

data class RankedItem(val hit: ItemHit, val trace: RankTrace)

internal val bestFirst = compareBy<RankedItem> { it.trace.kind.tier }
    .thenByDescending { it.trace.kind == MatchKind.BROWSE && it.trace.pinned }
    .thenByDescending { it.trace.lastActivation }
    .thenByDescending { it.trace.score }
    .thenByDescending { it.trace.pinned }
    .thenBy { it.hit.id }
