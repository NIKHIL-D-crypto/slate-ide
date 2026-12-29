package dev.slate.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class ExtraKey(val label: String, val insert: String)

// shortcut: hardcoded C extra keys, load assets/extra_keys.json when adding user customization
val DEFAULT_EXTRA_KEYS = listOf(
    ExtraKey("Tab", "    "),
    ExtraKey("{", "{"),
    ExtraKey("}", "}"),
    ExtraKey("(", "("),
    ExtraKey(")", ")"),
    ExtraKey("[", "["),
    ExtraKey("]", "]"),
    ExtraKey(";", ";"),
    ExtraKey("#", "#"),
    ExtraKey("->", "->"),
    ExtraKey("&", "&"),
    ExtraKey("*", "*"),
    ExtraKey("\"", "\""),
    ExtraKey("=", "=")
)

@Composable
fun ExtraKeysBar(
    keys: List<ExtraKey> = DEFAULT_EXTRA_KEYS,
    onKeyTap: (ExtraKey) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(Color(0xFF2B2B2B)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(keys) { key ->
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clickable { onKeyTap(key) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = key.label, color = Color.White, fontSize = 14.sp)
            }
        }
    }
}
