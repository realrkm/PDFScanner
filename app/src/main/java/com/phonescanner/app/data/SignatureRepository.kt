package com.phonescanner.app.data

import android.content.Context
import android.graphics.Bitmap
import com.phonescanner.app.model.SavedSignature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Manages local transparent PNG signature files:
 * - Reusable signatures persisted under `filesDir/signatures`
 * - One-off temporary signatures stored under `cacheDir/signatures`
 */
class SignatureRepository(private val context: Context) {

    private val savedDir: File
        get() = File(context.filesDir, SIGNATURES_DIR_NAME)

    private val tempDir: File
        get() = File(context.cacheDir, SIGNATURES_DIR_NAME)

    /**
     * Lists all saved reusable signatures sorted newest first.
     */
    suspend fun listSavedSignatures(): List<SavedSignature> = withContext(Dispatchers.IO) {
        val dir = savedDir
        if (!dir.exists()) return@withContext emptyList()

        dir.listFiles { file -> file.isFile && file.extension.equals("png", ignoreCase = true) }
            ?.sortedWith(
                compareByDescending<File> { it.lastModified() }
                    .thenByDescending { it.name }
            )
            ?.map { file ->
                SavedSignature(
                    id = file.nameWithoutExtension,
                    file = file,
                    createdAtMillis = file.lastModified()
                )
            }
            ?: emptyList()
    }

    /**
     * Compresses [bitmap] as a transparent PNG into either the reusable signatures directory
     * (`persistForReuse == true`) or the temporary cache directory (`persistForReuse == false`).
     */
    suspend fun saveSignature(
        bitmap: Bitmap,
        persistForReuse: Boolean
    ): File = withContext(Dispatchers.IO) {
        val targetDir = (if (persistForReuse) savedDir else tempDir).apply { mkdirs() }
        val id = "sig_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
        val outFile = File(targetDir, "$id.png")

        FileOutputStream(outFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        outFile
    }

    /**
     * Deletes a saved reusable signature by its [signatureId].
     */
    suspend fun deleteSavedSignature(signatureId: String) = withContext(Dispatchers.IO) {
        val fileName = if (signatureId.endsWith(".png", ignoreCase = true)) {
            signatureId
        } else {
            "$signatureId.png"
        }
        val target = File(savedDir, fileName)
        if (target.exists() && target.isFile) {
            target.delete()
        }
    }

    companion object {
        private const val SIGNATURES_DIR_NAME = "signatures"
    }
}
