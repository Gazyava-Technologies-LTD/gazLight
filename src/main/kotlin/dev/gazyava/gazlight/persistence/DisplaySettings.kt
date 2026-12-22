package dev.gazyava.gazlight.persistence

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.gazyava.gazlight.ui.Preferences
import dev.gazyava.gazlight.ui.Theme
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Only display preferences cross sessions. Never serialize the runtime favorites or a query. */
class DisplaySettings(private val file: Path) {
    private var original = JsonObject()
    private var writable = false

    fun load(): Preferences {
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
