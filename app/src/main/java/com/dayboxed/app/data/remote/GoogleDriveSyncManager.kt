package com.dayboxed.app.data.remote

import android.accounts.Account
import android.content.Context
import android.content.Intent
import android.util.Log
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
import java.time.LocalDate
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

private data class DriveBackupFileDto(
    val app: String? = null,
    val version: Int? = null,
    val exportedAt: Long? = null,
    val profiles: List<BackupProfileDto?>? = null,
    val entries: List<BackupEntryDto?>? = null
)

private data class BackupProfileDto(
    val id: String? = null,
    val name: String? = null,
    val createdAt: Long? = null,
    val dailyTrackers: List<BackupTrackerDto?>? = null
)

private data class BackupTrackerDto(
    val id: String? = null,
    val name: String? = null
)

private data class BackupEntryDto(
    val profileId: String? = null,
    val date: String? = null,
    val note: String? = null,
    val rating: Float? = null,
    val createdAt: Long? = null,
    val updatedAt: Long? = null,
    val status: String? = null,
    val trackerValues: Map<String, Boolean>? = null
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
        private const val TAG = "GoogleDriveSync"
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
            Log.w(TAG, "Google Drive upload requires renewed authorization.", recoverable)
            recoverable.intent?.let { DriveSyncResult.AuthNeeded(it) }
                ?: DriveSyncResult.Error("Google Drive permission required.")
        } catch (e: Exception) {
            Log.e(TAG, "Google Drive upload failed.", e)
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
                    Log.e(TAG, "Google Drive download failed with HTTP ${response.code}.")
                    return@withContext DriveSyncResult.Error("Restore failed (HTTP ${response.code}).") to null
                }
                val body = response.body?.string().orEmpty()
                val file = gson.fromJson(body, DriveBackupFileDto::class.java)
                    ?: return@withContext DriveSyncResult.Error("The Google Drive backup is empty or invalid.") to null
                if (file.app != "DayBoxed") {
                    return@withContext DriveSyncResult.Error("The selected Google Drive file is not a DayBoxed backup.") to null
                }
                if (file.version != null && file.version > 3) {
                    return@withContext DriveSyncResult.Error(
                        "This backup uses an unsupported newer format (version ${file.version})."
                    ) to null
                }
                if (file.entries == null && file.profiles == null) {
                    return@withContext DriveSyncResult.Error("The DayBoxed backup does not contain profile or entry data.") to null
                }
                val payload = file.toBackupPayload()
                val restored = payload.entries.orEmpty()
                DriveSyncResult.Success(
                    restored.size,
                    "Backup restored."
                ) to payload
            }
        } catch (recoverable: UserRecoverableAuthException) {
            Log.w(TAG, "Google Drive restore requires renewed authorization.", recoverable)
            val res = recoverable.intent?.let { DriveSyncResult.AuthNeeded(it) }
                ?: DriveSyncResult.Error("Google Drive permission required.")
            res to null
        } catch (e: Exception) {
            Log.e(TAG, "Google Drive restore failed.", e)
            DriveSyncResult.Error(e.localizedMessage ?: "Unexpected Google Drive restore error.") to null
        }
    }

    private fun findDayBoxedFolderId(token: String): String? {
        val q = "mimeType='application/vnd.google-apps.folder' and name='$FOLDER_NAME' and trashed=false"
        val encodedQ = URLEncoder.encode(q, "UTF-8")
        val request = Request.Builder()
            .url(
                "$DRIVE_API_BASE?q=$encodedQ&orderBy=modifiedTime%20desc&pageSize=10" +
                    "&fields=files(id,name,modifiedTime)&spaces=drive"
            )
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
            .url(
                "$DRIVE_API_BASE?q=$encodedQ&orderBy=modifiedTime%20desc&pageSize=10" +
                    "&fields=files(id,name,modifiedTime)&spaces=drive"
            )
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

private fun DriveBackupFileDto.toBackupPayload(): DriveBackupPayload {
    val timestamp = exportedAt ?: System.currentTimeMillis()
    val restoredProfiles = profiles.orEmpty().mapIndexed { index, profile ->
        requireNotNull(profile) { "Backup profile at index $index is null." }
        val id = profile.id?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Backup profile at index $index has no ID.")
        BackupProfile(
            id = id,
            name = profile.name?.takeIf { it.isNotBlank() } ?: id,
            createdAt = profile.createdAt ?: timestamp,
            dailyTrackers = profile.dailyTrackers?.mapIndexed { trackerIndex, tracker ->
                requireNotNull(tracker) {
                    "Tracker $trackerIndex in profile '$id' is null."
                }
                DailyTracker(
                    id = tracker.id?.takeIf { it.isNotBlank() }
                        ?: throw IllegalArgumentException(
                            "Tracker $trackerIndex in profile '$id' has no ID."
                        ),
                    name = tracker.name.orEmpty()
                )
            }
        )
    }
    val restoredEntries = entries.orEmpty().mapIndexed { index, entry ->
        requireNotNull(entry) { "Backup entry at index $index is null." }
        val date = entry.date?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Backup entry at index $index has no date.")
        LocalDate.parse(date)
        val status = if (entry.status == "planned") "planned" else "logged"
        val createdAt = entry.createdAt ?: timestamp
        DiaryEntry(
            profileId = entry.profileId?.takeIf { it.isNotBlank() } ?: "personal",
            date = date,
            note = entry.note.orEmpty(),
            rating = if (status == "planned") {
                0f
            } else {
                (entry.rating ?: 0.5f).coerceIn(0.5f, 5f)
            },
            createdAt = createdAt,
            updatedAt = entry.updatedAt ?: createdAt,
            status = status,
            trackerValues = entry.trackerValues.orEmpty()
        )
    }

    return DriveBackupPayload(
        app = app ?: "DayBoxed",
        version = version ?: 1,
        exportedAt = timestamp,
        profiles = restoredProfiles,
        entries = restoredEntries
    )
}
