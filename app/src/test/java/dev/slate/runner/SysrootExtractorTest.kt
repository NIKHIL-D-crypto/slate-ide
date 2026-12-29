package dev.slate.runner

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SysrootExtractorTest {
    @Test
    fun blocksZipSlipAndAllowsNestedHeaders() {
        val root = File("/tmp/slate_sysroot")
        val canonicalRoot = root.canonicalPath + File.separator
        assertTrue(SysrootExtractor.isSafeZipPath(canonicalRoot, root, "ndk-include/stdio.h"))
        assertFalse(SysrootExtractor.isSafeZipPath(canonicalRoot, root, "../evil.h"))
    }
}
