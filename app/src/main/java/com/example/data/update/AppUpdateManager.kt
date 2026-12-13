package com.example.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.connectors.AppNetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class GithubReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val notes: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long
)

sealed interface UpdateCheckResult {
    data class UpToDate(val latest: GithubReleaseInfo?) : UpdateCheckResult
    data class UpdateAvailable(val release: GithubReleaseInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface InstallLaunchResult {
    data object InstallerOpened : InstallLaunchResult
    data object PermissionSettingsOpened : InstallLaunchResult
    data class Failed(val message: String) : InstallLaunchResult
}

class AppUpdateManager(
    private val context: Context
) {
    companion object {
        const val DEFAULT_REPO_SLUG = BuildConfig.GITHUB_REPO_SLUG
        const val DEFAULT_RELEASE_TAG = "latest-debug"
        private val SEMANTIC_VERSION_REGEX = Regex("""^[vV]?(\d+(?:\.\d+)*)(?:[-+].*)?$""")

        fun parseVersionParts(version: String): List<Int>? {
            val match = SEMANTIC_VERSION_REGEX.matchEntire(version.trim()) ?: return null
            return match.groupValues[1].split('.').mapNotNull { it.toIntOrNull() }
        }

        fun compareSemanticVersions(remoteVersion: String, currentVersion: String): Int {
            val remoteParts = parseVersionParts(remoteVersion) ?: return 0
            val currentParts = parseVersionParts(currentVersion) ?: return 0
            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r != c) return r.compareTo(c)
            }
            return 0
        }

        fun isReleaseNewer(
            remoteTag: String,
            currentVersion: String,
            remotePublishedAt: String,
            lastInstalledPublishedAt: String
        ): Boolean {
            val remoteSemVer = parseVersionParts(remoteTag)
            val currentSemVer = parseVersionParts(currentVersion)
            if (remoteSemVer != null && currentSemVer != null) {
                return compareSemanticVersions(remoteTag, currentVersion) > 0
            }
            if (remotePublishedAt.isNotBlank()) {
                return lastInstalledPublishedAt.isBlank() || remotePublishedAt != lastInstalledPublishedAt
            }
            return remoteTag.isNotBlank() && !remoteTag.equals(currentVersion, ignoreCase = true)
        }

        fun resolveEffectiveRepoSlug(repoSlug: String? = null): String {
            val candidate = repoSlug.orEmpty().trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .trim('/')
            return if (candidate.contains('/') && candidate.length >= 3) {
                candidate
            } else {
                DEFAULT_REPO_SLUG
            }
        }
    }

    private val apiClient get() = AppNetworkClient.fastApiClient

    private val downloadClient get() = AppNetworkClient.downloadClient

    suspend fun checkForUpdate(
        repoSlug: String = DEFAULT_REPO_SLUG,
        lastInstalledPublishedAt: String
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanSlug = resolveEffectiveRepoSlug(repoSlug)

        try {
            val latestJson = fetchReleaseJson("https://api.github.com/repos/$cleanSlug/releases/latest")
                ?: fetchReleaseJson("https://api.github.com/repos/$cleanSlug/releases/tags/$DEFAULT_RELEASE_TAG")
                ?: fetchFirstReleaseFromList("https://api.github.com/repos/$cleanSlug/releases?per_page=1")

            if (latestJson == null) {
                return@withContext UpdateCheckResult.UpToDate(null)
            }

            val release = parseReleaseJson(latestJson)
            val isNewer = isReleaseNewer(
                remoteTag = release.tagName,
                currentVersion = BuildConfig.VERSION_NAME,
                remotePublishedAt = release.publishedAt,
                lastInstalledPublishedAt = lastInstalledPublishedAt
            )

            if (isNewer) {
                UpdateCheckResult.UpdateAvailable(release)
            } else {
                UpdateCheckResult.UpToDate(release)
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(
                e.localizedMessage ?: "اپڈیٹ چیک کرتے وقت نیٹ ورک خرابی پیش آئی"
            )
        }
    }

    suspend fun downloadApk(
        apkUrl: String,
        fileName: String?,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeName = (fileName?.takeIf { it.endsWith(".apk", ignoreCase = true) }
                ?: "AlBaheth_update.apk")
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val targetFile = File(updatesDir, safeName)

            val request = Request.Builder()
                .url(apkUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "AlBaheth-Android/${BuildConfig.VERSION_NAME}")
                .build()

            downloadClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("APK ڈاؤن لوڈ ناکام (HTTP ${response.code})")
                }
                val body = response.body ?: throw IllegalStateException("APK فائل خالی موصول ہوئی")
                val totalBytes = body.contentLength()
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var read = input.read(buffer)
                        while (read != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            }
                            read = input.read(buffer)
                        }
                        output.flush()
                    }
                }
                onProgress(1f)
            }
            targetFile
        }
    }

    fun installApk(apkFile: File): InstallLaunchResult {
        return try {
            if (!apkFile.exists()) {
                return InstallLaunchResult.Failed("ڈاؤن لوڈ شدہ APK فائل موجود نہیں ہے")
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(permIntent)
                return InstallLaunchResult.PermissionSettingsOpened
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.InstallerOpened
        } catch (e: Exception) {
            InstallLaunchResult.Failed(e.localizedMessage ?: "APK انسٹالر کھولنے میں دشواری پیش آئی")
        }
    }

    private fun fetchReleaseJson(url: String): JSONObject? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AlBaheth-Android/${BuildConfig.VERSION_NAME}")
            .build()
        apiClient.newCall(req).execute().use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) {
                throw IllegalStateException("GitHub API خرابی (HTTP ${resp.code})")
            }
            val text = resp.body?.string().orEmpty()
            return if (text.isBlank()) null else JSONObject(text)
        }
    }

    private fun fetchFirstReleaseFromList(url: String): JSONObject? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AlBaheth-Android/${BuildConfig.VERSION_NAME}")
            .build()
        apiClient.newCall(req).execute().use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) {
                throw IllegalStateException("GitHub Releases خرابی (HTTP ${resp.code})")
            }
            val text = resp.body?.string().orEmpty()
            if (text.isBlank()) return null
            val arr = JSONArray(text)
            return if (arr.length() > 0) arr.optJSONObject(0) else null
        }
    }

    private fun parseReleaseJson(obj: JSONObject): GithubReleaseInfo {
        val assets = obj.optJSONArray("assets") ?: JSONArray()
        var apkUrl: String? = null
        var apkName: String? = null
        var apkSize = 0L

        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            if (name.endsWith(".apk", ignoreCase = true)) {
                apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                apkName = name
                apkSize = asset.optLong("size", 0L)
                break
            }
        }

        return GithubReleaseInfo(
            tagName = obj.optString("tag_name").ifBlank { obj.optString("name") },
            releaseName = obj.optString("name").ifBlank { obj.optString("tag_name") },
            notes = obj.optString("body").trim(),
            publishedAt = obj.optString("published_at"),
            htmlUrl = obj.optString("html_url"),
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize
        )
    }
}
