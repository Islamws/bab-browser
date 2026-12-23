package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchSuggestTest {

    @Test
    fun readsTheEnginesAnswer() {
        val body = """["محمد منير",["محمد منير","محمد منير شمندورة","محمد منير في عشق البنات","Mohamed Mounir","محمد منير شمندورة"]]"""
        assertEquals(
            listOf("محمد منير شمندورة", "محمد منير في عشق البنات", "Mohamed Mounir"),
            SearchSuggest.parse(body, "محمد منير")
        )
    }

    @Test
    fun keepsAtMostSixAndSurvivesNonsense() {
        val many = (1..10).joinToString(",") { "\"word $it\"" }
        assertEquals(6, SearchSuggest.parse("[\"w\",[$many]]", "w").size)
        assertTrue(SearchSuggest.parse("", "w").isEmpty())
        assertTrue(SearchSuggest.parse("<html>", "w").isEmpty())
        assertTrue(SearchSuggest.parse("[\"w\"]", "w").isEmpty())
    }

    @Test
    fun asksTheEngineHeSearchesWith() {
        assertTrue(SearchSuggest.address("a b", Prefs.ENGINE_GOOGLE, "ar").startsWith("https://suggestqueries.google.com/complete/search?client=firefox"))
        assertTrue(SearchSuggest.address("a b", Prefs.ENGINE_GOOGLE, "ar").endsWith("&hl=ar&q=a+b"))
        assertTrue(SearchSuggest.address("x", Prefs.ENGINE_DUCK).startsWith("https://duckduckgo.com/ac/?q=x"))
        assertTrue(SearchSuggest.address("x", Prefs.ENGINE_BING).startsWith("https://api.bing.com/osjson.aspx?query=x"))
    }
}
