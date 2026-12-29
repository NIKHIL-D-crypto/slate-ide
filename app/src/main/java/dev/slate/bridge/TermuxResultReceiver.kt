package dev.slate.bridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class TermuxRunResult(
    val runId: Long,
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val pluginError: String?
)

class TermuxResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val runId = intent.getLongExtra(EXTRA_RUN_ID, -1L)
        val bundle = intent.getBundleExtra("result")
        val result = TermuxRunResult(
            runId = runId,
            stdout = bundle?.getString("stdout").orEmpty(),
            stderr = bundle?.getString("stderr").orEmpty(),
            exitCode = bundle?.getInt("exitCode", -1) ?: -1,
            pluginError = bundle?.getString("errmsg")?.takeIf { it.isNotBlank() }
        )
        _results.tryEmit(result)
    }

    companion object {
        const val EXTRA_RUN_ID = "dev.slate.EXTRA_RUN_ID"
        private val _results = MutableSharedFlow<TermuxRunResult>(extraBufferCapacity = 4)
        val results: SharedFlow<TermuxRunResult> = _results.asSharedFlow()
    }
}
