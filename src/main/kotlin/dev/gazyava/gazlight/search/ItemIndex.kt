package dev.gazyava.gazlight.search

import java.text.Normalizer
import java.util.Locale

data class ItemHit(val id: String, val title: String, val block: Boolean = false)
data class ItemSnapshot(val index: ItemIndex? = null, val failed: Boolean = false)

private val whitespace = Regex("[\\p{Z}\\s]+")
private fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT).trim().replace(whitespace, " ")

class ItemIndex(items: List<ItemHit>) {
    private class Entry(val hit: ItemHit) {
        val name = normalize(hit.title)
        val path = hit.id.substringAfter(':').replace('_', ' ')
    }

    private val entries = items.sortedBy { it.id }.map(::Entry)

    fun filter(input: String): List<ItemHit> {
        val query = normalize(input)
        val exact = mutableListOf<ItemHit>()
        val partial = mutableListOf<ItemHit>()
        for (entry in entries) {
            val item = entry.hit
            when {
                query == item.id -> exact.add(0, item)
                query == entry.name || query == entry.path -> exact.add(item)
                query in item.id || query in entry.name || query in entry.path -> partial.add(item)
            }
        }
        return exact + partial
    }
}
