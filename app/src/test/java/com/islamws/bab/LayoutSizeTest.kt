package com.islamws.bab

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Every view in every layout needs a real layout_width and layout_height. Android
 * says nothing when the build is made; it throws while the row is inflated on
 * the phone, which is exactly how the downloads screen died. The runtime test
 * that opens that screen does not catch it either, so the files are checked
 * here instead.
 */
class LayoutSizeTest {

    private val allowedWithoutSize = setOf(
        "merge", "include", "requestFocus", "fragment", "layout", "data", "variable", "item", "tag"
    )

    @Test
    fun everyViewInEveryLayoutHasItsOwnSize() {
        val dir = File("src/main/res/layout")
        assertTrue("no layout folder at " + dir.absolutePath, dir.isDirectory)
        val problems = ArrayList<String>()
        dir.listFiles { f -> f.name.endsWith(".xml") }?.sortedBy { it.name }?.forEach { file ->
            val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val nodes = document.getElementsByTagName("*")
            for (i in 0 until nodes.length) {
                val element = nodes.item(i) as? Element ?: continue
                val name = element.tagName.substringAfter(':')
                if (name in allowedWithoutSize) continue
                val width = element.getAttribute("android:layout_width")
                val height = element.getAttribute("android:layout_height")
                if (width.isBlank() || height.isBlank()) {
                    problems.add(file.name + ": <" + name + "> id=" + element.getAttribute("android:id") +
                        " width='" + width + "' height='" + height + "'")
                }
            }
        }
        assertTrue("a view without its own size crashes on the phone:\n" + problems.joinToString("\n"), problems.isEmpty())
    }
}
