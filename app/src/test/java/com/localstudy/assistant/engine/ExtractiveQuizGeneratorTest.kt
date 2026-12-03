package com.localstudy.assistant.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExtractiveQuizGeneratorTest {

    private val generator = ExtractiveQuizGenerator()

    @Test
    fun `genera preguntas con cuatro opciones y una respuesta valida`() {
        val text = """
            La mitocondria es el orgánulo encargado de producir energía en la célula.
            La respiración celular ocurre en la mitocondria y genera ATP.
            El núcleo contiene el material genético de la célula.
            Los ribosomas sintetizan proteínas a partir de aminoácidos.
        """.trimIndent()

        val questions = generator.generate(text, count = 3)

        assertTrue(questions.isNotEmpty())
        questions.forEach { question ->
            assertEquals(4, question.options.size)
            assertTrue(question.correctIndex in question.options.indices)
            assertTrue(question.question.contains("_____"))

            // La frase de origen y todas las opciones deben existir textualmente
            // en el documento: no se admiten distractores inventados.
            assertTrue(text.contains(question.explanation, ignoreCase = true))
            question.options.forEach { option ->
                assertTrue(text.contains(option, ignoreCase = true))
            }
        }
    }

    @Test
    fun `texto demasiado corto no inventa preguntas`() {
        val questions = generator.generate("Hola.", count = 5)

        assertTrue(questions.isEmpty())
    }
}
