package dev.slate.runner

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

object SysrootExtractor {
    private const val ASSET_NAME = "tcc_sysroot.zip"
    private const val MARKER_FILE = ".version"

    @Synchronized
    fun ensureExtracted(context: Context): File {
        val targetDir = File(context.filesDir, "tcc_sysroot")
        val appVersion = context.packageManager
            .getPackageInfo(context.packageName, 0)
            .longVersionCode
            .toString()
        val marker = File(targetDir, MARKER_FILE)

        if (marker.exists() && marker.readText().trim() == appVersion) {
            return targetDir
        }

        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()
        val canonicalRoot = targetDir.canonicalPath + File.separator

        context.assets.open(ASSET_NAME).use { raw ->
            ZipInputStream(raw.buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!isSafeZipPath(canonicalRoot, targetDir, entry.name)) {
                        throw IOException("Blocked unsafe zip entry: ${entry.name}")
                    }
                    val outFile = File(targetDir, entry.name)
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().buffered().use { out -> zis.copyTo(out) }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        marker.writeText(appVersion)
        return targetDir
    }

    internal fun isSafeZipPath(canonicalRoot: String, targetDir: File, entryName: String): Boolean {
        val resolved = File(targetDir, entryName).canonicalPath
        return resolved.startsWith(canonicalRoot)
    }
}