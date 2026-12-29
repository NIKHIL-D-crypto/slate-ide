package dev.slate.runner

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

object TccRunnerClient {
    suspend fun run(context: Context, source: String, fileName: String): RunResult {
        val appContext = context.applicationContext
        val startMs = System.currentTimeMillis()
        val result = withTimeoutOrNull(TccRunnerService.TIMEOUT_MS + 1_500L) {
            runOnce(appContext, source, fileName, startMs)
        }
        return result ?: RunResult(
            stdout = "",
            stderr = "Execution timed out (10s).",
            exitCode = 124
        )
    }

    private suspend fun runOnce(
        context: Context,
        source: String,
        fileName: String,
        startMs: Long
    ): RunResult = suspendCancellableCoroutine { cont ->
        val replyThread = HandlerThread("tcc-reply").apply { start() }
        var conn: ServiceConnection? = null

        fun finish(res: RunResult) {
            conn?.let { runCatching { context.unbindService(it) } }
            conn = null
            replyThread.quitSafely()
            if (cont.isActive) cont.resume(res)
        }

        val replyMessenger = Messenger(object : Handler(replyThread.looper) {
            override fun handleMessage(msg: Message) {
                if (msg.what != TccRunnerService.MSG_RESULT) return
                val b = msg.data
                finish(
                    RunResult(
                        stdout = b.getString(TccRunnerService.KEY_STDOUT).orEmpty(),
                        stderr = b.getString(TccRunnerService.KEY_STDERR).orEmpty(),
                        exitCode = b.getInt(TccRunnerService.KEY_EXIT_CODE, 1)
                    )
                )
            }
        })

        val serviceConnection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                val request = Message.obtain(null, TccRunnerService.MSG_RUN).apply {
                    replyTo = replyMessenger
                    data = Bundle().apply {
                        putString(TccRunnerService.KEY_SOURCE, source)
                        putString(TccRunnerService.KEY_FILENAME, fileName)
                    }
                }
                runCatching { Messenger(service).send(request) }
                    .onFailure { finish(RunResult("", "Failed to send code to runner.", 1)) }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                val timedOut = System.currentTimeMillis() - startMs >= TccRunnerService.TIMEOUT_MS - 500L
                val res = if (timedOut) {
                    RunResult("", "Execution timed out (10s).", 124)
                } else {
                    RunResult("", "Program crashed or exited abnormally.", 139)
                }
                finish(res)
            }
        }
        conn = serviceConnection

        cont.invokeOnCancellation {
            conn?.let { runCatching { context.unbindService(it) } }
            replyThread.quitSafely()
        }

        val intent = Intent(context, TccRunnerService::class.java)
        val bound = context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        if (!bound) {
            finish(RunResult("", "Could not start isolated C runner service.", 1))
        }
    }
}