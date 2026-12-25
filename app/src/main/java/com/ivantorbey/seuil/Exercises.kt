package com.ivantorbey.seuil

import java.text.Normalizer
import kotlin.random.Random

/** [defaultSeconds] vaut 0 pour les exercices sans durée. */
enum class ExerciseType(val title: String, val enabledByDefault: Boolean = true, val defaultSeconds: Int = 0) {
    CALCULATION("Calcul mental"),
    SEQUENCE("Suite logique"),
    MEMORY("Mémoire", defaultSeconds = 5),
    ANAGRAM("Anagramme"),
    TRUE_FALSE("Vrai ou faux ?"),
    GROUNDING("Ancrage sensoriel", defaultSeconds = 20),
    BREATHING("Respiration", enabledByDefault = false, defaultSeconds = 30),
    LOOK_FAR("Regard au loin", enabledByDefault = false, defaultSeconds = 20),
    STRETCHING("Étirement", enabledByDefault = false, defaultSeconds = 30),
    SQUATS("Squats", enabledByDefault = false, defaultSeconds = 30),
}

enum class Check { RIGHT, WRONG, OTHER_WORD }

sealed interface Exercise {
    val type: ExerciseType

    /** Identifie l'exercice, pour ne pas le reposer deux fois de suite. */
    val key: String
}

data class NumberExercise(override val type: ExerciseType, val prompt: String, val answer: Int) : Exercise {
    override val key get() = prompt
    fun check(input: String) = if (input.trim().toIntOrNull() == answer) Check.RIGHT else Check.WRONG
}

data class MemoryExercise(val digits: String, val seconds: Int = 5) : Exercise {
    override val type get() = ExerciseType.MEMORY
    override val key get() = digits
    fun check(input: String) = if (input.filterNot { it.isWhitespace() } == digits) Check.RIGHT else Check.WRONG
}

data class AnagramExercise(val letters: String, val word: String) : Exercise {
    override val type get() = ExerciseType.ANAGRAM
    override val key get() = word

    fun check(input: String): Check {
        val given = plainLetters(input)
        return when {
            given == plainLetters(word) -> Check.RIGHT
            // Peut-être un autre mot valable : on laisse chercher au lieu de compter une erreur.
            given.toList().sorted() == plainLetters(word).toList().sorted() -> Check.OTHER_WORD
            else -> Check.WRONG
        }
    }
}

data class TrueFalseExercise(val fact: Fact) : Exercise {
    override val type get() = ExerciseType.TRUE_FALSE
    override val key get() = fact.statement
    fun check(answer: Boolean) = if (answer == fact.isTrue) Check.RIGHT else Check.WRONG
}

/** Exercice sans bonne réponse : il suffit d'aller au bout du minuteur. */
data class TimedExercise(override val type: ExerciseType, val instruction: String, val seconds: Int) : Exercise {
    override val key get() = type.name
}

/** Majuscules sans accents ni autres signes. */
fun plainLetters(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).filter { it.isLetter() }.uppercase()

