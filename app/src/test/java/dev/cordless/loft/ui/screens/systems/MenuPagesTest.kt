package dev.cordless.loft.ui.screens.systems

import org.junit.Assert.assertEquals
import org.junit.Test

class MenuPagesTest {
    @Test
    fun `short facts share a line and long ones stand alone`() {
        val long = "A very long file name (Europe).chd"
        assertEquals(
            listOf(listOf("a" to "1", "b" to "2"), listOf("c" to long), listOf("d" to "4", "e" to "5")),
            factLines(listOf("a" to "1", "b" to "2", "c" to long, "d" to "4", "e" to "5")),
        )
    }

    @Test
    fun `facts that are not known are left out`() {
        assertEquals(listOf("b" to "2"), FactGroup("t", listOf("a" to null, "b" to "2", "c" to " ")).facts)
    }
}
