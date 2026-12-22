package dev.gazyava.gazlight.search

data class ItemRequest(val index: ItemIndex, val text: String, val context: SearchContext, val limit: Int = 4096) {
    fun evaluate(): SearchPage {
        val start = System.nanoTime()
        val page = index.search(text, context, limit)
        return page.copy(engineNanos = System.nanoTime() - start)
    }
}

fun interface SearchRunner {
    fun request(input: ItemRequest, publish: (SearchPage) -> Unit)
}
