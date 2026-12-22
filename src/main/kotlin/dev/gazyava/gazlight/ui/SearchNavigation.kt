package dev.gazyava.gazlight.ui

import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.ItemIndex

enum class Category { ALL, BLOCKS, ITEMS, FAVORITES }
enum class Layer { LIST, PREVIEW, ACTIONS, CATEGORIES, SETTINGS }

class SearchNavigation(private val favorites: MutableSet<String>) {
    var category = Category.ALL
        private set
    var layer = Layer.LIST
        private set
    var hits = emptyList<ItemHit>()
        private set
    var selected = 0
        private set
    var first = 0
        private set
    var option = 0
        private set
    val item get() = hits.getOrNull(selected)
    val modal get() = layer != Layer.LIST && layer != Layer.PREVIEW
    val favorite get() = item?.id in favorites
    private var parent = Layer.LIST
    private var rows = 1
    private var query = ""
    private var index: ItemIndex? = null

    fun update(source: ItemIndex?, text: String) {
        val keep = if (query == text) item?.id else null
        index = source
        query = text
        hits = source?.filter(text).orEmpty().filter {
            when (category) {
                Category.ALL -> true
                Category.BLOCKS -> it.block
                Category.ITEMS -> !it.block
                Category.FAVORITES -> it.id in favorites
            }
        }
        if (hits.isEmpty() || (keep != null && hits.none { it.id == keep })) {
            if (layer == Layer.PREVIEW || layer == Layer.ACTIONS) layer = Layer.LIST
            parent = Layer.LIST
        }
        select(if (keep == null) 0 else hits.indexOfFirst { it.id == keep })
    }

    fun resize(visible: Int) {
        rows = visible
        select(selected)
    }

    fun select(position: Int) {
        selected = position.coerceIn(0, maxOf(0, hits.lastIndex))
        first = first.coerceIn(maxOf(0, selected - rows + 1), minOf(selected, maxOf(0, hits.size - rows)))
    }

    fun visible(slot: Int) = if (slot in 0 until rows) hits.getOrNull(first + slot) else null

    fun choose(category: Category) {
        this.category = category
        layer = Layer.LIST
        update(index, query)
    }

    fun toggleFavorite() {
        val id = item?.id ?: return
        if (!favorites.add(id)) favorites.remove(id)
        if (category == Category.FAVORITES) update(index, query)
    }

    fun show(target: Layer) {
        if ((target == Layer.PREVIEW || target == Layer.ACTIONS) && item == null) return
        if (modal) layer = parent
        parent = layer
        layer = target
        option = if (target == Layer.CATEGORIES) category.ordinal else 0
    }

    fun highlight(position: Int, count: Int) {
        option = position.mod(count)
    }

    // True means that the navigation stack consumed Escape.
    fun back(): Boolean {
        when {
            modal -> layer = parent
            layer == Layer.PREVIEW -> layer = Layer.LIST
            category != Category.ALL -> choose(Category.ALL)
            else -> return false
        }
        return true
    }
}
