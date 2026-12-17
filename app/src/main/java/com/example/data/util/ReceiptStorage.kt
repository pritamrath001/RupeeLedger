package com.example.data.util

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.security.DeviceKeystoreCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Manages local receipt photos, ZIP export/import of photos, and FileProvider URIs for e-mail backup export
 * without requiring broad storage permissions.
 */
object ReceiptStorage {

    private fun receiptsDir(context: Context): File =
        File(context.filesDir, "receipts").apply { if (!exists()) mkdirs() }

    suspend fun copyPickedImageToInternal(context: Context, uri: Uri): String? =
        withContext(Dispatchers.IO) {
            try {
                val dir = receiptsDir(context)
                val dest = File(dir, "receipt_${UUID.randomUUID()}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext null
                dest.absolutePath
            } catch (_: Exception) {
                null
            }
        }

    fun resolveReceiptFile(path: String?): File? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        return if (file.exists()) file else null
    }

    fun countReceiptPhotos(context: Context): Int {
        val dir = File(context.filesDir, "receipts")
        if (!dir.exists()) return 0
        return dir.listFiles()?.count { it.isFile } ?: 0
    }

    suspend fun exportReceiptPhotosZip(context: Context, destinationUri: Uri): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val files = receiptsDir(context).listFiles()?.filter { it.isFile }.orEmpty()
                context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                    ZipOutputStream(out).use { zos ->
                        files.forEach { file ->
                            zos.putNextEntry(ZipEntry(file.name))
                            file.inputStream().use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                } ?: error("Unable to open destination file")
                files.size
            }
        }

    suspend fun importReceiptPhotosZip(context: Context, sourceUri: Uri): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = receiptsDir(context)
                val canonicalDir = dir.canonicalPath + File.separator
                var count = 0
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    ZipInputStream(input).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory) {
                                val safeName = File(entry.name).name
                                val lower = safeName.lowercase()
                                if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")) {
                                    val dest = File(dir, safeName)
                                    // Zip-slip guard
                                    if (dest.canonicalPath.startsWith(canonicalDir)) {
                                        dest.outputStream().use { out -> zis.copyTo(out) }
                                        count++
                                    }
                                }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                } ?: error("Unable to read selected ZIP archive")
                count
            }
        }

    suspend fun clearAllReceipts(context: Context) = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "receipts")
        if (dir.exists()) {
            dir.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    suspend fun createTempEmailBackupUri(
        context: Context,
        jsonContent: String,
        fileName: String
    ): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
            val file = File(exportDir, fileName)
            file.writeText(jsonContent, Charsets.UTF_8)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }

    suspend fun saveLocalAutoBackupSnapshot(
        context: Context,
        jsonContent: String
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "auto_backup").apply { if (!exists()) mkdirs() }
            // Permanently delete any legacy plaintext snapshot so zero unencrypted backup sits on disk
            File(dir, "rupeeledger_auto_backup.json").let { legacy ->
                if (legacy.exists()) runCatching { legacy.delete() }
            }
            val encryptedPayload = DeviceKeystoreCipher.encrypt(jsonContent)
            val tmp = File(dir, "rupeeledger_auto_backup.enc.tmp")
            val dest = File(dir, "rupeeledger_auto_backup.enc")
            tmp.writeText(encryptedPayload, Charsets.UTF_8)
            if (dest.exists()) dest.delete()
            tmp.renameTo(dest)
        }.getOrDefault(false)
    }
}
