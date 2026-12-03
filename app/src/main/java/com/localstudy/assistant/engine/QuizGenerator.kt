package com.localstudy.assistant.engine

import com.localstudy.assistant.domain.model.QuizQuestion
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ln
import kotlin.random.Random

interface QuizGenerator {
    fun generate(text: String, count: Int = 5): List<QuizQuestion>
}

/**
 * Genera preguntas de completar frases a partir de los términos más relevantes
 * del documento. No necesita red ni modelo generativo.
 *
 * Todas las preguntas son estrictamente extractivas: la frase, la respuesta y
 * las opciones deben existir textualmente en el documento. Si no hay suficiente
 * contenido explícito, no se inventan preguntas.
 */
@Singleton
class ExtractiveQuizGenerator @Inject constructor() : QuizGenerator {

    override fun generate(text: String, count: Int): List<QuizQuestion> {
        if (count <= 0) return emptyList()
        val source = text.replace('\u00a0', ' ')
        val sentences = splitSentences(source)
        if (sentences.isEmpty()) return emptyList()

        val frequencies = termFrequencies(sentences)
        val rankedTerms = frequencies.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .filter { it.length >= 5 && it !in STOPWORDS }

        val scored = sentences.mapIndexed { index, sentence ->
            val terms = terms(sentence)
            val score = terms.sumOf { term -> frequencies[term] ?: 0.0 } /
                terms.size.coerceAtLeast(1)
            val position = if (index == 0) 0.2 else 0.0
            ScoredSentence(index, sentence, score + position)
        }

        val questions = mutableListOf<QuizQuestion>()
        val usedAnswers = mutableSetOf<String>()
        val random = Random(source.hashCode())

        for (sentence in scored.sortedByDescending { it.score }) {
            if (questions.size >= count) break
            val candidates = terms(sentence.text)
                .filter { term ->
                    term.length >= 5 &&
                        term !in STOPWORDS &&
                        term !in usedAnswers &&
                        term in rankedTerms &&
                        occurrences(sentence.text, term) == 1
                }
                .sortedByDescending { term -> frequencies[term] ?: 0.0 }
            val answer = candidates.firstOrNull() ?: continue

            val distractors = rankedTerms
                .asSequence()
                .filter { term ->
                    term != answer &&
                        term !in usedAnswers &&
                        !containsTerm(sentence.text, term) &&
                        kotlin.math.abs(term.length - answer.length) <= 4
                }
                .take(3)
                .toMutableList()
            if (distractors.size < 3) {
                rankedTerms.asSequence()
                    .filter { term ->
                        term != answer &&
                            term !in usedAnswers &&
                            !containsTerm(sentence.text, term) &&
                            term !in distractors
                    }
                    .take(3 - distractors.size)
                    .forEach { distractors.add(it) }
            }
            if (distractors.size < 3) continue

            val options = (listOf(answer) + distractors)
                .distinct()
                .shuffled(random)
            if (options.size < 4) continue

            val answerMatch = termRegex(answer).find(sentence.text) ?: continue
            val blanked = sentence.text.replaceRange(answerMatch.range, "_____")
            if (blanked == sentence.text) continue

            // Verificación explícita: nada que no esté en el documento puede
            // aparecer ni como respuesta ni como distractor.
            if (!options.all { option -> source.contains(option, ignoreCase = true) }) {
                continue
            }
            if (!source.contains(sentence.text, ignoreCase = true)) continue

            questions += QuizQuestion(
                question = "Completa la frase: $blanked",
                options = options,
                correctIndex = options.indexOf(answer),
                explanation = sentence.text,
            )
            usedAnswers += answer
        }

        return questions
    }

    private fun splitSentences(text: String): List<String> =
        text.split(Regex("(?<=[.!?…;:])\\s+|\\n+"))
            .map { it.trim() }
            .filter { it.length in 45..360 }
            .distinct()

    private fun occurrences(text: String, term: String): Int =
        termRegex(term).findAll(text).count()

    private fun containsTerm(text: String, term: String): Boolean =
        termRegex(term).containsMatchIn(text)

    private fun termRegex(term: String): Regex =
        Regex("\\b${Regex.escape(term)}\\b", RegexOption.IGNORE_CASE)

    private fun terms(text: String): List<String> =
        TOKEN_REGEX.findAll(text.lowercase())
            .map { it.value }
            .filter { it.length >= 4 && it !in STOPWORDS }
            .toList()

    private fun termFrequencies(sentences: List<String>): Map<String, Double> {
        val counts = mutableMapOf<String, Int>()
        sentences.forEach { sentence ->
            terms(sentence).distinct().forEach { term ->
                counts[term] = (counts[term] ?: 0) + 1
            }
        }
        return counts.mapValues { (_, value) -> 1.0 + ln(value.toDouble()) }
    }

    private data class ScoredSentence(
        val index: Int,
        val text: String,
        val score: Double,
    )

    private companion object {
        val TOKEN_REGEX = Regex("[a-záéíóúüñ]{4,}")
        val STOPWORDS = setOf(
            "para", "porque", "cuando", "donde", "desde", "hasta", "sobre", "entre",
            "también", "puede", "pueden", "tiene", "tienen", "hace", "hacer", "todo",
            "toda", "todos", "todas", "otro", "otra", "otros", "otras", "este", "esta",
            "estos", "estas", "esto", "estos", "mismo", "misma", "parte", "forma",
            "manera", "caso", "solo", "sólo", "muy", "más", "pero", "como", "cuál",
            "cual", "cuales", "qué", "que", "quien", "quienes", "sus", "del", "las",
            "los", "una", "uno", "unos", "unas", "con", "sin", "por", "para", "the",
            "and", "with", "that", "this", "from", "are", "was", "were", "have",
            "which", "their", "there", "about", "would", "could", "should",
        )
    }
}
