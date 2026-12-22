package dev.gazyava.gazlight.ui

import dev.gazyava.gazlight.search.AliasAction
import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.ItemIndex
import dev.gazyava.gazlight.search.ItemRequest
import dev.gazyava.gazlight.search.ItemScope
import dev.gazyava.gazlight.search.Route
import dev.gazyava.gazlight.search.SearchContext
import dev.gazyava.gazlight.search.SearchPage
import dev.gazyava.gazlight.search.SearchRunner

typealias Category = ItemScope
enum class Layer { LIST, PREVIEW, ACTIONS, CATEGORIES, SETTINGS, WEIGHTS }

class SearchNavigation(
    private val favorites: MutableSet<String>,
    private val context: () -> SearchContext = { SearchContext() },
    private val runner: SearchRunner = SearchRunner { request, publish -> publish(request.evaluate()) }
) {
    var category = Category.ALL
        private set
    var layer = Layer.LIST
        private set
    var hits = emptyList<ItemHit>()
        private set
    var page: SearchPage? = null
        private set
    var pending = false
        private set
    var startedNanos = 0L
        private set
    private var requestId = 0L
    private var restoreId: String? = null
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
    val messageQuery get() = page?.query?.takeIf { it.issue != null || it.route == Route.HELP }
    val categoryVisible get() = detail || (proposal == null && messageQuery == null)
    val openActions get() = page?.query?.route == Route.ACTIONS || page?.query?.alias?.action == AliasAction.ACTIONS
    val modal get() = layer != Layer.LIST && layer != Layer.PREVIEW
    val detail get() = layer == Layer.PREVIEW || modal && parent == Layer.PREVIEW
    val favorite get() = item?.id in favorites
    private var parent = Layer.LIST
    private var rows = 1
    private var query = ""
    private var index: ItemIndex? = null
    private data class Location(val scope: Category, val id: String?, val preview: Boolean)
    private val forward = ArrayDeque<Location>()

    fun update(source: ItemIndex?, text: String) = load(source, text, null)

    private fun load(source: ItemIndex?, text: String, location: Location?) {
        val request = ++requestId
        startedNanos = System.nanoTime()
        if (query != text || index !== source) forward.clear()
        val keep = location?.id ?: if (query == text) item?.id ?: restoreId else null
        restoreId = keep
        index = source
        query = text
        page = null
        hits = emptyList()
        pending = source != null
        if (keep == null) {
            if (layer == Layer.PREVIEW || layer == Layer.ACTIONS) layer = Layer.LIST
            parent = Layer.LIST
            select(0)
        }
        if (source == null) return
        val captured = context().copy(scope = category, pins = favorites.toSet())
        runner.request(ItemRequest(source, text, captured)) { result ->
            if (request != requestId) return@request
            page = result
            pending = false
            restoreId = null
            hits = result.results.map { it.hit }
            val position = if (keep == null) -1 else hits.indexOfFirst { it.id == keep }
            if (position < 0 && keep != null) {
                if (layer == Layer.PREVIEW || layer == Layer.ACTIONS) layer = Layer.LIST
                parent = Layer.LIST
            }
            select(position)
            if (position >= 0 && location?.preview == true && layer == Layer.LIST) layer = Layer.PREVIEW
        }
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
        category = location.scope
        layer = Layer.LIST
        load(index, query, location)
    }
}
