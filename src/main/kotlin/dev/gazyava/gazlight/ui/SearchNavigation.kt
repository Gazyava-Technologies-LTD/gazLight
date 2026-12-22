package dev.gazyava.gazlight.ui

import dev.gazyava.gazlight.search.AliasAction
import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.ItemIndex
import dev.gazyava.gazlight.search.ItemScope
import dev.gazyava.gazlight.search.Route
import dev.gazyava.gazlight.search.SearchContext
import dev.gazyava.gazlight.search.SearchPage

typealias Category = ItemScope
enum class Layer { LIST, PREVIEW, ACTIONS, CATEGORIES, SETTINGS, WEIGHTS }

class SearchNavigation(
    private val favorites: MutableSet<String>,
    private val context: () -> SearchContext = { SearchContext() }
) {
    var category = Category.ALL
        private set
    var layer = Layer.LIST
        private set
    var hits = emptyList<ItemHit>()
        private set
    var page: SearchPage? = null
        private set
    var selected = 0
        private set
    var first = 0
        private set
    var option = 0
        private set
    val item get() = hits.getOrNull(selected)
    val trace get() = page?.results?.getOrNull(selected)?.trace
    val proposals get() = page?.query?.proposals.orEmpty()
    val proposal get() = proposals.getOrNull(selected)
    val openActions get() = page?.query?.route == Route.ACTIONS || page?.query?.alias?.action == AliasAction.ACTIONS
    val modal get() = layer != Layer.LIST && layer != Layer.PREVIEW
    val favorite get() = item?.id in favorites
    private var parent = Layer.LIST
    private var rows = 1
    private var query = ""
    private var index: ItemIndex? = null
    private data class Location(val scope: Category, val id: String?, val preview: Boolean)
    private val forward = ArrayDeque<Location>()

    fun update(source: ItemIndex?, text: String) {
        if (query != text || index !== source) forward.clear()
        val keep = if (query == text) item?.id else null
        index = source
        query = text
        page = source?.search(text, context().copy(scope = category, pins = favorites.toSet()), limit = 4096)
        hits = page?.results.orEmpty().map { it.hit }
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
        selected = position.coerceIn(0, maxOf(0, hits.lastIndex, proposals.lastIndex))
        if (proposals.isNotEmpty()) {
            first = 0
            return
        }
        first = first.coerceIn(maxOf(0, selected - rows + 1), minOf(selected, maxOf(0, hits.size - rows)))
    }

    fun visible(slot: Int) = if (slot in 0 until rows) hits.getOrNull(first + slot) else null

    fun choose(category: Category) {
        forward.clear()
        setCategory(category)
    }

    private fun setCategory(category: Category) {
        this.category = category
        layer = Layer.LIST
        update(index, query)
    }

    fun toggleFavorite() {
        val id = item?.id ?: return
        forward.clear()
        if (!favorites.add(id)) favorites.remove(id)
        update(index, query)
    }

    fun show(target: Layer) {
        if (target == Layer.PREVIEW && item == null && proposal == null || target == Layer.ACTIONS && item == null) return
        if (target == Layer.PREVIEW) forward.clear()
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
            layer == Layer.WEIGHTS -> {
                layer = Layer.SETTINGS
                option = 5
            }
            modal -> layer = parent
            else -> {
                if (layer == Layer.LIST && category == Category.ALL) return false
                forward.addLast(Location(category, item?.id, layer == Layer.PREVIEW))
                if (layer == Layer.PREVIEW) layer = Layer.LIST else setCategory(Category.ALL)
            }
        }
        return true
    }

    fun forward() {
        if (modal) return
        val location = forward.removeLastOrNull() ?: return
        setCategory(location.scope)
        select(hits.indexOfFirst { it.id == location.id })
        if (location.preview && item != null) layer = Layer.PREVIEW
    }
}
