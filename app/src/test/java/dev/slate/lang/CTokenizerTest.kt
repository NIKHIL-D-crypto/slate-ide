package dev.slate.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CTokenizerTest {
    @Test
    fun highlightsPreprocessorStringAndLineComment() {
        val line = "  #include \"app.h\" // header"
        val (tokens, inComment) = tokenizeCLine(line, false)
        assertFalse(inComment)
        assertContiguous(line, tokens)
        assertTrue(tokens.any { it.kind == CTokenKind.PREPROCESSOR && line.substring(it.start, it.end) == "#include" })
        assertTrue(tokens.any { it.kind == CTokenKind.STRING && line.substring(it.start, it.end) == "\"app.h\"" })
        assertTrue(tokens.any { it.kind == CTokenKind.COMMENT && line.substring(it.start, it.end) == "// header" })
    }

    @Test
    fun tracksMultilineBlockCommentAndEscapedQuotes() {
        val (first, open) = tokenizeCLine("int x = 1; /* start", false)
        assertTrue(open)
        assertTrue(first.any { it.kind == CTokenKind.KEYWORD })
        assertTrue(first.any { it.kind == CTokenKind.NUMBER })

        val line2 = "end */ const char *s = \"a\\\"b\";"
        val (second, stillOpen) = tokenizeCLine(line2, open)
        assertFalse(stillOpen)
        assertContiguous(line2, second)
        assertEquals(CTokenKind.COMMENT, second.first().kind)
        assertTrue(second.any { it.kind == CTokenKind.STRING && line2.substring(it.start, it.end) == "\"a\\\"b\"" })
    }

    private fun assertContiguous(line: String, tokens: List<CToken>) {
        var pos = 0
        for (t in tokens) {
            assertEquals(pos, t.start)
            assertTrue(t.end > t.start)
            pos = t.end
        }
        assertEquals(line.length, pos)
    }
}
