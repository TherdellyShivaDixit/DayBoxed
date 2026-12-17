package com.dayboxed.app.data.remote

import android.accounts.Account
import android.content.Context
import android.content.Intent
import com.dayboxed.app.data.local.DailyTracker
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DriveBackupPayload(
    val app: String = "DayBoxed",
    val version: Int = 3,
    val exportedAt: Long = System.currentTimeMillis(),
    val profiles: List<BackupProfile> = emptyList(),
    val entries: List<DiaryEntry> = emptyList()
)

data class BackupProfile(
    val id: String,
    val name: String,
    val createdAt: Long,
    val dailyTrackers: List<DailyTracker>? = null
)

sealed class DriveSyncResult {
    data class Success(val count: Int, val message: String) : DriveSyncResult()
    data class AuthNeeded(val recoveryIntent: Intent) : DriveSyncResult()
    data object NoBackup : DriveSyncResult()
    data class Error(val message: String) : DriveSyncResult()
}

/**
 * Syncs DayBoxed logs to a dedicated "DayBoxed" folder in the user's own Google Drive
 * using Drive REST API v3 with the minimal `drive.file` scope.
 *
 * Sign-in and uploads are opt-in (Settings-triggered). All data stays local-first;
 * sync is batched in the background when connectivity returns.
 */
class GoogleDriveSyncManager(private val context: Context) {

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        const val FOLDER_NAME = "DayBoxed"
        const val BACKUP_FILE_NAME = "dayboxed_backup.json"
        private const val DRIVE_API_BASE = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3/files"
    }

    private val gson: Gson = GsonBuilder()
        .setPrettyPrinting()
        .create()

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

    private fun accountIsValid(account: GoogleSignInAccount?): Boolean =
        account != null &&
            GoogleSignIn.hasPermissions(account, Scope(DRIVE_FILE_SCOPE)) &&
            account.account != null

    private fun refreshToken(account: Account): String =
        GoogleAuthUtil.getToken(context, account, "oauth2:$DRIVE_FILE_SCOPE")

    suspend fun uploadBackup(
        entries: List<DiaryEntry>,
        profiles: List<ProfileEntity>
    ): DriveSyncResult = withContext(Dispatchers.IO) {
        val account = getLastSignedInAccount()
            ?: return@withContext DriveSyncResult.Error("Sign in with Gmail first to back up to Google Drive.")

        val androidAccount = account.account
            ?: return@withContext DriveSyncResult.Error("Unable to read Google account details.")

        try {
            var token = refreshToken(androidAccount)
            val folderId = findOrCreateDayBoxedFolder(token)
                ?: return@withContext DriveSyncResult.Error("Could not access or create '$FOLDER_NAME' folder.")

            val existingFileId = findBackupFileId(token, folderId)
            val payload = DriveBackupPayload(
                profiles = profiles.map { profile ->
                    BackupProfile(
                        id = profile.id,
                        name = profile.name,
                        createdAt = profile.createdAt,
                        dailyTrackers = profile.dailyTrackers
                    )
                },
                entries = entries
            )
            val payloadJson = gson.toJson(payload)

            val ok = if (existingFileId == null) {
                createMultipartBackupFile(token, folderId, payloadJson)
            } else {
                updateBackupFile(token, existingFileId, payloadJson)
            }

            if (ok) {
                DriveSyncResult.Success(
                    entries.size,
                    "Backup synced."
                )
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
            val token = refreshToken(androidAccount)
            val folderId = findDayBoxedFolderId(token)
                ?: return@withContext DriveSyncResult.NoBackup to null

            val fileId = findBackupFileId(token, folderId)
                ?: return@withContext DriveSyncResult.NoBackup to null

            val request = Request.Builder()
                .url("$DRIVE_API_BASE/$fileId?alt=media")
                .header("Authorization", "Bearer $token")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext DriveSyncResult.Error("Restore failed (HTTP ${response.code}).") to null
                }
                val body = response.body?.string().orEmpty()
                val payload = gson.fromJson(body, DriveBackupPayload::class.java)
                    ?: return@withContext DriveSyncResult.Error("The Google Drive backup is empty or invalid.") to null
                val restored = payload.entries.orEmpty()
                DriveSyncResult.Success(
                    restored.size,
                    "Backup restored."
                ) to payload
            }
        } catch (recoverable: UserRecoverableAuthException) {
            val res = recoverable.intent?.let { DriveSyncResult.AuthNeeded(it) }
                ?: DriveSyncResult.Error("Google Drive permission required.")
            res to null
        } catch (e: Exception) {
            DriveSyncResult.Error(e.localizedMessage ?: "Unexpected Google Drive restore error.") to null
        }
    }

    private fun findDayBoxedFolderId(token: String): String? {
        val q = "mimeType='application/vnd.google-apps.folder' and name='$FOLDER_NAME' and trashed=false"
        val encodedQ = URLEncoder.encode(q, "UTF-8")
        val request = Request.Builder()
            .url("$DRIVE_API_BASE?q=$encodedQ&fields=files(id,name)&spaces=drive")
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw java.io.IOException("Google Drive folder lookup failed (HTTP ${response.code}).")
            }
            val json = JSONObject(response.body?.string().orEmpty())
            val files = json.optJSONArray("files") ?: return null
            return if (files.length() > 0) files.getJSONObject(0).optString("id") else null
        }
    }

    private fun findOrCreateDayBoxedFolder(token: String): String? {
        findDayBoxedFolderId(token)?.let { return it }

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
            if (!response.isSuccessful) {
                throw java.io.IOException("Google Drive backup lookup failed (HTTP ${response.code}).")
            }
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
            if (!response.isSuccessful) {
                throw java.io.IOException("Google Drive backup lookup failed (HTTP ${response.code}).")
            }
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

        httpClient.newCall(request).execute().use { return it.isSuccessful }
    }

    private fun updateBackupFile(token: String, fileId: String, payloadJson: String): Boolean {
        val request = Request.Builder()
            .url("$DRIVE_UPLOAD_BASE/$fileId?uploadType=media")
            .header("Authorization", "Bearer $token")
            .patch(payloadJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { return it.isSuccessful }
    }
}
