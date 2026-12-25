package com.ivantorbey.seuil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ExercisesTest {
    private val content = Content(
        questions = listOf("?"),
        words = listOf("jardin", "gâteau", "fromage", "escargot"),
        facts = (1..3).flatMap { l -> listOf(Fact(l, "a$l", true, ""), Fact(l, "b$l", false, "")) },
    )
    private val factory = ExerciseFactory(content, Random(1))
    private fun many(type: ExerciseType, level: Int) = List(500) { factory.next(level, setOf(type), null, null) }

    @Test fun `calculs justes et positifs`() {
        for (level in 1..3) many(ExerciseType.CALCULATION, level).forEach {
            it as NumberExercise
            val (a, op, b) = it.prompt.split(" ")
            val expected = when (op) { "+" -> a.toInt() + b.toInt(); "−" -> a.toInt() - b.toInt(); else -> a.toInt() * b.toInt() }
            assertEquals(it.prompt, expected, it.answer)
            assertTrue(it.prompt, it.answer > 0)
        }
    }

    @Test fun `suites positives, au moins quatre termes visibles`() {
        for (level in 1..3) many(ExerciseType.SEQUENCE, level).forEach {
            it as NumberExercise
            val shown = it.prompt.removeSuffix(", ?").split(", ").map(String::toInt)
            assertTrue(it.prompt, shown.size >= 4 && it.answer > 0)
            assertNotEquals(it.prompt, shown.last(), it.answer)
        }
    }

    @Test fun `memoire de 5, 6 ou 7 chiffres`() {
        for (level in 1..3) many(ExerciseType.MEMORY, level).forEach { assertEquals(4 + level, (it as MemoryExercise).digits.length) }
        assertEquals(Check.RIGHT, MemoryExercise("012345").check("012 345"))
        assertEquals(Check.WRONG, MemoryExercise("012345").check("12345"))
    }

    @Test fun `anagrammes melangees, longueur selon le niveau`() {
        for (level in 1..3) many(ExerciseType.ANAGRAM, level).forEach {
            it as AnagramExercise
            assertEquals(5 + level, it.letters.length)
            assertNotEquals(plainLetters(it.word), it.letters)
            assertEquals(plainLetters(it.word).toList().sorted(), it.letters.toList().sorted())
        }
    }

    @Test fun `anagramme acceptee sans accent, autre mot non penalise`() {
        val exercise = AnagramExercise("UAETAG", "gâteau")
        assertEquals(Check.RIGHT, exercise.check(" Gateau "))
        assertEquals(Check.RIGHT, exercise.check("gâteau"))
        assertEquals(Check.OTHER_WORD, exercise.check("tauaeg"))
        assertEquals(Check.WRONG, exercise.check("bateau"))
    }

    @Test fun `jamais deux fois de suite le meme type ni le meme exercice`() {
        val types = ExerciseType.entries.toSet()
        var last = factory.next(2, types, null, null)
        repeat(1000) {
            val next = factory.next(2, types, last.type, last.key)
            assertNotEquals(last.type, next.type)
            last = next
        }
        repeat(200) {
            val next = factory.next(2, setOf(ExerciseType.TRUE_FALSE), ExerciseType.TRUE_FALSE, last.key)
            assertNotEquals(last.key, next.key)
            last = next
        }
    }
}
