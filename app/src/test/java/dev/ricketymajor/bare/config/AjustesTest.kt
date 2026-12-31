package dev.ricketymajor.bare.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AjustesTest {
    private val base = Rules(
        version = 2,
        general = General(defaultMode = Mode.HIDDEN),
        home = Home(pinned = listOf("wa", "gm"), shortcuts = listOf(Shortcut("teléfono", Shortcut.DIAL))),
        apps = mapOf(
            "wa" to AppRule(Mode.WITH_REASON, alias = listOf("wsp")),
            "gm" to AppRule(Mode.FREE, alias = listOf("correo"), name = "gmail"),
        ),
    )

    @Test
    fun emptyAjustesIsTheBase() = assertEquals(base, effective(base, Ajustes()))

    @Test
    fun modesMergeAppByAppAndKeepAliases() {
        val r = effective(base, Ajustes(modes = mapOf("wa" to Mode.FREE, "new.app" to Mode.BLOCKED)))
        assertEquals(Mode.FREE, r.modeOf("wa"))
        assertEquals(listOf("wsp"), r.aliasesOf("wa"))
        assertEquals(Mode.BLOCKED, r.modeOf("new.app"))
        assertEquals(Mode.FREE, r.modeOf("gm"))
        assertEquals("gmail", r.apps["gm"]?.name)
        assertEquals(Mode.HIDDEN, r.modeOf("other.app"))
    }

    @Test
    fun listsReplaceAndWaitsOverride() {
        val r = effective(base, Ajustes(pinned = listOf("gm"), shortcuts = emptyList(), motiveWaitS = 8, relaxWaitMin = 30))
        assertEquals(listOf("gm"), r.home.pinned)
        assertEquals(emptyList<Shortcut>(), r.home.shortcuts)
        assertEquals(8, r.motive.waitSeconds)
        assertEquals(30, r.general.relaxWaitMin)
    }

    @Test
    fun jsonRoundTrip() {
        val a = Ajustes(modes = mapOf("wa" to Mode.FREE), igProfiles = listOf("x"), pending = Pending(Ajustes(motiveWaitS = 3), 1L, 2L))
        val text = AjustesJson.encode(a)
        assertEquals(a, AjustesJson.parse(text))
        assertTrue(text, "\"libre\"" in text)
        assertTrue(text, "espera_relajar_min" !in text) // nulls are not written
    }

    @Test
    fun parsesTheDocumentedShape() {
        val a = AjustesJson.parse(
            """{ "version": 1, "modos": { "com.whatsapp": "libre" }, "espera_motivo_s": 5,
                 "fijas": ["com.whatsapp"], "atajos": [{ "etiqueta": "teléfono", "abrir": "marcar" }], "otra": 1 }""",
        )
        assertEquals(Mode.FREE, a.modes["com.whatsapp"])
        assertEquals(5, a.motiveWaitS)
        assertEquals(listOf(Shortcut("teléfono", "marcar")), a.shortcuts)
        assertNull(a.relaxWaitMin)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidModeFails() {
        AjustesJson.parse("""{ "modos": { "x": "suelta" } }""")
    }

    @Test
    fun modeLabels() = assertEquals(
        listOf("libre", "oculta", "con-motivo", "micro-app", "bloqueada"),
        listOf(Mode.FREE, Mode.HIDDEN, Mode.WITH_REASON, Mode.MICRO_APP, Mode.BLOCKED).map { it.label },
    )
    @Test
    fun importedValuesAreValidated() {
        assertNull(problems(Ajustes(motiveWaitS = 5, relaxWaitMin = 10, igProfiles = listOf("ana"))))
        assertEquals("espera_motivo_s fuera de 1–60", problems(Ajustes(motiveWaitS = 0)))
        assertEquals("espera_relajar_min fuera de 1–120", problems(Ajustes(relaxWaitMin = 500)))
        assertEquals("perfil inválido", problems(Ajustes(igProfiles = listOf("con espacio"))))
        assertEquals("micro-app llega en f4", problems(Ajustes(modes = mapOf("com.instagram.android" to Mode.MICRO_APP))))
    }
}
