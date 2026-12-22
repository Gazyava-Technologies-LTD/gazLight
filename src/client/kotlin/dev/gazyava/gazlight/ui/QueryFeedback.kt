package dev.gazyava.gazlight.ui

import dev.gazyava.gazlight.search.Field
import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.Proposal
import dev.gazyava.gazlight.search.Query
import dev.gazyava.gazlight.search.SearchIssue

internal val weightLabels = listOf("score.lexical", "score.context", "score.availability", "score.frequency", "score.recency")

internal fun Query.feedback(): List<String> {
    val problem = issue
    if (problem != null) return buildList {
        add(label("issue." + problem.name.lowercase()))
        if (issue == SearchIssue.UNAVAILABLE) (alias?.item ?: route.prefix?.toString())?.let(::add)
        if (detail.isNotEmpty()) add(if (issue == SearchIssue.INVALID_CAPTURE) label("syntax.$detail") else detail)
        add(label("help.hint"))
    }
    return listOf(label("help"), label("help.items"), label("help.actions"), label("help.filters"),
        label("help.diagnostics"), label("help.aliases"), label("help.intent"))
}

internal fun Proposal.description(): String {
    val args = when (this) {
        is Proposal.Percent -> "$value%"
        is Proposal.Storage -> text
        is Proposal.Coordinates -> listOfNotNull(x, y, z).joinToString("  ") { it.toPlainString() }
        is Proposal.Stacks -> "$count / $size"
        else -> ""
    }
    return (label("proposal.$key") + "   " + args).trimEnd()
}

internal fun Proposal.unavailable(): String = label(when (this) {
    is Proposal.Storage, Proposal.Death -> "unavailable.memory"
    is Proposal.Percent, Proposal.Performance -> "unavailable.settings"
    else -> "unavailable.tools"
})

internal fun ItemHit.filterLines(query: Query?): List<Pair<String, String>> =
    query?.filters.orEmpty().mapNotNull { rule ->
        when (val field = rule.field) {
            Field.MOD -> label("namespace") to id.substringBefore(':')
            Field.TAG -> label("tag") to rule.value
            Field.TYPE -> label("type") to rule.value
            Field.RARITY -> label("rarity") to rule.value
            Field.ENCHANTABLE -> label("enchantable") to label(if (rule.value == "true") "on" else "off")
            else -> field.number(facts)?.let { number ->
                val key = if (field == Field.DURABILITY) "baseDurability" else field.name.lowercase()
                label(key) to number.toString().removeSuffix(".0")
            }
        }
    }
