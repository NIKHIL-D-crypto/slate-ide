package dev.slate.ui.editor

import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.slate.bridge.CompilerDiagnostic
import dev.slate.bridge.CompilerErrorParser
import dev.slate.bridge.TermuxFileLocation
import dev.slate.bridge.TermuxPathResolver
import dev.slate.bridge.TermuxResultReceiver
import dev.slate.bridge.TermuxRunResult
import dev.slate.bridge.TermuxRunner
import dev.slate.files.SafFileStore
import dev.slate.lang.CLanguage
import dev.slate.ui.output.BuildOutputSheet
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

private const val SAMPLE_C = """#include <stdio.h>

int main(void) {
    printf("Hello from Slate IDE\n");
    return 0;
}
"""

@Composable
fun SlateScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val suppressDirty = remember { AtomicBoolean(false) }

    var editorRef by remember { mutableStateOf<CodeEditor?>(null) }
    var currentUri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("scratch.c") }
    var isDirty by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var pendingDiscardAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    var showOutput by remember { mutableStateOf(false) }
    var isRunning by remember { mutableStateOf(false) }
    var activeRunId by remember { mutableStateOf<Long?>(null) }
    var activeLocation by remember { mutableStateOf<TermuxFileLocation?>(null) }
    var lastResult by remember { mutableStateOf<TermuxRunResult?>(null) }
    var diagnostics by remember { mutableStateOf<List<CompilerDiagnostic>>(emptyList()) }
    var pendingRunAfterPermission by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        TermuxResultReceiver.results.collect { res ->
            if (activeRunId != null && res.runId != activeRunId) return@collect
            isRunning = false
            lastResult = res
            diagnostics = CompilerErrorParser.parse(res.stderr)
            showOutput = true
        }
    }

    fun setEditorContent(text: String) {
        suppressDirty.set(true)
        editorRef?.setText(text)
        suppressDirty.set(false)
        isDirty = false
    }

    fun saveToUri(uri: Uri, onSaved: (() -> Unit)? = null) {
        val text = editorRef?.text?.toString() ?: return
        scope.launch {
            val result = withContext(Dispatchers.IO) { SafFileStore.writeText(context, uri, text) }
            result.onSuccess {
                currentUri = uri
                fileName = SafFileStore.resolveDisplayName(context, uri)
                isDirty = false
                if (onSaved != null) {
                    onSaved()
                } else {
                    statusText = "Saved $fileName"
                }
            }.onFailure { err ->
                statusText = "Save failed: ${err.message ?: "I/O error"}"
            }
        }
    }

    fun launchCompileAndRun(uri: Uri) {
        val loc = TermuxPathResolver.resolve(uri).getOrElse { err ->
            statusText = err.message
            return
        }
        val execute: () -> Unit = {
            activeLocation = loc
            showOutput = true
            isRunning = true
            lastResult = null
            diagnostics = emptyList()
            TermuxRunner.runCFile(context, loc)
                .onSuccess { runId ->
                    activeRunId = runId
                    statusText = null
                }
                .onFailure { err ->
                    isRunning = false
                    statusText = err.message ?: "Failed to launch Termux"
                }
        }
        if (isDirty) saveToUri(uri, onSaved = execute) else execute()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val shouldRun = pendingRunAfterPermission
        pendingRunAfterPermission = false
        if (!granted) {
            statusText = "Termux RUN_COMMAND permission denied."
            return@rememberLauncherForActivityResult
        }
        val uri = currentUri
        if (shouldRun && uri != null) launchCompileAndRun(uri)
    }

    fun onRunTapped() {
        if (isRunning) return
        val uri = currentUri
        if (uri == null) {
            statusText = "Save this file inside Termux (~/projects) first."
            return
        }
        if (!TermuxRunner.hasPermission(context)) {
            pendingRunAfterPermission = true
            permissionLauncher.launch(TermuxRunner.RUN_COMMAND_PERMISSION)
            return
        }
        launchCompileAndRun(uri)
    }

    val openLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        SafFileStore.takePersistableReadWrite(context, uri)
        scope.launch {
            val result = withContext(Dispatchers.IO) { SafFileStore.readText(context, uri) }
            result.onSuccess { content ->
                currentUri = uri
                fileName = SafFileStore.resolveDisplayName(context, uri)
                setEditorContent(content)
                statusText = null
            }.onFailure { err ->
                statusText = "Open failed: ${err.message ?: "I/O error"}"
            }
        }
    }

    val createLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        SafFileStore.takePersistableReadWrite(context, uri)
        saveToUri(uri)
    }

    fun runOrConfirmDiscard(action: () -> Unit) {
        if (isDirty) pendingDiscardAction = action else action()
    }

    pendingDiscardAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingDiscardAction = null },
            title = { Text("Unsaved changes") },
            text = { Text("Discard changes to $fileName?") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDiscardAction = null
                    action()
                }) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDiscardAction = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1E1E1E))
            .systemBarsPadding()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(Color(0xFF252526))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isDirty) "$fileName •" else fileName,
                color = Color.White,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TopBarAction("Open") {
                runOrConfirmDiscard { openLauncher.launch(arrayOf("*/*")) }
            }
            TopBarAction("New") {
                runOrConfirmDiscard {
                    currentUri = null
                    fileName = "scratch.c"
                    statusText = null
                    setEditorContent(SAMPLE_C)
                }
            }
            TopBarAction("Save") {
                val uri = currentUri
                if (uri != null) saveToUri(uri) else createLauncher.launch(fileName)
            }
            TopBarAction(
                label = if (isRunning) "..." else "Run",
                color = if (isRunning) Color(0xFF757575) else Color(0xFF81C784)
            ) {
                onRunTapped()
            }
        }

        statusText?.let { msg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF333333))
                    .clickable { statusText = null }
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = msg, color = Color(0xFFFFB74D), fontSize = 12.sp)
            }
        }

        AndroidView(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            factory = { ctx ->
                CodeEditor(ctx).apply {
                    colorScheme = SchemeDarcula()
                    typefaceText = Typeface.MONOSPACE
                    setTextSize(14f)
                    setEditorLanguage(CLanguage())
                    setText(SAMPLE_C)
                    subscribeEvent(ContentChangeEvent::class.java) { _, _ ->
                        if (!suppressDirty.get()) isDirty = true
                    }
                    editorRef = this
                }
            },
            onRelease = { it.release() }
        )

        if (showOutput) {
            BuildOutputSheet(
                isRunning = isRunning,
                result = lastResult,
                diagnostics = diagnostics,
                onDiagnosticTap = { diag ->
                    val openPath = activeLocation?.filePath
                    val sameFile = diag.filePath == openPath || diag.filePath.substringAfterLast('/') == fileName
                    if (sameFile) {
                        editorRef?.let { jumpToLineCol(it, diag.line, diag.column) }
                    } else {
                        statusText = "Diagnostic in ${diag.filePath.substringAfterLast('/')}:${diag.line}:${diag.column}"
                    }
                },
                onClose = { showOutput = false }
            )
        }

        ExtraKeysBar { key ->
            editorRef?.insertText(key.insert, key.insert.length)
        }
    }
}

private fun jumpToLineCol(editor: CodeEditor, line1Based: Int, col1Based: Int) {
    val lineCount = editor.text.lineCount
    if (lineCount <= 0) return
    val targetLine = (line1Based - 1).coerceIn(0, lineCount - 1)
    val maxCol = editor.text.getColumnCount(targetLine)
    val targetCol = (col1Based - 1).coerceIn(0, maxCol)
    editor.setSelection(targetLine, targetCol)
    editor.requestFocus()
}

@Composable
private fun TopBarAction(
    label: String,
    color: Color = Color(0xFF90CAF9),
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = color, fontSize = 13.sp)
    }
}