class ExerciseFactory(
    private val content: Content,
    private val random: Random = Random.Default,
    private val seconds: (ExerciseType) -> Int = { it.defaultSeconds },
) {

    /** [level] de 1 à 3. Le type change à chaque fois si plusieurs sont actifs. */
    fun next(level: Int, enabled: Set<ExerciseType>, lastType: ExerciseType?, lastKey: String?): Exercise {
        val pool = enabled.ifEmpty { setOf(ExerciseType.CALCULATION) }
        val type = (pool - setOfNotNull(lastType)).ifEmpty { pool }.random(random)
        var exercise = create(type, level)
        repeat(20) {
            if (exercise.key != lastKey) return exercise
            exercise = create(type, level)
        }
        return exercise
    }

    private fun create(type: ExerciseType, level: Int): Exercise = when (type) {
        ExerciseType.CALCULATION -> calculation(level)
        ExerciseType.SEQUENCE -> sequence(level)
        ExerciseType.MEMORY -> MemoryExercise(List(4 + level) { random.nextInt(10) }.joinToString(""), seconds(type))
        ExerciseType.ANAGRAM -> anagram(level)
        ExerciseType.TRUE_FALSE ->
            TrueFalseExercise(content.facts.filter { it.level == level }.ifEmpty { content.facts }.random(random))
        ExerciseType.GROUNDING -> TimedExercise(
            type, "Nomme, à voix haute ou dans ta tête :\n5 choses que tu vois,\n4 que tu entends,\n3 que tu sens.", seconds(type),
        )
        ExerciseType.BREATHING -> TimedExercise(type, "Fais 5 respirations lentes, par le ventre.", seconds(type))
        ExerciseType.LOOK_FAR -> TimedExercise(type, "Regarde le point le plus éloigné possible.", seconds(type))
        ExerciseType.STRETCHING -> TimedExercise(type, "Étire doucement la nuque et les épaules.", seconds(type))
        ExerciseType.SQUATS -> TimedExercise(type, "Fais 10 squats.", seconds(type))
    }

    private fun between(from: Int, to: Int) = random.nextInt(from, to + 1)

    private fun calculation(level: Int): NumberExercise {
        fun make(prompt: String, answer: Int) = NumberExercise(ExerciseType.CALCULATION, prompt, answer)
        fun plus(a: Int, b: Int) = make("$a + $b", a + b)
        fun minus(a: Int, b: Int) = make("$a − $b", a - b)
        fun times(a: Int, b: Int) = make("$a × $b", a * b)
        return when (level) {
            1 -> when (random.nextInt(3)) {
                0 -> plus(between(11, 49), between(11, 49))
                1 -> minus(between(50, 99), between(11, 49))
                else -> times(between(3, 9), between(3, 9))
            }
            2 -> when (random.nextInt(3)) {
                0 -> plus(between(45, 199), between(45, 99))
                1 -> minus(between(110, 199), between(25, 99))
                else -> times(between(12, 19), between(3, 9))
            }
            else -> when (random.nextInt(3)) {
                0 -> plus(between(250, 899), between(150, 899))
                1 -> minus(between(500, 999), between(150, 499))
                else -> times(between(13, 29), between(12, 19))
            }
        }
    }

    private fun sequence(level: Int): NumberExercise {
        val terms: List<Int> = when (level) {
            1 -> when (random.nextInt(2)) {
                0 -> between(2, 9).let { step -> between(1, 20).let { s -> List(5) { s + it * step } } }
                else -> between(3, 9).let { step -> between(60, 90).let { s -> List(5) { s - it * step } } }
            }
            2 -> when (random.nextInt(3)) {
                0 -> between(2, 3).let { ratio -> generateSequence(between(2, 6)) { it * ratio }.take(5).toList() }
                1 -> generateSequence(between(2, 6)) { it * 2 + 1 }.take(5).toList()
                // Écarts qui augmentent de 1 : +2, +3, +4…
                else -> between(1, 9).let { s -> between(1, 3).let { d -> steps(s) { d + it } } }
            }
            else -> when (random.nextInt(3)) {
                0 -> between(2, 7).let { s -> List(5) { (s + it) * (s + it) } }
                1 -> (between(1, 5) to between(3, 9)).let { first ->
                    generateSequence(first) { (a, b) -> b to a + b }.map { it.first }.take(6).toList()
                }
                else -> between(1, 6).let { s -> between(2, 5).let { d -> steps(s) { d * (it + 1) } } }
            }
        }
        return NumberExercise(ExerciseType.SEQUENCE, terms.dropLast(1).joinToString(", ") + ", ?", terms.last())
    }

    private fun steps(start: Int, gap: (Int) -> Int): List<Int> =
        (0 until 4).runningFold(start) { value, index -> value + gap(index) }

    private fun anagram(level: Int): AnagramExercise {
        val word = content.words.filter { plainLetters(it).length == 5 + level }.ifEmpty { content.words }.random(random)
        val plain = plainLetters(word)
        var letters = plain
        for (attempt in 0 until 20) {
            letters = plain.toList().shuffled(random).joinToString("")
            if (letters != plain) break
        }
        return AnagramExercise(letters, word)
    }
}
