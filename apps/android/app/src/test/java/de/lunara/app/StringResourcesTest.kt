package de.lunara.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Lint finds missing translations. A wrong placeholder only shows up as a crash on the device. */
class StringResourcesTest {
    private val german = textsIn("values")
    private val english = textsIn("values-en")

    @Test
    fun `both languages have the same texts`() {
        assertTrue(german.isNotEmpty())
        assertEquals(german.keys - english.keys, english.keys - german.keys)
    }

    @Test
    fun `both languages insert the same values`() {
        german.forEach { (name, text) -> assertEquals(name, placeholdersOf(text), placeholdersOf(english.getValue(name))) }
    }

    @Test
    fun `plurals mention the number in every form that can stand for several`() {
        val counted = german.filterKeys { it.endsWith("/other") } + english.filterKeys { it.endsWith("/other") }
        assertEquals(emptyMap<String, String>(), counted.filterValues { "%1\$" !in it })
    }

    /** Plurals are listed as `name/quantity`. */
    private fun textsIn(folder: String): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$folder/strings.xml"))
        fun elements(tag: String) = document.getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }
        val strings = elements("string").associate { it.getAttribute("name") to it.textContent }
        val plurals = elements("item").associate {
            "${(it.parentNode as Element).getAttribute("name")}/${it.getAttribute("quantity")}" to it.textContent
        }
        return strings + plurals
    }

    private fun placeholdersOf(text: String): Set<String> = Regex("%\\d+\\$[ds]").findAll(text).map { it.value }.toSet()
}
