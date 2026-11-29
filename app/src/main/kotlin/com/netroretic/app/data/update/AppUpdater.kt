package com.netroretic.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.netroretic.app.BuildConfig
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = "",
    val size: Long = 0L
)

data class AppReleaseInfo(
    val versionName: String,
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long
)

object SemVerComparator {
    fun normalize(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+")

    fun parseParts(raw: String): List<Int> =
        normalize(raw).split(".").map { it.toIntOrNull() ?: 0 }

    /**
     * Returns true if [remoteVersion] is strictly newer than [currentVersion].
     */
    fun isNewer(remoteVersion: String, currentVersion: String): Boolean {
        val remote = parseParts(remoteVersion)
        val current = parseParts(currentVersion)
        val maxLen = maxOf(remote.size, current.size)
        for (i in 0 until maxLen) {
            val r = remote.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }
}

class GitHubUpdateManager(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build(),
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
    private val latestReleaseUrl: String = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest"
) {

    /**
     * Checks GitHub Releases for a newer version than [currentVersion].
     * Returns [AppReleaseInfo] if a newer release exists, or null if already up to date (or no releases exist yet).
     */
    suspend fun checkForUpdate(currentVersion: String = BuildConfig.VERSION_NAME): AppReleaseInfo? =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(latestReleaseUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "NetroRetic-Android/$currentVersion")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    // Repository has no published releases yet
                    return@withContext null
                }
                if (!response.isSuccessful) {
                    throw IOException("GitHub update check failed (HTTP ${response.code})")
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext null

                val dto = json.decodeFromString(GitHubReleaseDto.serializer(), body)
                if (dto.draft || dto.tagName.isBlank()) return@withContext null

                val normalizedRemote = SemVerComparator.normalize(dto.tagName)
                if (!SemVerComparator.isNewer(normalizedRemote, currentVersion)) {
                    return@withContext null
                }

                val apkAsset = dto.assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true) && it.downloadUrl.isNotBlank()
                }

                AppReleaseInfo(
                    versionName = normalizedRemote,
                    tagName = dto.tagName,
                    title = dto.name.ifBlank { "Netro Retic v$normalizedRemote" },
                    releaseNotes = dto.body.trim(),
                    releasePageUrl = dto.htmlUrl,
                    apkDownloadUrl = apkAsset?.downloadUrl,
                    apkFileName = apkAsset?.name,
                    apkSizeBytes = apkAsset?.size ?: 0L
                )
            }
        }

    /**
     * Downloads the release APK into cacheDir/updates and reports progress [0f..1f].
     */
    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val url = release.apkDownloadUrl
            ?: throw IOException("No APK asset attached to GitHub release ${release.tagName}.")

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean up any older cached APKs
        updatesDir.listFiles()?.forEach { it.delete() }

        val safeName = (release.apkFileName ?: "netro-retic-${release.versionName}.apk")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val targetFile = File(updatesDir, safeName)

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "NetroRetic-Android/${BuildConfig.VERSION_NAME}")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("APK download failed (HTTP ${response.code})")
            }
            val body = response.body ?: throw IOException("Empty APK response")
            val totalBytes = body.contentLength().takeIf { it > 0 } ?: release.apkSizeBytes

            body.byteStream().use { input ->
                targetFile.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var downloaded = 0L
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0) {
                            onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.flush()
                }
            }
        }
        onProgress(1f)
        targetFile
    }

    companion object {
        fun canInstallPackages(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.packageManager.canRequestPackageInstalls()
            } else {
                true
            }
        }

        fun openInstallPermissionSettings(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }

        fun launchApkInstaller(context: Context, apkFile: File) {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        }
    }
}
