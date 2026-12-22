package dev.gazyava.gazlight.search

import kotlin.math.ceil
import kotlin.math.floor

/** Default stack properties of a bound registry holder, never a player's current tool. */
data class ItemFacts(
    val tags: Set<String> = emptySet(),
    val stack: Int? = null,
    val damage: Double? = null,
    val durability: Int? = null,
    val food: Int? = null,
    val rarity: String? = null,
    val enchantable: Boolean? = null,
    val light: Int? = null
)

enum class Field(val numeric: Boolean = false) {
    TYPE, MOD, TAG, STACK(true), DAMAGE(true), DURABILITY(true), FOOD(true), RARITY, ENCHANTABLE, LIGHT(true);

    fun number(facts: ItemFacts?): Double? = when (this) {
        STACK -> facts?.stack?.toDouble()
        DAMAGE -> facts?.damage
        DURABILITY -> facts?.durability?.toDouble()
        FOOD -> facts?.food?.toDouble()
        LIGHT -> facts?.light?.toDouble()
        else -> null
    }
}

private val toolTags = mapOf(
    "sword" to "minecraft:swords", "axe" to "minecraft:axes", "pickaxe" to "minecraft:pickaxes",
    "hoe" to "minecraft:hoes", "shovel" to "minecraft:shovels", "spear" to "minecraft:spears"
)
private val armorTags = setOf("minecraft:head_armor", "minecraft:chest_armor", "minecraft:leg_armor", "minecraft:foot_armor")
private val types = toolTags.keys + setOf("block", "item", "armor", "food")
private val numberSyntax = Regex("""(>=|<=|>|<|=)?([+-]?(?:[0-9]+(?:\.[0-9]+)?|\.[0-9]+))""")
private val tagSyntax = Regex("""[a-z0-9_.-]+:[a-z0-9_./-]+""")
private val namespaceSyntax = Regex("""[a-z0-9_.-]+""")

data class ItemFilter internal constructor(
    val field: Field, val value: String, val operator: String = "", val threshold: Double = 0.0
) {
    val needsWorld get() = field != Field.MOD && !(field == Field.TYPE && (value == "block" || value == "item"))

    fun accepts(item: ItemHit): Boolean {
        val facts = item.facts
        return when (field) {
            Field.MOD -> item.id.startsWith(value) && item.id.getOrNull(value.length) == ':'
            Field.TAG -> facts != null && value in facts.tags
            Field.RARITY -> facts?.rarity == value
            Field.ENCHANTABLE -> facts?.enchantable == (value == "true")
            Field.TYPE -> when (value) {
                "block" -> item.block
                "item" -> !item.block
                "food" -> facts?.food != null
                "armor" -> facts != null && armorTags.any { it in facts.tags }
                else -> facts != null && toolTags[value] in facts.tags
            }
            else -> {
                val actual = field.number(facts)?.takeIf { it.isFinite() } ?: return false
                when (operator) {
                    ">" -> actual > threshold
                    ">=" -> actual >= threshold
                    "<" -> actual < threshold
                    "<=" -> actual <= threshold
                    else -> actual == threshold
                }
            }
        }
    }

    companion object {
        internal fun parse(field: Field, value: String): ItemFilter? {
            if (value.isBlank()) return null
            if (field.numeric) {
                val match = numberSyntax.matchEntire(value) ?: return null
                val number = match.groupValues[2].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
                return ItemFilter(field, value, match.groupValues[1].ifEmpty { "=" }, number)
            }
            if (field == Field.TAG) {
                val tag = if (':' in value) value else "minecraft:$value"
                return if (tagSyntax.matches(tag)) ItemFilter(field, tag) else null
            }
            val valid = when (field) {
                Field.MOD -> namespaceSyntax.matches(value)
                Field.TYPE -> value in types
                Field.ENCHANTABLE -> value == "true" || value == "false"
                Field.RARITY -> namespaceSyntax.matches(value)
                else -> false
            }
            return if (valid) ItemFilter(field, value) else null
        }
    }
}

internal fun conflict(filters: List<ItemFilter>): Field? {
    if (filters.size < 2) return null
    for ((field, rules) in filters.groupBy { it.field }) {
        if (rules.size < 2 || field == Field.TAG) continue
        if (!field.numeric) {
            val values = rules.map { it.value }.toSet()
            // "type:item type:sword" is a valid intersection.
            if (field == Field.TYPE && !("block" in values && "item" in values)) continue
            if (values.size > 1) return field
            continue
        }
        var lower = Double.NEGATIVE_INFINITY
        var upper = Double.POSITIVE_INFINITY
        for (rule in rules) {
            val n = rule.threshold
            when (rule.operator) {
                ">" -> lower = maxOf(lower, Math.nextUp(n))
                ">=" -> lower = maxOf(lower, n)
                "<" -> upper = minOf(upper, Math.nextDown(n))
                "<=" -> upper = minOf(upper, n)
                else -> {
                    lower = maxOf(lower, n)
                    upper = minOf(upper, n)
                }
            }
        }
        if (lower > upper || field != Field.DAMAGE && ceil(lower) > floor(upper)) return field
    }
    return null
}
