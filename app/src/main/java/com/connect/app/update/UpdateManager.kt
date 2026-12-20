package com.connect.app.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdate(
    val version: String,
    val notes: String,
    val apkUrl: String
)

object UpdateManager {
    private const val RELEASE_URL =
        "https://api.github.com/repos/a0556750456-eng/connect-android/releases/latest"

    suspend fun checkForUpdate(context: Context): AppUpdate? = withContext(Dispatchers.IO) {
        val connection = (URL(RELEASE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Connect-Android-Updater")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("לא ניתן לבדוק עדכונים כרגע (HTTP ${connection.responseCode})")
            }
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val version = json.optString("tag_name").removePrefix("v").trim()
            if (version.isBlank()) throw IllegalStateException("פרטי הגרסה החדשה אינם תקינים")
            val apk = json.getJSONArray("assets").let { assets ->
                (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull {
                        it.optString("name").equals("Connect-release.apk", ignoreCase = true)
                    }
            } ?: throw IllegalStateException("הגרסה פורסמה ללא קובץ התקנה חתום")

            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val currentVersionName = packageInfo.versionName.orEmpty()
            val currentBuild = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }

            if (!isNewerRelease(version, currentVersionName, currentBuild)) null
            else AppUpdate(version, json.optString("body"), apk.getString("browser_download_url"))
        } finally {
            connection.disconnect()
        }
    }

    private fun isNewerRelease(
        releaseTag: String,
        currentVersionName: String,
        currentBuild: Long
    ): Boolean {
        // Our published tags use "2.0.2-build.235", while versionName stays "2.0.2".
        // Compare the build suffix to Android's installed versionCode; comparing the
        // full tag as dotted semantic version incorrectly treats "2-build" as zero.
        val releaseBuild = Regex("""(?:^|-)build[.-](\\d+)$""", RegexOption.IGNORE_CASE)
            .find(releaseTag)
            ?.groupValues
            ?.getOrNull(1)
            ?.toLongOrNull()

        if (releaseBuild != null) return releaseBuild > currentBuild
        return compareVersions(releaseTag, currentVersionName) > 0
    }

    suspend fun downloadAndInstall(
        activity: ComponentActivity,
        apkUrl: String,
        onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _, _ -> }
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !activity.packageManager.canRequestPackageInstalls()
        ) {
            try {
                activity.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}")
                    )
                )
            } catch (_: android.content.ActivityNotFoundException) {
                throw IllegalStateException("לא ניתן לפתוח את הגדרת התקנת האפליקציות. יש להיכנס להגדרות Android ולאפשר ל-Connect התקנה ממקור זה")
            }
            throw IllegalStateException("נפתחה הגדרת ההרשאה. יש לאפשר ל-Connect התקנת אפליקציות ממקור זה, לחזור לאפליקציה וללחוץ שוב על התקנה")
        }

        val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val request = DownloadManager.Request(Uri.parse(apkUrl))
            .setTitle("עדכון קונקט")
            .setDescription("מוריד את גרסת קונקט החדשה")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(activity, null, "Connect-update.apk")
        val id = manager.enqueue(request)
        val startedAt = System.currentTimeMillis()
        var lastReportedPercent = -1

        while (true) {
            delay(900)
            if (System.currentTimeMillis() - startedAt > 10 * 60 * 1000L) {
                manager.remove(id)
                throw IllegalStateException("ההורדה ארכה יותר מדי זמן. בדוק את החיבור ונסה שוב.")
            }
            val query = DownloadManager.Query().setFilterById(id)
            manager.query(query).use { cursor ->
                if (!cursor.moveToFirst()) throw IllegalStateException("ההורדה לא נמצאה")
                val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                val percent = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else -1
                if (percent >= 0 && percent != lastReportedPercent) {
                    lastReportedPercent = percent
                    onProgress(percent, downloaded, total)
                }
                when (cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        onProgress(100, downloaded.coerceAtLeast(total), total)
                        val uri = manager.getUriForDownloadedFile(id)
                            ?: throw IllegalStateException("לא ניתן לפתוח את קובץ העדכון")
                        try {
                            activity.startActivity(
                                Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "application/vnd.android.package-archive")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            )
                        } catch (error: android.content.ActivityNotFoundException) {
                            throw IllegalStateException("Android לא מצא מתקין חבילות. פתח את הקובץ Connect-update.apk ממנהל הקבצים.", error)
                        }
                        return
                    }
                    DownloadManager.STATUS_FAILED -> {
                        val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                        throw IllegalStateException("ההורדה נכשלה (קוד $reason)")
                    }
                }
            }
        }
    }

    private fun compareVersions(first: String, second: String): Int {
        val a = first.split(".").map { it.toIntOrNull() ?: 0 }
        val b = second.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val difference = (a.getOrElse(i) { 0 }).compareTo(b.getOrElse(i) { 0 })
            if (difference != 0) return difference
        }
        return 0
    }
}
