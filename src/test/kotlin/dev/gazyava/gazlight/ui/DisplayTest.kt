package dev.gazyava.gazlight.ui

import dev.gazyava.gazlight.persistence.DisplaySettings
import dev.gazyava.gazlight.search.Weights
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class DisplayTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun interruptedAndReducedMotion() {
        val motion = Motion(0f)
        assertEquals(0f, motion.sample(40f, 100, 120), 0f)
        assertEquals(20f, motion.sample(0f, 160, 120), 0f)
        assertEquals(10f, motion.sample(0f, 220, 120), 0f)
        assertEquals(40f, motion.sample(40f, 230, 0), 0f)
        assertEquals(40f, motion.sample(40f, 240, 120), 0f)
    }

    @Test fun onlyExplicitPreferencesSurviveRestart() {
        val path = folder.root.toPath().resolve("gazlight.json")
        val store = DisplaySettings(path)
        val prefs = store.load()
        assertEquals(Theme.GLASS, prefs.theme)
        prefs.nextTheme()
        prefs.pause = false
        prefs.reduced = true
        prefs.favorites.add("example:private")
        prefs.history.record("example:private", 500L)
        prefs.developer = true
        prefs.weights = Weights(context = 0.3)
        store.save(prefs)
        val saved = DisplaySettings(path).load()
        assertEquals(Theme.CARBON, saved.theme)
        assertTrue(saved.reduced)
        assertFalse(saved.pause)
        assertTrue(saved.developer)
        assertEquals(prefs.weights, saved.weights)
        assertTrue(saved.history.snapshot().isEmpty())
        assertFalse(Files.readString(path).contains("private"))
        prefs.personalization = false
        assertTrue(prefs.history.snapshot().isEmpty())
        assertTrue(prefs.favorites.isNotEmpty())
        store.save(prefs)
        assertFalse(DisplaySettings(path).load().personalization)
        prefs.resetSession()
        assertTrue(prefs.favorites.isEmpty())
    }

    @Test fun invalidSettingsAreNotOverwritten() {
        val path = folder.newFile().toPath()
        for (invalid in listOf("{", """{"durationMs":151}""", """{"theme":"missing"}""", """{"reducedMotion":1}""",
            """{"weights":{"lexical":0.2}}""", """{"personalization":"true"}""",
            """{"weights":{"lexical":0,"context":0,"availability":0,"frequency":0,"recency":0}}""")) {
            Files.writeString(path, invalid)
            val store = DisplaySettings(path)
            assertThrows(RuntimeException::class.java) { store.load() }
            store.save(Preferences())
            assertEquals(invalid, Files.readString(path))
        }
    }
}
