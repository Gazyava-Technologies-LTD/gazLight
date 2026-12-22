package dev.gazyava.gazlight.ui

import dev.gazyava.gazlight.search.Field
import dev.gazyava.gazlight.search.ItemHit
import dev.gazyava.gazlight.search.Query
import dev.gazyava.gazlight.search.SearchIssue

internal fun Query.feedback(): List<String> {
    val problem = issue
    if (problem != null) return buildList {
        add(label("issue." + problem.name.lowercase()))
        if (issue == SearchIssue.UNAVAILABLE) add(route.prefix.toString())
        if (detail.isNotEmpty()) add(detail)
        add(label("help.hint"))
    }
    return listOf(label("help"), label("help.items"), label("help.actions"), label("help.filters"))
}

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
