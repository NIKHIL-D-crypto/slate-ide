package dev.slate.bridge

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.util.concurrent.atomic.AtomicLong

object TermuxRunner {
    const val RUN_COMMAND_PERMISSION = "com.termux.permission.RUN_COMMAND"

    private const val TERMUX_PACKAGE = "com.termux"
    private const val RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"
    private const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"
    private const val TERMUX_SH = "/data/data/com.termux/files/usr/bin/sh"

    private val nextRunId = AtomicLong(1L)

    // shortcut: single-file clang compile+run with 10s timeout; Step 4 PTY terminal handles interactive stdin and multi-file builds
    private val COMPILE_AND_RUN_SCRIPT = listOf(
        "src=\"\$1\"",
        "dir=\$(dirname \"\$src\")",
        "out=\"\$dir/.slate_out\"",
        "trap 'rm -f \"\$out\"' EXIT",
        "if ! command -v clang >/dev/null 2>&1; then",
        "  echo \"clang not found in Termux. Run: pkg install clang\" >&2",
        "  exit 127",
        "fi",
        "clang -Wall -Wextra \"\$src\" -o \"\$out\" || exit \$?",
        "if command -v timeout >/dev/null 2>&1; then timeout 10 \"\$out\"; else \"\$out\"; fi"
    ).joinToString("\n")

    fun isTermuxInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0)
        true
    }.getOrDefault(false)

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(RUN_COMMAND_PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun runCFile(context: Context, location: TermuxFileLocation): Result<Long> = runCatching {
        if (!isTermuxInstalled(context)) {
            error("Termux is not installed.")
        }
        val runId = nextRunId.getAndIncrement()
        val callbackIntent = Intent(context, TermuxResultReceiver::class.java).apply {
            putExtra(TermuxResultReceiver.EXTRA_RUN_ID, runId)
        }
        // Mutable PendingIntent is required so Termux can attach the "result" Bundle; explicit target satisfies API 34+
        val flags = PendingIntent.FLAG_ONE_SHOT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val pendingIntent = PendingIntent.getBroadcast(context, runId.toInt(), callbackIntent, flags)

        val serviceIntent = Intent(ACTION_RUN_COMMAND).apply {
            setClassName(TERMUX_PACKAGE, RUN_COMMAND_SERVICE)
            putExtra("com.termux.RUN_COMMAND_PATH", TERMUX_SH)
            putExtra(
                "com.termux.RUN_COMMAND_ARGUMENTS",
                arrayOf("-c", COMPILE_AND_RUN_SCRIPT, "slate-run", location.filePath)
            )
            putExtra("com.termux.RUN_COMMAND_WORKDIR", location.workDir)
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", pendingIntent)
        }
        context.startForegroundService(serviceIntent)
        runId
    }
}
