package dev.slate.runner

data class RunResult(
    val stdout: String,
    val stderr: String,
    val exitCode: Int
)
