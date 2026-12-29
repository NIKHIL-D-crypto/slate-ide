package dev.slate.bridge

import android.net.Uri
import android.provider.DocumentsContract

data class TermuxFileLocation(
    val filePath: String,
    val workDir: String
)

object TermuxPathResolver {
    const val TERMUX_AUTHORITY = "com.termux.documents"
    private const val TERMUX_HOME_PREFIX = "/data/data/com.termux/files/home/"

    fun resolve(uri: Uri): Result<TermuxFileLocation> {
        val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
        return resolveDocId(uri.authority, docId)
    }

    internal fun resolveDocId(authority: String?, documentId: String?): Result<TermuxFileLocation> {
        if (authority != TERMUX_AUTHORITY) {
            return Result.failure(
                IllegalArgumentException("Save the file under Termux (~/projects), not shared storage.")
            )
        }
        val path = documentId?.trim()
        if (path.isNullOrEmpty() || !path.startsWith(TERMUX_HOME_PREFIX)) {
            return Result.failure(
                IllegalArgumentException("File must be inside Termux home ($TERMUX_HOME_PREFIX).")
            )
        }
        if (path.contains('\u0000') || path.split('/').any { it == ".." }) {
            return Result.failure(IllegalArgumentException("Invalid file path."))
        }
        val workDir = path.substringBeforeLast('/')
        return Result.success(TermuxFileLocation(filePath = path, workDir = workDir))
    }
}
