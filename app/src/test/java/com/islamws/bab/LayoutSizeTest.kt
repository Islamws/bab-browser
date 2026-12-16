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

    /**
     * The dots are gone from the pill on purpose: he reaches everything through
     * the long press on the magnifier. Nothing may quietly bring them back, and
     * the room they took goes to the title while the tab count keeps a target
     * big enough to hit on its own.
     */
    @Test
    fun thePillHasNoMenuButtonAndTheTitleTookItsRoom() {
        val file = File("src/main/res/layout/activity_main.xml")
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = document.getElementsByTagName("*")
        var title: Element? = null
        var count: Element? = null
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as? Element ?: continue
            val id = element.getAttribute("android:id")
            assertTrue("the pill must not carry a menu button again", !id.endsWith("/menuButton"))
            if (id.endsWith("/pillTitle")) title = element
            if (id.endsWith("/tabCount")) count = element
        }
        val titleElement = title ?: throw AssertionError("no title in the pill")
        val maxWidth = titleElement.getAttribute("android:maxWidth").removeSuffix("dp").toInt()
        assertTrue("the title should use the room the dots left, it is " + maxWidth + "dp", maxWidth >= 200)

        val countElement = count ?: throw AssertionError("no tab count in the pill")
        val width = countElement.getAttribute("android:layout_width").removeSuffix("dp").toInt()
        val height = countElement.getAttribute("android:layout_height").removeSuffix("dp").toInt()
        assertTrue("the tab count needs a real tap target, it is " + width + "x" + height, width >= 32 && height >= 24)
        assertTrue(
            "the tab count must say what it is to a screen reader",
            countElement.getAttribute("android:contentDescription").isNotBlank()
        )
    }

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
