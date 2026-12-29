package dev.slate.runner

object TccNative {
    init {
        System.loadLibrary("slate_tcc")
    }

    external fun compileAndRun(source: String, fileName: String, sysrootDir: String): Array<String>
}