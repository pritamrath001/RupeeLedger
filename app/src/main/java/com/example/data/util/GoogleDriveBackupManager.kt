package com.example.data.util

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

sealed class DriveAuthOutcome {
    data class Token(val accessToken: String) : DriveAuthOutcome()
    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthOutcome()
    data class Error(val message: String) : DriveAuthOutcome()
}

data class DriveBackupUploadResult(
    val fileId: String,
    val fileName: String,
    val updatedExisting: Boolean
)

data class DriveBackupDownloadResult(
    val fileId: String,
    val fileName: String,
    val modifiedTime: String,
    val jsonContent: String
)

object GoogleDriveBackupManager {

    const val DRIVE_FILE_SCOPE_URI = "https://www.googleapis.com/auth/drive.file"
    const val BACKUP_FILE_NAME = "RupeeLedger_Drive_Backup.json"

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    suspend fun authorizeDrive(activity: Activity): DriveAuthOutcome {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE_URI)))
                .build()
            val result = Identity.getAuthorizationClient(activity)
                .authorize(request)
                .await()
            val pendingIntent = result.pendingIntent
            if (result.hasResolution() && pendingIntent != null) {
                DriveAuthOutcome.NeedsResolution(pendingIntent)
            } else {
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    DriveAuthOutcome.Token(token)
                } else {
                    DriveAuthOutcome.Error("Google Drive authorization returned no access token.")
                }
            }
        } catch (err: Exception) {
            DriveAuthOutcome.Error(err.localizedMessage ?: "Google Drive authorization failed.")
        }
    }

    fun extractAccessTokenFromIntent(context: Context, intent: Intent?): Result<String> = runCatching {
        val result = Identity.getAuthorizationClient(context)
            .getAuthorizationResultFromIntent(intent)
        result.accessToken?.takeIf { it.isNotBlank() }
            ?: error("Google Drive access token missing after sign-in.")
    }

    suspend fun uploadBackupJson(
        accessToken: String,
        jsonPayload: String
    ): Result<DriveBackupUploadResult> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = findLatestBackupFile(accessToken)
            if (existing != null) {
                val patchUrl = "https://www.googleapis.com/upload/drive/v3/files/${existing.fileId}?uploadType=media"
                val request = Request.Builder()
                    .url(patchUrl)
                    .addHeader("Authorization", "Bearer $accessToken")
                    .patch(jsonPayload.toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(request).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("Google Drive upload failed (${resp.code}): ${extractApiError(bodyStr)}")
                    }
                    DriveBackupUploadResult(
                        fileId = existing.fileId,
                        fileName = BACKUP_FILE_NAME,
                        updatedExisting = true
                    )
                }
            } else {
                val metadata = JSONObject().apply {
                    put("name", BACKUP_FILE_NAME)
                    put("mimeType", "application/json")
                    put(
                        "description",
                        "RupeeLedger backup (accounts, double-entry transactions, categories, budgets, recurring & Khata Book)"
                    )
                }.toString()

                val multipartBody = MultipartBody.Builder()
                    .setType("multipart/related".toMediaType())
                    .addPart(metadata.toRequestBody(jsonMediaType))
                    .addPart(jsonPayload.toRequestBody(jsonMediaType))
                    .build()

                val request = Request.Builder()
                    .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .post(multipartBody)
                    .build()

                httpClient.newCall(request).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("Google Drive create failed (${resp.code}): ${extractApiError(bodyStr)}")
                    }
                    val parsed = JSONObject(bodyStr)
                    DriveBackupUploadResult(
                        fileId = parsed.optString("id"),
                        fileName = parsed.optString("name", BACKUP_FILE_NAME),
                        updatedExisting = false
                    )
                }
            }
        }
    }

    suspend fun downloadLatestBackupJson(
        accessToken: String
    ): Result<DriveBackupDownloadResult> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = findLatestBackupFile(accessToken)
                ?: error("No RupeeLedger backup file found in your Google Drive yet.")
            val mediaUrl = "https://www.googleapis.com/drive/v3/files/${existing.fileId}?alt=media"
            val request = Request.Builder()
                .url(mediaUrl)
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(request).execute().use { resp ->
                val content = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("Google Drive download failed (${resp.code}): ${extractApiError(content)}")
                }
                if (content.isBlank()) {
                    error("Google Drive backup file is empty.")
                }
                DriveBackupDownloadResult(
                    fileId = existing.fileId,
                    fileName = existing.fileName,
                    modifiedTime = existing.modifiedTime,
                    jsonContent = content
                )
            }
        }
    }

    private data class DriveFileMeta(
        val fileId: String,
        val fileName: String,
        val modifiedTime: String
    )

    private fun findLatestBackupFile(accessToken: String): DriveFileMeta? {
        val rawQuery = "name = '$BACKUP_FILE_NAME' and trashed = false"
        val encodedQ = URLEncoder.encode(rawQuery, "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files" +
            "?q=$encodedQ" +
            "&orderBy=modifiedTime%20desc" +
            "&pageSize=5" +
            "&fields=files(id,name,modifiedTime)"
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(request).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("Google Drive query failed (${resp.code}): ${extractApiError(bodyStr)}")
            }
            val root = JSONObject(bodyStr)
            val files = root.optJSONArray("files") ?: return null
            if (files.length() == 0) return null
            val first = files.getJSONObject(0)
            return DriveFileMeta(
                fileId = first.optString("id"),
                fileName = first.optString("name", BACKUP_FILE_NAME),
                modifiedTime = first.optString("modifiedTime")
            )
        }
    }

    private fun extractApiError(rawBody: String): String {
        if (rawBody.isBlank()) return "Unknown error"
        return runCatching {
            val obj = JSONObject(rawBody)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() } ?: rawBody.take(160)
        }.getOrDefault(rawBody.take(160))
    }
}
