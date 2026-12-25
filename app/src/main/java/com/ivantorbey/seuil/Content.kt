package com.ivantorbey.seuil

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File

data class Fact(val level: Int, val statement: String, val isTrue: Boolean, val explanation: String)

data class Content(val questions: List<String>, val words: List<String>, val facts: List<Fact>)

/** Fichier refusé ; le message est destiné à l'utilisateur. */
class InvalidContent(message: String) : Exception(message)

/**
 * Contenu de `contenu.json`. Les rubriques modifiées sur le téléphone remplacent celles de l'app, les autres
 * continuent de suivre les mises à jour.
 */
object ContentStore {
    private const val FILE = "contenu.json"
    private const val QUESTIONS = "questions"
    private const val WORDS = "mots"
    private const val FACTS = "vrai_faux"

    fun load(context: Context): Content {
        val merged = original(context)
        runCatching { edited(context)?.also { parse(merge(original(context), it)) } }
            .onSuccess { if (it != null) merge(merged, it) }
            .onFailure { Journal.add(context, "contenu.json modifié illisible, version d'origine utilisée") }
        return parse(merged)
    }

    fun saveQuestions(context: Context, questions: List<String>) {
        val json = runCatching { edited(context) }.getOrNull() ?: JSONObject()
        write(context, json.put(QUESTIONS, JSONArray(questions)))
    }

    fun restoreAll(context: Context) {
        file(context).delete()
    }

    fun export(context: Context): String = merge(original(context), runCatching { edited(context) }.getOrNull()).toString(2)

    /** Remplace les rubriques présentes dans [text]. Ne change rien si le fichier est invalide. */
    fun import(context: Context, text: String): Content {
        val json = try {
            JSONObject(text.removePrefix("\uFEFF"))
        } catch (e: JSONException) {
            throw InvalidContent("Ce n'est pas un fichier JSON valide : ${e.message}")
        }
        if (listOf(QUESTIONS, WORDS, FACTS).none(json::has)) {
            throw InvalidContent("Le fichier ne contient ni « $QUESTIONS », ni « $WORDS », ni « $FACTS ».")
        }
        val previous = runCatching { edited(context) }.getOrNull()
        val content = parse(merge(merge(original(context), previous), json))
        write(context, merge(previous ?: JSONObject(), json))
        return content
    }

    private fun file(context: Context) = File(context.filesDir, FILE)

    private fun original(context: Context) =
        JSONObject(context.assets.open(FILE).bufferedReader().use { it.readText() })

    private fun edited(context: Context): JSONObject? =
        file(context).takeIf { it.exists() }?.let { JSONObject(it.readText()) }

    private fun write(context: Context, json: JSONObject) {
        // Écrit à côté puis renomme : jamais de fichier à moitié écrit.
        val temporary = File(context.filesDir, "$FILE.tmp")
        temporary.writeText(json.toString(2))
        temporary.renameTo(file(context))
    }

    private fun merge(base: JSONObject, over: JSONObject?): JSONObject {
        for (key in listOf(QUESTIONS, WORDS, FACTS)) if (over?.has(key) == true) base.put(key, over.get(key))
        return base
    }

    internal fun parse(json: JSONObject): Content = try {
        Content(
            questions = json.getJSONArray(QUESTIONS).let { a -> List(a.length()) { a.getString(it).trim() } },
            words = json.getJSONArray(WORDS).let { a -> List(a.length()) { a.getString(it).trim() } },
            facts = json.getJSONArray(FACTS).let { a ->
                List(a.length()) {
                    val f = a.getJSONObject(it)
                    Fact(f.getInt("niveau"), f.getString("enonce").trim(), f.getBoolean("vrai"), f.getString("explication").trim())
                }
            },
        ).also(::check)
    } catch (e: JSONException) {
        throw InvalidContent("Une entrée est mal formée : ${e.message}")
    }

    fun check(content: Content) {
        fun refuse(message: String): Nothing = throw InvalidContent(message)
        if (content.questions.isEmpty()) refuse("Il faut au moins une question.")
        if (content.questions.any { it.isBlank() }) refuse("Une question est vide.")
        if (content.words.isEmpty()) refuse("Il faut au moins un mot.")
        content.words.find { word -> plainLetters(word).length !in 6..8 || word.any { !it.isLetter() } }
            ?.let { refuse("« $it » doit être un seul mot de 6 à 8 lettres.") }
        content.words.find { plainLetters(it).toSet().size < 2 }?.let { refuse("« $it » ne peut pas être mélangé.") }
        if (content.facts.isEmpty()) refuse("Il faut au moins un vrai/faux.")
        content.facts.find { it.level !in 1..3 }?.let { refuse("« ${it.statement} » : le niveau doit être 1, 2 ou 3.") }
        if (content.facts.any { it.statement.isBlank() }) refuse("Un énoncé vrai/faux est vide.")
    }
}
