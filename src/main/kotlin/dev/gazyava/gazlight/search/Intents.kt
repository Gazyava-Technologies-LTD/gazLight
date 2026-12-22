package dev.gazyava.gazlight.search

import java.math.BigDecimal

enum class ItemIntent {
    FOOD, LIGHT, FLIGHT, REPAIRS, BREATHING, PERFORMANCE;

    fun accepts(item: ItemHit): Boolean = when (this) {
        FOOD -> item.facts?.food != null
        LIGHT -> (item.facts?.light ?: 0) > 0
        FLIGHT -> item.id == "minecraft:elytra" || item.id == "minecraft:firework_rocket"
        REPAIRS -> when (item.id) {
            "minecraft:anvil", "minecraft:chipped_anvil", "minecraft:damaged_anvil", "minecraft:grindstone" -> true
            else -> false
        }
        BREATHING -> item.id == "minecraft:turtle_helmet" || item.id == "minecraft:conduit"
        PERFORMANCE -> false
    }
}

enum class AliasAction(val key: String) { PREVIEW("gazlight:preview"), ACTIONS("gazlight:actions") }
data class Alias(val action: AliasAction, val item: String)

// A proposal is data for the chooser. Search has no access to the settings, world or command dispatcher.
sealed interface Proposal {
    val key: String
    data class Percent(override val key: String, val value: Int) : Proposal
    data class Storage(val text: String) : Proposal { override val key = "storage" }
    data object Death : Proposal { override val key = "death" }
    data object Performance : Proposal { override val key = "performance" }
    data class Stacks(val count: Int, val size: Int) : Proposal { override val key = "stacks" }
    data class Coordinates(override val key: String, val x: BigDecimal, val y: BigDecimal?, val z: BigDecimal) : Proposal
}

private val coordinate = Regex("""[+-]?[0-9]{1,8}(?:\.[0-9]{1,6})?""")
private val itemText = Regex("""[\p{L}\p{N} _:/.-]{1,80}""")

internal enum class Template {
    BRIGHTNESS, VOLUME, STORAGE, DEATH, STACKS, NETHER, OVERWORLD;

    fun capture(input: String): Proposal? {
        val key = name.lowercase()
        return when (this) {
            BRIGHTNESS, VOLUME -> {
                val percent = input.removeSuffix("%").trimEnd().toIntOrNull() ?: return null
                if (percent in 0..100) Proposal.Percent(key, percent) else null
            }
            STORAGE -> if (input.isEmpty() || itemText.matches(input) && input.first().isLetterOrDigit()) {
                Proposal.Storage(input)
            } else null
            DEATH -> if (input.isEmpty()) Proposal.Death else null
            STACKS -> {
                val parts = input.split(' ')
                if (parts.size !in 1..2) return null
                val count = parts.first().toIntOrNull() ?: return null
                val size = if (parts.size == 2) parts.last().toIntOrNull() ?: return null else 64
                if (count > 0 && size in 1..99) Proposal.Stacks(count, size) else null
            }
            NETHER, OVERWORLD -> {
                val parts = input.split(' ')
                if (parts.size !in 2..3 || parts.any { !coordinate.matches(it) }) return null
                val values = parts.map { it.toBigDecimal() }
                if (values.any { it.abs() > BigDecimal.valueOf(30_000_000L) }) return null
                Proposal.Coordinates(key, values.first(), if (values.size == 3) values[1] else null, values.last())
            }
        }
    }
}

class IntentDictionary internal constructor(
    private val synonyms: Map<String, List<String>>,
    private val categories: Map<String, ItemIntent>,
    private val templates: Map<String, List<Template>>,
    private val aliases: Map<String, Alias>
) {
    internal fun synonyms(query: Query) = if (query.literal) emptyList() else synonyms[query.text].orEmpty()
    internal fun category(query: Query) = if (query.literal) null else categories[query.text]

    internal fun resolve(query: Query, allowProposals: Boolean): Query {
        if (query.literal || query.route != Route.SEARCH || query.text.isEmpty()) return query
        aliases[query.text]?.let { return query.copy(alias = it) }
        if (!allowProposals || query.filters.isNotEmpty()) return query
        if (category(query) == ItemIntent.PERFORMANCE) return query.copy(proposals = listOf(Proposal.Performance))
        // Match a whole, longest phrase. Only the closed set of typed parsers above sees the remainder.
        var phrase = query.text
        while (phrase.isNotEmpty()) {
            val choices = templates[phrase]
            if (choices != null) {
                val args = query.text.substring(phrase.length).trimStart()
                val proposals = choices.mapNotNull { it.capture(args) }
                if (proposals.isEmpty()) return query.copy(issue = SearchIssue.INVALID_CAPTURE, detail = choices.first().name.lowercase())
                return query.copy(proposals = proposals)
            }
            phrase = phrase.substringBeforeLast(' ', "")
        }
        return query
    }

    companion object {
        val bundled: IntentDictionary by lazy {
            val bytes = requireNotNull(IntentDictionary::class.java.getResourceAsStream("/gazlight/search.json")).use {
                it.readNBytes(65_537)
            }
            require(bytes.size <= 65_536)
            parse(bytes.decodeToString(throwOnInvalidSequence = true))
        }

        fun parse(source: String): IntentDictionary = readDictionary(source)
    }
}
