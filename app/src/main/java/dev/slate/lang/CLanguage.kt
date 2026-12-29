package dev.slate.lang

import io.github.rosemoe.sora.lang.EmptyLanguage
import io.github.rosemoe.sora.lang.analysis.AnalyzeManager
import io.github.rosemoe.sora.lang.analysis.SimpleAnalyzeManager
import io.github.rosemoe.sora.lang.styling.MappedSpans
import io.github.rosemoe.sora.lang.styling.Styles
import io.github.rosemoe.sora.lang.styling.TextStyle
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme

enum class CTokenKind { NORMAL, KEYWORD, COMMENT, STRING, NUMBER, PREPROCESSOR }

data class CToken(val start: Int, val end: Int, val kind: CTokenKind)

private val C_KEYWORDS = setOf(
    "auto", "break", "case", "char", "const", "continue", "default", "do",
    "double", "else", "enum", "extern", "float", "for", "goto", "if", "inline",
    "int", "long", "register", "restrict", "return", "short", "signed", "sizeof",
    "static", "struct", "switch", "typedef", "union", "unsigned", "void",
    "volatile", "while", "bool", "true", "false", "NULL", "size_t", "ssize_t",
    "int8_t", "int16_t", "int32_t", "int64_t", "uint8_t", "uint16_t", "uint32_t", "uint64_t"
)

fun tokenizeCLine(line: String, startInBlockComment: Boolean): Pair<List<CToken>, Boolean> {
    val tokens = ArrayList<CToken>()
    fun emit(start: Int, end: Int, kind: CTokenKind) {
        if (start >= end) return
        val last = tokens.lastOrNull()
        if (last != null && last.kind == kind && last.end == start) {
            tokens[tokens.lastIndex] = last.copy(end = end)
        } else {
            tokens.add(CToken(start, end, kind))
        }
    }

    val n = line.length
    var i = 0
    var inComment = startInBlockComment
    var atLineStart = !inComment

    while (i < n) {
        if (inComment) {
            val close = line.indexOf("*/", i)
            if (close == -1) {
                emit(i, n, CTokenKind.COMMENT)
                break
            } else {
                emit(i, close + 2, CTokenKind.COMMENT)
                i = close + 2
                inComment = false
                atLineStart = false
                continue
            }
        }

        val ch = line[i]
        when {
            ch == ' ' || ch == '\t' -> {
                emit(i, i + 1, CTokenKind.NORMAL)
                i++
            }
            atLineStart && ch == '#' -> {
                var j = i + 1
                while (j < n && (line[j] == ' ' || line[j] == '\t')) j++
                while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                emit(i, j, CTokenKind.PREPROCESSOR)
                i = j
                atLineStart = false
            }
            ch == '/' && i + 1 < n && line[i + 1] == '/' -> {
                emit(i, n, CTokenKind.COMMENT)
                break
            }
            ch == '/' && i + 1 < n && line[i + 1] == '*' -> {
                val close = line.indexOf("*/", i + 2)
                if (close == -1) {
                    emit(i, n, CTokenKind.COMMENT)
                    inComment = true
                    break
                } else {
                    emit(i, close + 2, CTokenKind.COMMENT)
                    i = close + 2
                    atLineStart = false
                }
            }
            ch == '"' || ch == '\'' -> {
                var j = i + 1
                while (j < n) {
                    if (line[j] == '\\' && j + 1 < n) {
                        j += 2
                    } else if (line[j] == ch) {
                        j++
                        break
                    } else {
                        j++
                    }
                }
                emit(i, j, CTokenKind.STRING)
                i = j
                atLineStart = false
            }
            ch.isDigit() -> {
                var j = i + 1
                while (j < n && (line[j].isLetterOrDigit() || line[j] == '.' || line[j] == '_')) j++
                emit(i, j, CTokenKind.NUMBER)
                i = j
                atLineStart = false
            }
            ch.isLetter() || ch == '_' -> {
                var j = i + 1
                while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                val word = line.substring(i, j)
                val kind = if (word in C_KEYWORDS) CTokenKind.KEYWORD else CTokenKind.NORMAL
                emit(i, j, kind)
                i = j
                atLineStart = false
            }
            else -> {
                emit(i, i + 1, CTokenKind.NORMAL)
                i++
                atLineStart = false
            }
        }
    }

    return tokens to inComment
}

// shortcut: lightweight C tokenizer, swap to language-textmate or tree-sitter if complex macros or extra languages are added later
class CLanguage : EmptyLanguage() {
    private val manager = object : SimpleAnalyzeManager<Unit>() {
        override fun analyze(text: StringBuilder, delegate: Delegate<Unit>): Styles {
            val lines = text.toString().split('\n')
            val spans = MappedSpans.Builder(lines.size)
            var inBlockComment = false

            for ((lineIndex, line) in lines.withIndex()) {
                if (delegate.isCancelled) break
                val (tokens, nextComment) = tokenizeCLine(line, inBlockComment)
                inBlockComment = nextComment
                if (tokens.isEmpty()) {
                    spans.addIfNeeded(lineIndex, 0, styleFor(CTokenKind.NORMAL))
                } else {
                    for (token in tokens) {
                        spans.addIfNeeded(lineIndex, token.start, styleFor(token.kind))
                    }
                }
            }

            spans.determine(maxOf(0, lines.lastIndex))
            return Styles(spans.build())
        }
    }

    override fun getAnalyzeManager(): AnalyzeManager = manager

    private fun styleFor(kind: CTokenKind): Long = TextStyle.makeStyle(
        when (kind) {
            CTokenKind.KEYWORD -> EditorColorScheme.KEYWORD
            CTokenKind.COMMENT -> EditorColorScheme.COMMENT
            CTokenKind.STRING -> EditorColorScheme.LITERAL
            CTokenKind.NUMBER -> EditorColorScheme.LITERAL
            CTokenKind.PREPROCESSOR -> EditorColorScheme.ANNOTATION
            CTokenKind.NORMAL -> EditorColorScheme.TEXT_NORMAL
        }
    )
}
