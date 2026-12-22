package dev.gazyava.gazlight.ui

import dev.gazyava.gazlight.persistence.DisplaySettings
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

    @Test fun onlyDisplayChoicesSurviveRestart() {
        val path = folder.root.toPath().resolve("gazlight.json")
        val store = DisplaySettings(path)
        val prefs = store.load()
        assertEquals(Theme.GLASS, prefs.theme)
        prefs.nextTheme()
        prefs.pause = false
        prefs.reduced = true
        prefs.favorites.add("example:private")
        store.save(prefs)
        val saved = DisplaySettings(path).load()
        assertEquals(Theme.CARBON, saved.theme)
        assertTrue(saved.reduced)
        assertFalse(saved.pause)
        assertFalse(Files.readString(path).contains("private"))
    }

    @Test fun invalidSettingsAreNotOverwritten() {
        val path = folder.newFile().toPath()
        for (invalid in listOf("{", """{"durationMs":151}""", """{"theme":"missing"}""", """{"reducedMotion":1}""")) {
            Files.writeString(path, invalid)
            val store = DisplaySettings(path)
            assertThrows(RuntimeException::class.java) { store.load() }
            store.save(Preferences())
            assertEquals(invalid, Files.readString(path))
        }
    }
}
