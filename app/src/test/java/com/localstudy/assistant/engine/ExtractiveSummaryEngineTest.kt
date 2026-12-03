package com.localstudy.assistant.engine

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExtractiveSummaryEngineTest {

    private val engine = ExtractiveSummaryEngine()

    @Test
    fun `resume un texto largo y conserva ideas principales`() {
        val text = """
            La fotosíntesis es el proceso por el cual las plantas transforman la energía
            luminosa en energía química. Ocurre en los cloroplastos y utiliza dióxido de
            carbono y agua. La clorofila es el pigmento que capta la luz. El oxígeno se
            libera como subproducto. Es importante repasar la diferencia entre fase
            luminosa y ciclo de Calvin para la reunión.
        """.trimIndent()

        val summary = engine.summarize(text)

        assertTrue(summary.text.isNotBlank())
        assertTrue(summary.text.contains("fotosíntesis", ignoreCase = true))
        assertTrue(summary.tasks.isNotEmpty())
    }

    @Test
    fun `texto vacio no genera un resumen falso`() {
        val summary = engine.summarize("   ")

        assertFalse(summary.text.isNotBlank())
        assertTrue(summary.keyIdeas.isEmpty())
    }
}
