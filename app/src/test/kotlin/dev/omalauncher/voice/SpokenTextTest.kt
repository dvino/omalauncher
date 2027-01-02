package dev.omalauncher.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenTextTest {
    private fun spoken(text: String) = VoiceSession.spokenText(text)

    @Test fun codeIsNotReadAloud() {
        assertEquals("Run this: then restart.", spoken("Run this:\n```sh\npacman -Syu\n```\nthen restart."))
    }

    @Test fun aLinkIsReadByItsLabel() {
        assertEquals("See the docs for more.", spoken("See [the docs](https://example.com/a?b=1) for more."))
        assertEquals("It is at a link", spoken("It is at https://example.com/page"))
    }

    @Test fun markupIsLeftOut() {
        assertEquals("Title bold and code quote", spoken("# Title\n**bold** and `code`\n> quote"))
        assertEquals("a b c", spoken("| a | b |\n~~c~~"))
    }

    @Test fun blankSpaceBecomesOneSpace() {
        assertEquals("one two three", spoken("  one\n\n two\t three "))
        assertEquals("", spoken("```\nonly code\n```"))
        assertEquals("", spoken("**"))
    }
}
