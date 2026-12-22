package dev.gazyava.gazlight.ui

import dev.gazyava.gazlight.search.ActivationHistory
import dev.gazyava.gazlight.search.Weights

enum class Theme(val title: String, val top: Int, val bottom: Int, val accent: Int, val slot: Int) {
    GLASS("BlockGlass", 0xf137212a.toInt(), 0xf1171825.toInt(), 0xff89e9da.toInt(), 0xff493d49.toInt()),
    CARBON("Carbon", 0xff20242c.toInt(), 0xff17191e.toInt(), 0xff95c7ff.toInt(), 0xff343b48.toInt()),
    NATIVE("Native", 0xff363636.toInt(), 0xff191919.toInt(), 0xffffff55.toInt(), 0xff595959.toInt()),
    FROST("Frost", 0xe6273954.toInt(), 0xec10253c.toInt(), 0xffb5efff.toInt(), 0xff415d77.toInt())
}

class Preferences {
    var theme = Theme.GLASS
    var reduced = false
    var durationMs = 120
    val duration get() = if (reduced) 0 else durationMs
    var pause = true
    var developer = false
    var weights = Weights()
    var personalization = true
        set(value) {
            field = value
            if (!value) history.clear()
        }
    val favorites = mutableSetOf<String>()
    val history = ActivationHistory()

    fun resetSession() {
        favorites.clear()
        history.clear()
    }

    fun nextTheme() {
        theme = Theme.entries[(theme.ordinal + 1) % Theme.entries.size]
    }
}
