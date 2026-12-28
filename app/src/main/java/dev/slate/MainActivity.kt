package dev.slate

import android.graphics.Typeface
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula

data class ExtraKey(val label: String, val insert: String)

// shortcut: hardcoded extra keys, load assets/extra_keys.json when adding user customization in Step 2
val DEFAULT_EXTRA_KEYS = listOf(
    ExtraKey("Tab", "    "),
    ExtraKey("{", "{"),
    ExtraKey("}", "}"),
    ExtraKey("(", "("),
    ExtraKey(")", ")"),
    ExtraKey("[", "["),
    ExtraKey("]", "]"),
    ExtraKey(";", ";"),
    ExtraKey("->", "->"),
    ExtraKey("::", "::"),
    ExtraKey("&", "&"),
    ExtraKey("*", "*")
)

private const val SAMPLE_C = """#include <stdio.h>

int main(void) {
    printf("Hello from Slate IDE\n");
    return 0;
}
"""

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                SlateScreen()
            }
        }
    }
}

@Composable
fun SlateScreen() {
    var editorRef by remember { mutableStateOf<CodeEditor?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1E1E1E))
            .systemBarsPadding()
            .imePadding()
    ) {
        AndroidView(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            factory = { ctx ->
                CodeEditor(ctx).apply {
                    colorScheme = SchemeDarcula()
                    typefaceText = Typeface.MONOSPACE
                    setTextSize(14f)
                    setText(SAMPLE_C)
                    editorRef = this
                }
            },
            onRelease = { it.release() }
        )

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(Color(0xFF2B2B2B)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(DEFAULT_EXTRA_KEYS) { key ->
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clickable { editorRef?.insertText(key.insert, key.insert.length) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = key.label, color = Color.White, fontSize = 14.sp)
                }
            }
        }
    }
}
