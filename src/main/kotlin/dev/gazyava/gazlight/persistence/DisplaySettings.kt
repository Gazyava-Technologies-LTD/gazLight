package dev.gazyava.gazlight.persistence

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.gazyava.gazlight.search.Weights
import dev.gazyava.gazlight.ui.Preferences
import dev.gazyava.gazlight.ui.Theme
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Only explicit preferences cross sessions. Never serialize usage, favorites or a query. */
class DisplaySettings(private val file: Path) {
    private var original = JsonObject()
    private var writable = false

    fun load(): Preferences {
        writable = false
        if (Files.exists(file)) {
            require(Files.size(file) <= 8192) { "Oversized settings" }
            original = JsonParser.parseString(Files.readString(file)).asJsonObject
        }
        val settings = Preferences()
        fun flag(name: String, default: Boolean): Boolean {
            val value = original.get(name) ?: return default
            require(value.asJsonPrimitive.isBoolean)
            return value.asBoolean
        }
        original.get("theme")?.let { settings.theme = Theme.valueOf(it.asString) }
        original.get("durationMs")?.let {
            require(it.asJsonPrimitive.isNumber)
            settings.durationMs = it.asBigDecimal.intValueExact().also { ms -> require(ms in 90..150) }
        }
        settings.reduced = flag("reducedMotion", false)
        settings.pause = flag("pauseSingleplayer", true)
        settings.developer = flag("developerMode", false)
        settings.personalization = flag("personalization", true)
        original.get("weights")?.asJsonObject?.let { weights ->
            fun value(name: String): Double {
                val value = requireNotNull(weights.get(name))
                require(value.asJsonPrimitive.isNumber)
                return value.asDouble
            }
            settings.weights = Weights(value("lexical"), value("context"), value("availability"),
                value("frequency"), value("recency"))
        }
        writable = true
        return settings
    }

    fun save(settings: Preferences) {
        if (!writable) return
        val data = original.deepCopy().apply {
            addProperty("theme", settings.theme.name)
            addProperty("reducedMotion", settings.reduced)
            addProperty("pauseSingleplayer", settings.pause)
            addProperty("durationMs", settings.durationMs)
            addProperty("personalization", settings.personalization)
            addProperty("developerMode", settings.developer)
            val weights = getAsJsonObject("weights") ?: JsonObject()
            with(settings.weights) {
                weights.addProperty("lexical", lexical)
                weights.addProperty("context", context)
                weights.addProperty("availability", availability)
                weights.addProperty("frequency", frequency)
                weights.addProperty("recency", recency)
            }
            add("weights", weights)
        }
        if (data == original) return
        Files.createDirectories(file.parent)
        val temp = Files.createTempFile(file.parent, "gazlight-", ".tmp")
        try {
            Files.writeString(temp, data.toString())
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            original = data
        } finally {
            Files.deleteIfExists(temp)
        }
    }
}
