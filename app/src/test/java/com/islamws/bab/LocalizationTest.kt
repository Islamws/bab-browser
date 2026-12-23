package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The Arabic words and the English words are the same list of keys, so a
 * label added in one language cannot quietly stay English in the other, and
 * a format with a number in it keeps its number in both.
 */
class LocalizationTest {

    private fun strings(path: String): Map<String, String> {
        val file = File(path)
        assertTrue("missing " + file.absolutePath, file.isFile)
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = document.getElementsByTagName("string")
        val found = LinkedHashMap<String, String>()
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as? Element ?: continue
            found[element.getAttribute("name")] = element.textContent
        }
        return found
    }

    @Test
    fun arabicAndEnglishHaveTheSameKeys() {
        val english = strings("src/main/res/values/strings.xml")
        val arabic = strings("src/main/res/values-ar/strings.xml")
        assertTrue("no English strings read", english.isNotEmpty())
        assertEquals(
            "keys only in English: " + (english.keys - arabic.keys) +
                ", keys only in Arabic: " + (arabic.keys - english.keys),
            english.keys,
            arabic.keys
        )
        for ((key, value) in english) {
            assertTrue(key + " is empty in English", value.isNotBlank())
            assertTrue(key + " is empty in Arabic", arabic[key].orEmpty().isNotBlank())
        }
    }

    @Test
    fun formatsKeepTheirPlaceholdersInBothLanguages() {
        val english = strings("src/main/res/values/strings.xml")
        val arabic = strings("src/main/res/values-ar/strings.xml")
        val placeholder = Regex("%\\d+\\$[sd]")
        for ((key, value) in english) {
            assertEquals(
                key + " placeholders differ",
                placeholder.findAll(value).map { it.value }.sorted().toList(),
                placeholder.findAll(arabic[key].orEmpty()).map { it.value }.sorted().toList()
            )
        }
    }

    @Test
    fun arabicIsBuiltIntoTheApp() {
        val gradle = File("build.gradle").readText()
        assertTrue(
            "resourceConfigurations must keep Arabic in the APK",
            gradle.contains("\"ar\"")
        )
    }
}
