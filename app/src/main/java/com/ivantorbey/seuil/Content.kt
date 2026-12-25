package com.ivantorbey.seuil

import android.content.Context
import org.json.JSONObject
import java.io.File

data class Fact(val level: Int, val statement: String, val isTrue: Boolean, val explanation: String)

data class Content(val questions: List<String>, val words: List<String>, val facts: List<Fact>)

/** Charge `contenu.json` : la version modifiée sur le téléphone si elle existe et est valide, sinon celle de l'app. */
object ContentStore {
    private const val FILE = "contenu.json"

    fun load(context: Context): Content {
        val edited = File(context.filesDir, FILE)
        if (edited.exists()) {
            runCatching { parse(edited.readText()) }
                .onSuccess { return it }
                .onFailure { Journal.add(context, "contenu.json modifié illisible, version d'origine utilisée") }
        }
        return parse(context.assets.open(FILE).bufferedReader().use { it.readText() })
    }

    private fun parse(text: String): Content {
        val json = JSONObject(text)
        fun strings(key: String) = json.getJSONArray(key).let { a -> List(a.length()) { a.getString(it) } }
        val facts = json.getJSONArray("vrai_faux").let { a ->
            List(a.length()) {
                val f = a.getJSONObject(it)
                Fact(f.getInt("niveau"), f.getString("enonce"), f.getBoolean("vrai"), f.getString("explication"))
            }
        }
        return Content(strings("questions"), strings("mots"), facts).also {
            require(it.questions.isNotEmpty() && it.words.isNotEmpty() && it.facts.isNotEmpty())
        }
    }
}
