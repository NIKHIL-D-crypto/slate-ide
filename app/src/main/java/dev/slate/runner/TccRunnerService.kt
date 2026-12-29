package dev.slate.runner

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process

class TccRunnerService : Service() {
    private lateinit var workerThread: HandlerThread
    private lateinit var incomingMessenger: Messenger
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        workerThread = HandlerThread("tcc-worker").apply { start() }
        val workerHandler = object : Handler(workerThread.looper) {
            override fun handleMessage(msg: Message) {
                if (msg.what != MSG_RUN) return
                val replyTo = msg.replyTo ?: return
                val data = msg.data
                val source = data.getString(KEY_SOURCE).orEmpty()
                val fileName = data.getString(KEY_FILENAME) ?: "scratch.c"

                val watchdog = Runnable { Process.killProcess(Process.myPid()) }
                mainHandler.postDelayed(watchdog, TIMEOUT_MS)

                val reply = Message.obtain(null, MSG_RESULT).apply {
                    this.data = Bundle().apply {
                        try {
                            val sysroot = SysrootExtractor.ensureExtracted(applicationContext)
                            val raw = TccNative.compileAndRun(source, fileName, sysroot.absolutePath)
                            putInt(KEY_EXIT_CODE, raw.getOrNull(0)?.toIntOrNull() ?: 1)
                            putString(KEY_STDOUT, raw.getOrNull(1).orEmpty())
                            putString(KEY_STDERR, raw.getOrNull(2).orEmpty())
                        } catch (t: Throwable) {
                            putInt(KEY_EXIT_CODE, 1)
                            putString(KEY_STDOUT, "")
                            putString(KEY_STDERR, t.message ?: "Runner error")
                        }
                    }
                }
                mainHandler.removeCallbacks(watchdog)
                runCatching { replyTo.send(reply) }
            }
        }
        incomingMessenger = Messenger(workerHandler)
    }

    override fun onBind(intent: Intent?): IBinder = incomingMessenger.binder

    override fun onDestroy() {
        workerThread.quitSafely()
        super.onDestroy()
    }

    companion object {
        const val MSG_RUN = 1
        const val MSG_RESULT = 2
        const val KEY_SOURCE = "source"
        const val KEY_FILENAME = "fileName"
        const val KEY_EXIT_CODE = "exitCode"
        const val KEY_STDOUT = "stdout"
        const val KEY_STDERR = "stderr"
        const val TIMEOUT_MS = 10_000L
    }
}