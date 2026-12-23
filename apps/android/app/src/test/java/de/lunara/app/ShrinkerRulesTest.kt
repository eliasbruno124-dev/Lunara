package de.lunara.app

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** A rule for a class that was renamed or moved does nothing, and nobody would notice. */
class ShrinkerRulesTest {
    @Test
    fun `every class named in the rules exists`() {
        val names = File("proguard-rules.pro").readLines()
            .filter { it.startsWith("-keep class ") }
            .map { it.removePrefix("-keep class ").substringBefore(' ') }
            .filterNot { '*' in it }

        assertTrue(names.size > 5)
        names.forEach { Class.forName(it, false, javaClass.classLoader) }
    }
}
