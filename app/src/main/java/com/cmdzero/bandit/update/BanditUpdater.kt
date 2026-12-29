package com.cmdzero.bandit.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val currentVersionName: String,
    val currentBuildNumber: Long,
    val latestBuildNumber: Long,
    val latestTag: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val hasUpdate: Boolean
)

object BanditUpdater {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/cmdzero-julian/bandit/releases/latest"

    fun currentVersion(context: Context): Pair<String, Long> {
        val pm = context.packageManager
        val info = pm.getPackageInfo(context.packageName, 0)
        val vName = info.versionName ?: "0.2"
        val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        return vName to vCode
    }

    suspend fun checkLatestRelease(context: Context): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val (curName, curCode) = currentVersion(context)
            val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 12_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Bandit-Android/$curName")
            }
            val code = conn.responseCode
            if (code == 404) {
                return@runCatching AppUpdateInfo(
                    currentVersionName = curName,
                    currentBuildNumber = curCode,
                    latestBuildNumber = curCode,
                    latestTag = "build-$curCode",
                    releaseTitle = "No releases published yet",
                    releaseNotes = "",
                    downloadUrl = "",
                    hasUpdate = false
                )
            }
            if (code !in 200..299) {
                error("GitHub returned HTTP $code")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name", "")
            val title = json.optString("name", tag.ifBlank { "Latest Release" })
            val notes = json.optString("body", "").trim()

            val buildRegex = Regex("""(\d+)""")
            val latestBuild = buildRegex.find(tag)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L

            var apkUrl = ""
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        break
                    }
                }
            }

            AppUpdateInfo(
                currentVersionName = curName,
                currentBuildNumber = curCode,
                latestBuildNumber = latestBuild,
                latestTag = tag,
                releaseTitle = title,
                releaseNotes = notes,
                downloadUrl = apkUrl,
                hasUpdate = latestBuild > curCode && apkUrl.isNotBlank()
            )
        }
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "Bandit-update.apk")
            if (outFile.exists()) outFile.delete()

            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Bandit-Android")
            }
            if (conn.responseCode !in 200..299) {
                error("Download failed (HTTP ${conn.responseCode})")
            }
            val total = conn.contentLengthLong.coerceAtLeast(1L)
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var readTotal = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        readTotal += n
                        onProgress((readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            onProgress(1f)
            outFile
        }
    }

    fun launchInstaller(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }
}
