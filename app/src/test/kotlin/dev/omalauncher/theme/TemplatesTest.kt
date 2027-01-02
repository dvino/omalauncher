package dev.omalauncher.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class TemplatesTest {
    private val colors = mapOf("accent" to "#ff0000", "background" to "#000000", "name" to "nord", "odd" to "red")

    private fun render(template: String) = Templates.render(template, colors)

    @Test fun aKeyBecomesItsValue() {
        assertEquals("color=#ff0000 theme=nord", render("color={{ accent }} theme={{name}}"))
    }

    @Test fun aColorCanComeWithoutItsHashOrAsNumbers() {
        assertEquals("ff0000", render("{{ accent_strip }}"))
        assertEquals("255,0,0", render("{{ accent_rgb }}"))
    }

    @Test fun twoColorsMixByAPercentageOrAShare() {
        assertEquals("#b30000", render("{{ mix accent background 30% }}"))
        assertEquals("#b30000", render("{{ mix accent background 0.3 }}"))
        assertEquals("b30000", render("{{ mix_strip accent background 30% }}"))
        assertEquals("179,0,0", render("{{ mix_rgb accent background 30% }}"))
    }

    @Test fun whatItCantReadStaysAsWritten() {
        for (token in listOf(
            "{{ missing }}",
            "{{ missing_strip }}",
            "{{ odd_rgb }}",
            "{{ accent_hsl }}",
            "{{ mix accent background }}",
            "{{ mix accent missing 30% }}",
            "{{ mix accent odd 30% }}",
            "{{ mix accent background much }}",
            "{{ blend accent background 30% }}",
        )) {
            assertEquals(token, render(token))
        }
    }
}
