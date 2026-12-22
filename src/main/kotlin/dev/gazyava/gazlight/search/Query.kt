package dev.gazyava.gazlight.search

enum class Route(val prefix: Char?) {
    SEARCH(null), ACTIONS('>'), COMMAND('/'), PLAYERS('@'), ITEMS('#'), HELP('?'), CALCULATOR('='),
    SETTINGS(':'), DIAGNOSTICS('!'), PACKS('$'), CHAT('~'), WAYPOINTS('^'), CONTAINERS('%')
}

enum class SearchIssue { QUOTE, FIELD, VALUE, CONFLICT, TOO_LONG, WORLD, UNAVAILABLE, INVALID_CAPTURE, FAILED }

data class Query(
    val raw: String, val route: Route, val text: String = "", val literal: Boolean = false,
    val filters: List<ItemFilter> = emptyList(), val issue: SearchIssue? = null, val detail: String = "",
    val proposals: List<Proposal> = emptyList(), val alias: Alias? = null
) {
    // Includes the slash and every following character, even trailing whitespace and unmatched quotes.
    val command get() = if (route == Route.COMMAND) raw.trimStart() else null

    companion object {
        private val fields = Field.entries.associateBy { it.name.lowercase() }

        fun parse(input: String, namespaces: Set<String> = setOf("minecraft")): Query {
            val raw = input.trimStart()
            val route = Route.entries.firstOrNull { it.prefix == raw.firstOrNull() } ?: Route.SEARCH
            fun problem(issue: SearchIssue, detail: String = "") = Query(input, route, issue = issue, detail = detail)
            if (input.length > 256) return problem(SearchIssue.TOO_LONG)
            if (route == Route.COMMAND) return Query(input, route)
            val body = if (route == Route.SEARCH) raw else raw.drop(1)
            val text = mutableListOf<String>()
            val filters = mutableListOf<ItemFilter>()
            var literal = false
            var i = 0
            while (i < body.length) {
                if (body[i].isWhitespace()) {
                    i++
                    continue
                }
                val start = i
                var quoted = false
                var hasQuote = false
                val part = buildString {
                    while (i < body.length && (quoted || !body[i].isWhitespace())) {
                        val ch = body[i++]
                        when {
                            ch == '"' -> {
                                quoted = !quoted
                                hasQuote = true
                            }
                            ch == '\\' && quoted && i < body.length && (body[i] == '"' || body[i] == '\\') ->
                                append(body[i++])
                            else -> append(ch)
                        }
                    }
                }
                if (quoted) return problem(SearchIssue.QUOTE)
                val colon = part.indexOf(':')
                val key = if (colon > 0 && body[start] != '"') normalize(part.substring(0, colon)) else ""
                val field = fields[key]
                if (field != null) {
                    val value = normalize(part.substring(colon + 1))
                    val filter = ItemFilter.parse(field, value) ?: return problem(SearchIssue.VALUE, key)
                    filters.add(filter)
                } else {
                    if (key.isNotEmpty() && key !in namespaces) return problem(SearchIssue.FIELD, key.take(24))
                    if (hasQuote) literal = true
                    if (part.isNotEmpty()) text.add(part)
                }
                if (filters.size > 12 || text.size > 24) return problem(SearchIssue.TOO_LONG)
            }
            conflict(filters)?.let { return problem(SearchIssue.CONFLICT, it.name.lowercase()) }
            val normalized = normalize(text.joinToString(" "))
            if (normalized.length > 256) return problem(SearchIssue.TOO_LONG)
            if (literal && normalized.isEmpty()) return problem(SearchIssue.VALUE)
            return Query(input, route, normalized, literal, filters)
        }
    }
}
