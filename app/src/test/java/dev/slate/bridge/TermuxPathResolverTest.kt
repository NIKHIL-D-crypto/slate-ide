package dev.slate.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TermuxPathResolverTest {
    @Test
    fun acceptsValidTermuxProjectPath() {
        val res = TermuxPathResolver.resolveDocId(
            TermuxPathResolver.TERMUX_AUTHORITY,
            "/data/data/com.termux/files/home/projects/hello.c"
        )
        assertTrue(res.isSuccess)
        assertEquals("/data/data/com.termux/files/home/projects", res.getOrThrow().workDir)
    }

    @Test
    fun rejectsSharedStorageAndPathTraversal() {
        assertTrue(
            TermuxPathResolver.resolveDocId("com.android.externalstorage.documents", "primary:hello.c").isFailure
        )
        assertTrue(
            TermuxPathResolver.resolveDocId(
                TermuxPathResolver.TERMUX_AUTHORITY,
                "/data/data/com.termux/files/home/../etc/passwd"
            ).isFailure
        )
    }
}
