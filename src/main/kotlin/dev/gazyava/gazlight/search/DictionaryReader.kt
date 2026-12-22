package dev.gazyava.gazlight.search

import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken

private val phrase = Regex("""[\p{L}\p{N}]+(?: [\p{L}\p{N}]+)*""")
private val itemId = Regex("""[a-z0-9_.-]+:[a-z0-9_.-]+(?:/[a-z0-9_.-]+)*""")

private fun String.asPhrase(): String {
    val value = normalize(this)
    require(value.length in 2..64 && phrase.matches(value)) { "Invalid phrase or reserved prefix" }
    return value
}

// Fixed depth and known types. Reject duplicates before converting objects to maps.
private fun JsonReader.record(required: Set<String>? = null, field: (String) -> Unit) {
    val seen = mutableSetOf<String>()
    beginObject()
    while (hasNext()) {
        val key = nextName()
        require(seen.size < 128 && seen.add(key) && (required == null || key in required)) { "Invalid dictionary field" }
        field(key)
    }
    endObject()
    require(required == null || seen == required) { "Incomplete dictionary" }
}

private fun JsonReader.string(): String {
    require(peek() == JsonToken.STRING)
    return nextString()
}

private fun JsonReader.phrases(max: Int = 24): List<String> {
    val values = linkedSetOf<String>()
    beginArray()
    while (hasNext()) require(values.size < max && values.add(string().asPhrase()))
    endArray()
    require(values.isNotEmpty())
    return values.toList()
}

private fun JsonReader.alias(): Alias {
    var action: AliasAction? = null
    var item: String? = null
    record(setOf("action", "args")) { key ->
        if (key == "action") {
            val name = string()
            action = AliasAction.entries.singleOrNull { it.key == name }
            require(action != null) { "Unknown action" }
        } else {
            record(setOf("item")) {
                val id = string()
                require(id.length <= 160 && itemId.matches(id) && ".." !in id)
                item = id
            }
        }
    }
    return Alias(requireNotNull(action), requireNotNull(item))
}

internal fun readDictionary(source: String): IntentDictionary {
    require(source.length <= 65_536) { "Oversized dictionary" }
    val synonyms = mutableMapOf<String, List<String>>()
    val categories = mutableMapOf<String, ItemIntent>()
    val templates = mutableMapOf<String, MutableList<Template>>()
    val aliases = mutableMapOf<String, Alias>()
    JsonReader(source.reader()).use {
        with(it) {
            strictness = Strictness.STRICT
            record(setOf("schemaVersion", "synonyms", "categories", "templates", "aliases")) { group ->
                when (group) {
                    "schemaVersion" -> require(peek() == JsonToken.NUMBER && nextString() == "1")
                    "synonyms" -> record { require(synonyms.put(it.asPhrase(), phrases(5)) == null) }
                    "categories" -> record { name ->
                        val category = ItemIntent.entries.single { it.name.lowercase() == name }
                        for (text in phrases()) require(categories.put(text, category) == null)
                    }
                    "templates" -> record { name ->
                        val template = Template.entries.single { it.name.lowercase() == name }
                        for (text in phrases()) {
                            val choices = templates.getOrPut(text) { mutableListOf() }
                            require(choices.size < 4)
                            choices.add(template)
                        }
                    }
                    "aliases" -> record { require(aliases.put(it.asPhrase(), alias()) == null) }
                }
            }
            require(peek() == JsonToken.END_DOCUMENT)
        }
    }
    val reserved = synonyms.keys + categories.keys + templates.keys
    require(aliases.keys.none { it in reserved || templates.keys.any { prefix -> it.startsWith("$prefix ") } })
    require(synonyms.values.flatten().none { it in aliases || it in synonyms }) { "Chained expansion" }
    return IntentDictionary(synonyms, categories, templates, aliases)
}
