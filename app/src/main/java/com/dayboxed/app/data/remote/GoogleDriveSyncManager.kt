package com.dayboxed.app.data.remote

import android.content.Context
import android.content.Intent
import android.accounts.Account
import com.dayboxed.app.data.local.DiaryEntry
import com.dayboxed.app.data.local.ProfileEntity
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DriveBackupPayload(
    val app: String = "DayBoxed",
    val version: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val profiles: List<ProfileEntity> = ProfileEntity.DEFAULTS,
    val entries: List<DiaryEntry> = emptyList()
)

sealed class DriveSyncResult {
    data class Success(val count: Int, val message: String) : DriveSyncResult()
    data class AuthNeeded(val recoveryIntent: Intent) : DriveSyncResult()
    data class Error(val message: String) : DriveSyncResult()
    data class NoBackup(val message: String) : DriveSyncResult()
}

/**
 * Syncs DayBoxed logs to a visible "My Diaries" folder in the user's Google Drive
 * using Drive REST API v3 with the minimal `drive.file` scope.
 */
class GoogleDriveSyncManager(private val context: Context) {

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        const val FOLDER_NAME = "My Diaries"
        const val BACKUP_FILE_NAME = "dayboxed_backup.json"
        private const val DRIVE_API_BASE = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3/files"
    }

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    fun getSignInClient(): GoogleSignInClient {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(DRIVE_FILE_SCOPE))
            .build()
        return GoogleSignIn.getClient(context, gso)
    }

    fun getLastSignedInAccount(): GoogleSignInAccount? {
        val account = GoogleSignIn.getLastSignedInAccount(context)
        return if (account != null && GoogleSignIn.hasPermissions(account, Scope(DRIVE_FILE_SCOPE))) {
            account
        } else {
            null
        }
    }

    suspend fun uploadBackup(
        entries: List<DiaryEntry>,
        profiles: List<ProfileEntity>
    ): DriveSyncResult = withContext(Dispatchers.IO) {
        val account = getLastSignedInAccount()
            ?: return@withContext DriveSyncResult.Error("Sign in with Gmail first to back up to Google Drive.")

        val androidAccount = account.account
            ?: return@withContext DriveSyncResult.Error("Unable to read Google account details.")

        try {
            val ok = withTokenRetry(androidAccount) { token ->
                val folderId = findOrCreateMyDiariesFolder(token) ?: return@withTokenRetry false
                val existingFileId = findBackupFileId(token, folderId)
                val payloadJson = gson.toJson(
                    DriveBackupPayload(profiles = profiles, entries = entries)
                )
                if (existingFileId == null) {
                    createMultipartBackupFile(token, folderId, payloadJson)
                } else {
                    updateBackupFile(token, existingFileId, payloadJson)
                }
            }

            if (ok) {
                DriveSyncResult.Success(entries.size, "Backed up ${entries.size} entries to My Diaries.")
            } else {
                DriveSyncResult.Error("Drive upload failed. Check your connection and try again.")
            }
        } catch (recoverable: UserRecoverableAuthException) {
            recoverable.intent?.let { DriveSyncResult.AuthNeeded(it) }
                ?: DriveSyncResult.Error("Google Drive permission required.")
        } catch (e: Exception) {
            DriveSyncResult.Error(e.localizedMessage ?: "Unexpected Google Drive backup error.")
        }
    }

    suspend fun downloadBackup(): Pair<DriveSyncResult, DriveBackupPayload?> = withContext(Dispatchers.IO) {
        val account = getLastSignedInAccount()
            ?: return@withContext DriveSyncResult.Error("Sign in with Gmail first to restore from Drive.") to null

        val androidAccount = account.account
            ?: return@withContext DriveSyncResult.Error("Unable to read Google account details.") to null

        try {
            val payload = withTokenRetry(androidAccount) { token ->
                val folderId = findMyDiariesFolderId(token) ?: return@withTokenRetry null
                val fileId = findBackupFileId(token, folderId) ?: return@withTokenRetry null
                val request = Request.Builder()
                    .url("$DRIVE_API_BASE/$fileId?alt=media")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    checkUnauthorized(response.code)
                    if (!response.isSuccessful) throw IOException("Restore failed (HTTP ${response.code}).")
                    parseBackupPayload(response.body?.string().orEmpty())
                }
            }
            if (payload == null) {
                return@withContext DriveSyncResult.NoBackup(
                    "No backup file exists in '$FOLDER_NAME' yet."
                ) to null
            }
            DriveSyncResult.Success(
                payload.entries.size,
                "Restored ${payload.entries.size} entries from My Diaries."
            ) to payload
        } catch (recoverable: UserRecoverableAuthException) {
            val res = recoverable.intent?.let { DriveSyncResult.AuthNeeded(it) }
                ?: DriveSyncResult.Error("Google Drive permission required.")
            res to null
        } catch (e: Exception) {
            DriveSyncResult.Error(e.localizedMessage ?: "Unexpected Google Drive restore error.") to null
        }
    }

    private fun findMyDiariesFolderId(token: String): String? {
        val q = "mimeType='application/vnd.google-apps.folder' and name='$FOLDER_NAME' and trashed=false"
        val encodedQ = URLEncoder.encode(q, "UTF-8")
        val request = Request.Builder()
            .url("$DRIVE_API_BASE?q=$encodedQ&fields=files(id,name)&spaces=drive")
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            checkUnauthorized(response.code)
            if (!response.isSuccessful) throw IOException("Drive folder lookup failed (HTTP ${response.code}).")
            val json = JSONObject(response.body?.string().orEmpty())
            val files = json.optJSONArray("files") ?: return null
            return if (files.length() > 0) files.getJSONObject(0).optString("id") else null
        }
    }

    private fun findOrCreateMyDiariesFolder(token: String): String? {
        findMyDiariesFolderId(token)?.let { return it }

        val metadata = JSONObject().apply {
            put("name", FOLDER_NAME)
            put("mimeType", "application/vnd.google-apps.folder")
        }
        val request = Request.Builder()
            .url("$DRIVE_API_BASE?fields=id")
            .header("Authorization", "Bearer $token")
            .post(metadata.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            checkUnauthorized(response.code)
            if (!response.isSuccessful) throw IOException("Drive folder creation failed (HTTP ${response.code}).")
            val json = JSONObject(response.body?.string().orEmpty())
            return json.optString("id").takeIf { it.isNotBlank() }
        }
    }

    private fun findBackupFileId(token: String, folderId: String): String? {
        val q = "'$folderId' in parents and name='$BACKUP_FILE_NAME' and trashed=false"
        val encodedQ = URLEncoder.encode(q, "UTF-8")
        val request = Request.Builder()
            .url("$DRIVE_API_BASE?q=$encodedQ&fields=files(id,name)&spaces=drive")
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            checkUnauthorized(response.code)
            if (!response.isSuccessful) throw IOException("Drive backup lookup failed (HTTP ${response.code}).")
            val json = JSONObject(response.body?.string().orEmpty())
            val files = json.optJSONArray("files") ?: return null
            return if (files.length() > 0) files.getJSONObject(0).optString("id") else null
        }
    }

    private fun createMultipartBackupFile(token: String, folderId: String, payloadJson: String): Boolean {
        val boundary = "dayboxed_boundary_${System.currentTimeMillis()}"
        val metadata = JSONObject().apply {
            put("name", BACKUP_FILE_NAME)
            put("mimeType", "application/json")
            put("parents", org.json.JSONArray().put(folderId))
        }

        val multipartBody = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata.toString())
            append("\r\n--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(payloadJson)
            append("\r\n--$boundary--")
        }

        val request = Request.Builder()
            .url("$DRIVE_UPLOAD_BASE?uploadType=multipart&fields=id")
            .header("Authorization", "Bearer $token")
            .post(multipartBody.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use {
            checkUnauthorized(it.code)
            return it.isSuccessful
        }
    }

    private fun updateBackupFile(token: String, fileId: String, payloadJson: String): Boolean {
        val request = Request.Builder()
            .url("$DRIVE_UPLOAD_BASE/$fileId?uploadType=media")
            .header("Authorization", "Bearer $token")
            .patch(payloadJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use {
            checkUnauthorized(it.code)
            return it.isSuccessful
        }
    }

    private fun <T> withTokenRetry(account: Account, request: (String) -> T): T {
        var token = GoogleAuthUtil.getToken(context, account, "oauth2:$DRIVE_FILE_SCOPE")
        return try {
            request(token)
        } catch (_: UnauthorizedException) {
            GoogleAuthUtil.clearToken(context, token)
            token = GoogleAuthUtil.getToken(context, account, "oauth2:$DRIVE_FILE_SCOPE")
            request(token)
        }
    }

    private fun checkUnauthorized(code: Int) {
        if (code == 401) throw UnauthorizedException()
    }

    private fun parseBackupPayload(json: String): DriveBackupPayload {
        val root = JsonParser.parseString(json).asJsonObject
        val rawEntries = root.getAsJsonArray("entries")
        val entries = rawEntries?.map { element ->
            val entry = element.asJsonObject
            if (!entry.has("profileId") || entry.get("profileId").isJsonNull) {
                entry.addProperty("profileId", ProfileEntity.ID_PERSONAL)
            }
            gson.fromJson(entry, DiaryEntry::class.java)
        }.orEmpty()
        val profiles = if (!root.has("profiles") || root.get("profiles").isJsonNull) {
            ProfileEntity.DEFAULTS
        } else {
            gson.fromJson(
                root.getAsJsonArray("profiles"),
                Array<ProfileEntity>::class.java
            ).toList()
        }
        return DriveBackupPayload(
            app = root.get("app")?.asString ?: "DayBoxed",
            version = root.get("version")?.asInt ?: 1,
            exportedAt = root.get("exportedAt")?.asLong ?: 0L,
            profiles = profiles,
            entries = entries
        )
    }

    private class UnauthorizedException : IOException("Drive token expired.")
}
