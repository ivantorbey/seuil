package com.ivantorbey.seuil

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File

class ContentTest {
    private val original = File("src/main/assets/contenu.json").readText()
    private fun parse(change: JSONObject.() -> Unit = {}) = ContentStore.parse(JSONObject(original).apply(change))

    @Test fun `contenu livre valide`() {
        val content = parse()
        assertEquals(100, content.words.size)
        assertEquals(100, content.facts.size)
        assertEquals(13, content.questions.size)
    }

    private fun refused(json: String) {
        assertThrows(json, InvalidContent::class.java) {
            parse { JSONObject(json).let { o -> o.keys().forEach { put(it, o.get(it)) } } }
        }
    }

    @Test fun `contenus refuses`() {
        refused("""{"mots": ["chat"]}""")
        refused("""{"mots": ["porte-clé"]}""")
        refused("""{"mots": []}""")
        refused("""{"mots": "jardin"}""")
        refused("""{"questions": []}""")
        refused("""{"questions": [" "]}""")
        refused("""{"vrai_faux": [{"niveau": 4, "enonce": "a", "vrai": true, "explication": ""}]}""")
        refused("""{"vrai_faux": [{"niveau": 1, "enonce": "a"}]}""")
    }
}
