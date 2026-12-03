package com.localstudy.assistant.engine

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ln

data class MeetingSummary(
    val text: String,
    val keyIdeas: List<String>,
    val tasks: List<String>,
)

interface SummaryEngine {
    fun summarize(text: String, maxSentences: Int = 6): MeetingSummary
}

/**
 * Resumen extractivo 100% local: puntúa las frases por frecuencia de términos,
 * posición y longitud, sin depender de un modelo generativo.
 */
@Singleton
class ExtractiveSummaryEngine @Inject constructor() : SummaryEngine {

    override fun summarize(text: String, maxSentences: Int): MeetingSummary {
        val clean = normalize(text)
        val sentences = splitSentences(clean)
        if (sentences.isEmpty()) return MeetingSummary("", emptyList(), emptyList())

        val frequencies = termFrequencies(sentences)
        val scored = sentences.mapIndexed { index, sentence ->
            val terms = terms(sentence)
            val score = terms.sumOf { term -> frequencies[term] ?: 0.0 } /
                (terms.size.coerceAtLeast(1).toDouble())
            val positionBonus = when {
                index == 0 -> 0.35
                index == sentences.lastIndex -> 0.1
                else -> 0.0
            }
            val lengthBonus = when {
                terms.size < 4 -> -0.2
                terms.size > 45 -> -0.15
                else -> 0.0
            }
            ScoredSentence(index, sentence, score + positionBonus + lengthBonus)
        }

        val selected = scored
            .sortedByDescending { it.score }
            .take(maxSentences.coerceAtLeast(1))
            .sortedBy { it.index }
            .map { it.text }

        val keyIdeas = scored
            .sortedByDescending { it.score }
            .take(4)
            .map { it.text }
            .map { it.trim().trimEnd('.', ';', ':') }

        val tasks = sentences.filter { sentence ->
            TASK_MARKERS.any { marker -> sentence.contains(marker, ignoreCase = true) }
        }.take(3)

        val summary = buildString {
            selected.forEach { sentence ->
                if (isNotEmpty()) append(' ')
                append(sentence.trim())
            }
            if (tasks.isNotEmpty()) {
                appendLine()
                appendLine()
                appendLine("Acuerdos o puntos a revisar:")
                tasks.forEach { task ->
                    append("• ")
                    append(task.trim())
                    appendLine()
                }
            }
        }.trim()

        return MeetingSummary(
            text = summary.ifBlank { clean.take(600) },
            keyIdeas = keyIdeas,
            tasks = tasks,
        )
    }

    private fun normalize(text: String): String =
        text.replace('\u00a0', ' ')
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex(" *\\n *"), "\n")
            .trim()

    private fun splitSentences(text: String): List<String> =
        text.split(Regex("(?<=[.!?…])\\s+|\\n+"))
            .map { it.trim() }
            .filter { it.length >= 25 }
            .distinct()

    private fun termFrequencies(sentences: List<String>): Map<String, Double> {
        val counts = mutableMapOf<String, Int>()
        sentences.forEach { sentence ->
            terms(sentence).distinct().forEach { term ->
                counts[term] = (counts[term] ?: 0) + 1
            }
        }
        return counts.mapValues { (_, count) -> 1.0 + ln(count.toDouble()) }
    }

    private fun terms(text: String): List<String> =
        TOKEN_REGEX.findAll(text.lowercase())
            .map { it.value }
            .filter { it.length > 2 && it !in STOPWORDS }
            .toList()

    private data class ScoredSentence(
        val index: Int,
        val text: String,
        val score: Double,
    )

    private companion object {
        val TOKEN_REGEX = Regex("[a-záéíóúüñ]{3,}")
        val STOPWORDS = setOf(
            "que", "los", "las", "del", "para", "por", "con", "una", "uno", "unos", "unas",
            "como", "más", "pero", "sus", "este", "esta", "estos", "estas", "son", "fue",
            "han", "hay", "ser", "está", "están", "entre", "desde", "hasta", "sobre",
            "también", "puede", "pueden", "todo", "toda", "todos", "todas", "otra", "otro",
            "cada", "cuando", "donde", "porque", "muy", "sin", "nos", "les", "ese", "esa",
            "eso", "aquí", "allí", "así", "solo", "sólo", "además", "entonces", "mismo",
            "misma", "hace", "hacer", "tiene", "tienen", "será", "serán", "parte", "vez",
            "the", "and", "for", "with", "that", "this", "from", "are", "was", "were",
        )
        val TASK_MARKERS = listOf(
            "debes", "debe", "deberás", "hay que", "tarea", "importante", "recuerda",
            "revisa", "acuerdo", "pendiente", "en resumen", "conclusión", "conclusion",
            "ejemplo", "fórmula", "formula", "definición", "definicion",
        )
    }
}
