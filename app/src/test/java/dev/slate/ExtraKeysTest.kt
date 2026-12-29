package dev.slate

import dev.slate.ui.editor.DEFAULT_EXTRA_KEYS
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtraKeysTest {
    @Test
    fun extraKeysHaveLabelsAndText() {
        assertTrue(DEFAULT_EXTRA_KEYS.isNotEmpty())
        assertTrue(DEFAULT_EXTRA_KEYS.all { it.label.isNotBlank() && it.insert.isNotEmpty() })
    }
}