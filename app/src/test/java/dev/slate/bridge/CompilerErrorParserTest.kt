package dev.slate.bridge

import org.junit.Assert.assertEquals
import org.junit.Test

class CompilerErrorParserTest {
    @Test
    fun parsesClangErrorsWarningsAndIgnoresNoise() {
        val stderr = """
            /data/data/com.termux/files/home/projects/main.c:4:5: error: use of undeclared identifier 'x'
                x = 1;
                ^
            main.c:2:9: warning: unused variable 'a' [-Wunused-variable]
            1 warning and 1 error generated.
        """.trimIndent()

        val items = CompilerErrorParser.parse(stderr)
        assertEquals(2, items.size)
        assertEquals(4, items[0].line)
        assertEquals(5, items[0].column)
        assertEquals("error", items[0].severity)
        assertEquals("main.c", items[1].filePath)
        assertEquals("warning", items[1].severity)
    }
}
