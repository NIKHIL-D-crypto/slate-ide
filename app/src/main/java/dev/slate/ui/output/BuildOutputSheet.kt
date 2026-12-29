package dev.slate.ui.output

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.slate.bridge.CompilerDiagnostic
import dev.slate.bridge.TermuxRunResult

@Composable
fun BuildOutputSheet(
    isRunning: Boolean,
    result: TermuxRunResult?,
    diagnostics: List<CompilerDiagnostic>,
    onDiagnosticTap: (CompilerDiagnostic) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp, max = 230.dp)
            .background(Color(0xFF181818))
    ) {
        HorizontalDivider(color = Color(0xFF3A3A3A))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(Color(0xFF252526))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val statusLabel = when {
                isRunning -> "Running clang…"
                result == null -> "Output"
                result.pluginError != null -> "Termux error"
                result.exitCode == 0 -> "Exit 0"
                result.exitCode == 124 -> "Timed out (10s)"
                else -> "Exit ${result.exitCode}"
            }
            val statusColor = when {
                isRunning -> Color(0xFF90CAF9)
                result?.exitCode == 0 && result.pluginError == null -> Color(0xFF81C784)
                else -> Color(0xFFE57373)
            }
            Text(
                text = statusLabel,
                color = statusColor,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Close",
                color = Color(0xFFB0BEC5),
                fontSize = 12.sp,
                modifier = Modifier
                    .clickable(onClick = onClose)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (isRunning) {
                Text("Compiling and running in Termux…", color = Color(0xFFB0BEC5), fontSize = 12.sp)
                return@Column
            }
            if (result == null) return@Column

            result.pluginError?.let { err ->
                Text(
                    text = "$err\nCheck ~/.termux/termux.properties has allow-external-apps = true and run termux-reload-settings.",
                    color = Color(0xFFE57373),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            diagnostics.forEach { diag ->
                val color = when (diag.severity) {
                    "error", "fatal error" -> Color(0xFFEF9A9A)
                    "warning" -> Color(0xFFFFCC80)
                    else -> Color(0xFFB0BEC5)
                }
                val shortFile = diag.filePath.substringAfterLast('/')
                Text(
                    text = "$shortFile:${diag.line}:${diag.column} [${diag.severity}] ${diag.message}",
                    color = color,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDiagnosticTap(diag) }
                        .padding(vertical = 4.dp)
                )
            }

            if (result.stdout.isNotBlank()) {
                Text(
                    text = result.stdout.trimEnd(),
                    color = Color(0xFFE0E0E0),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = if (diagnostics.isNotEmpty()) 6.dp else 0.dp)
                )
            }

            if (result.stderr.isNotBlank() && diagnostics.isEmpty()) {
                Text(
                    text = result.stderr.trimEnd(),
                    color = Color(0xFFEF9A9A),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            if (result.stdout.isBlank() && result.stderr.isBlank() && result.pluginError == null) {
                Text(
                    text = "(no output)",
                    color = Color(0xFF757575),
                    fontSize = 12.sp
                )
            }
        }
    }
}
