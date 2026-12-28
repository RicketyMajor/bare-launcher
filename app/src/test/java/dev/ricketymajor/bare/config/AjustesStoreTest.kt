package dev.ricketymajor.bare.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AjustesStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val base = Rules(version = 2, apps = mapOf("wa" to AppRule(Mode.WITH_REASON), "gm" to AppRule(Mode.FREE)))
    private var clock = 0L
    private val min = 60_000L
    private fun file() = File(tmp.root, "ajustes.json")
    private fun store(f: File = file()) = AjustesStore(f, base) { clock }

    @Test
    fun missingFileIsTheBase() {
        val s = store()
        assertEquals(base, s.rules.value)
        assertNull(s.error)
    }

    @Test
    fun corruptFileKeepsTheBaseAndTheFile() {
        val f = file().apply { writeText("{ roto") }
        val s = store(f)
        assertEquals(base, s.rules.value)
        assertNotNull(s.error)
        assertEquals("{ roto", f.readText()) // only the next save replaces it
    }

    @Test
    fun hardeningPersistsAndReloads() {
        val s = store()
        assertFalse(s.change(Ajustes(modes = mapOf("gm" to Mode.BLOCKED))))
        assertEquals(Mode.BLOCKED, s.rules.value.modeOf("gm"))
        assertEquals(Mode.BLOCKED, store().rules.value.modeOf("gm"))
    }

    @Test
    fun relaxWaitsThenApplies() {
        val s = store()
        assertTrue(s.change(Ajustes(modes = mapOf("wa" to Mode.FREE))))
        assertEquals(Mode.WITH_REASON, s.rules.value.modeOf("wa"))
        assertFalse(s.apply())
        clock = 10 * min
        assertTrue(s.apply())
        assertEquals(Mode.FREE, s.rules.value.modeOf("wa"))
        assertNull(s.ajustes.value.pending)
    }

    @Test
    fun cancelAndExpire() {
        val s = store()
        s.change(Ajustes(modes = mapOf("wa" to Mode.FREE)))
        s.cancel()
        assertNull(s.ajustes.value.pending)
        s.change(Ajustes(modes = mapOf("wa" to Mode.FREE)))
        clock = 71 * min
        assertNull(store().ajustes.value.pending) // dropped on load
        s.expireNow()
        assertNull(s.ajustes.value.pending)
    }
}
