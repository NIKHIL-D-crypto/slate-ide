package dev.slate.bridge

data class CompilerDiagnostic(
    val filePath: String,
    val line: Int,
    val column: Int,
    val severity: String,
    val message: String
)

object CompilerErrorParser {
    private val DIAGNOSTIC_REGEX =
        Regex("""^(.+?):(\d+)(?::(\d+))?:\s*(fatal error|error|warning|note):\s*(.+)$""")

    fun parse(stderr: String): List<CompilerDiagnostic> {
        if (stderr.isBlank()) return emptyList()
        return stderr.lineSequence().mapNotNull { raw ->
            val match = DIAGNOSTIC_REGEX.matchEntire(raw.trimEnd('\r')) ?: return@mapNotNull null
            val line = match.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            val col = match.groupValues[3].toIntOrNull() ?: 1
            CompilerDiagnostic(
                filePath = match.groupValues[1],
                line = line,
                column = col,
                severity = match.groupValues[4],
                message = match.groupValues[5]
            )
        }.toList()
    }

    fun unparsedStderr(stderr: String): String {
        if (stderr.isBlank()) return ""
        return stderr.lineSequence()
            .map { it.trimEnd('\r') }
            .filter { it.isNotBlank() && !DIAGNOSTIC_REGEX.matches(it) }
            .joinToString("\n")
    }
}
