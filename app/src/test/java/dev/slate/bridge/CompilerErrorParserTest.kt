package dev.slate.bridge

import org.junit.Assert.assertEquals
import org.junit.Test

class CompilerErrorParserTest {
    @Test
    fun parsesTinyCcAndClangDiagnostics() {
        val stderr = """
            scratch.c:4: error: ';' expected (got "return")
            main.c:2:9: warning: unused variable 'a'
            tcc: error: undefined symbol 'foo'
        """.trimIndent()

        val items = CompilerErrorParser.parse(stderr)
        assertEquals(2, items.size)
        assertEquals("scratch.c", items[0].filePath)
        assertEquals(4, items[0].line)
        assertEquals(1, items[0].column)
        assertEquals("error", items[0].severity)
        assertEquals(9, items[1].column)
        assertEquals("tcc: error: undefined symbol 'foo'", CompilerErrorParser.unparsedStderr(stderr))
    }
}
