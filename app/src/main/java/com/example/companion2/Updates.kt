package com.example.companion2

import android.content.Context
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import android.content.Intent
import android.provider.Settings as AndroidSettings
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

// Is there a newer VECTOR? Once a day (or on demand) it asks GitHub for the latest release's
// version number and APK asset (nothing about you is sent), and Settings → Device lets you
// download and install it directly over this version.
const val RELEASES_API = "https://api.github.com/repos/PhysicsVectorAI26/VECTOR-AI/releases/latest"
const val RELEASES_PAGE = "https://github.com/PhysicsVectorAI26/VECTOR-AI/releases/latest"

class Updates(private val settings: Settings, private val installed: String) {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.MINUTES)
        .build()

    sealed class CheckResult {
        data class Available(val version: String, val apkUrl: String) : CheckResult()
        data class UpToDate(val version: String) : CheckResult()
        data class Failed(val message: String) : CheckResult()
    }

    data class ReleaseInfo(val version: String, val apkUrl: String, val notes: String = "")

    // The newer version that's out, or null if this one is the latest (or it hasn't checked yet)
    fun available(): String? = settings.latestVersion.takeIf { isNewer(it, installed) }

    // At most once a day; call from a background thread
    fun checkIfDue(now: Long = System.currentTimeMillis()): CheckResult? {
        if (!settings.updateCheck || now - settings.lastUpdateCheck < 24 * 3_600_000L) return null
        return checkNow(now)
    }

    // Checks GitHub immediately (ignoring the 24-hour cooldown); call from a background thread
    fun checkNow(now: Long = System.currentTimeMillis()): CheckResult {
        return try {
            val request = Request.Builder().url(RELEASES_API)
                .header("Accept", "application/vnd.github+json")
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "VECTOR-app")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return CheckResult.Failed("GitHub returned HTTP ${response.code}")
                }
                val info = parseRelease(response.body?.string().orEmpty())
                    ?: return CheckResult.Failed("No valid release version found")
                settings.lastUpdateCheck = now
                settings.latestVersion = info.version
                settings.latestApkUrl = info.apkUrl
                settings.latestReleaseNotes = info.notes
                if (isNewer(info.version, installed)) {
                    CheckResult.Available(info.version, info.apkUrl)
                } else {
                    CheckResult.UpToDate(installed)
                }
            }
        } catch (e: Exception) {
            Log.w("VECTOR", "Couldn't check for updates", e)
            CheckResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    // Downloads the release APK into cacheDir/updates/ and returns the file; call from a background thread
    fun downloadApk(
        context: Context,
        apkUrl: String,
        version: String,
        onProgress: (Int) -> Unit = {}
    ): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "VECTOR-$version.apk")
        // Remove older cached APKs so repeated updates don't fill the phone
        dir.listFiles()?.forEach { if (it != target) it.delete() }
        if (target.exists() && target.length() > 0L) {
            onProgress(100)
            return target
        }

        val part = File(dir, "VECTOR-$version.apk.part")
        part.delete()
        val request = Request.Builder().url(apkUrl)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", "VECTOR-app")
            .build()
        downloadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("Download failed (HTTP ${response.code})")
            val body = response.body ?: throw IllegalStateException("Empty APK response")
            val total = body.contentLength()
            var readTotal = 0L
            var lastPct = -1
            body.byteStream().use { input ->
                FileOutputStream(part).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        readTotal += n
                        if (total > 0L) {
                            val pct = ((readTotal * 100L) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        } else if (lastPct != -1) {
                            lastPct = -1
                            onProgress(-1)
                        }
                    }
                    output.flush()
                }
            }
        }
        if (!part.renameTo(target)) {
            part.copyTo(target, overwrite = true)
            part.delete()
        }
        onProgress(100)
        return target
    }

    companion object {
        fun canInstallPackages(context: Context): Boolean =
            context.packageManager.canRequestPackageInstalls()

        fun installSettingsIntent(context: Context): Intent = Intent(
            AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            "package:${context.packageName}".toUri()
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun installIntent(context: Context, apkFile: File): Intent {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            return Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        fun parseRelease(json: String): ReleaseInfo? {
            if (json.isBlank()) return null
            val root = JSONObject(json)
            val version = root.optString("tag_name").trim().removePrefix("v")
            if (parse(version) == null) return null
            var apkUrl = ""
            val assets = root.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name").lowercase()
                    val url = asset.optString("browser_download_url")
                    if (name.endsWith(".apk") && url.isNotBlank()) {
                        apkUrl = url
                        break
                    }
                }
            }
            return ReleaseInfo(version, apkUrl, root.optString("body").take(4000))
        }

        // "0.1.2" → [0, 1, 2]; null if it isn't a plain version number
        fun parse(version: String): List<Int>? {
            val parts = version.trim().removePrefix("v").split(".")
            if (parts.isEmpty() || parts.size > 4) return null
            return parts.map { it.toIntOrNull() ?: return null }
        }

        fun isNewer(candidate: String, installed: String): Boolean {
            val a = parse(candidate) ?: return false
            val b = parse(installed) ?: return false
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }
    }
}


/** Posts one notification for each newly discovered VECTOR release. */
object UpdateNotifications {
    private const val CHANNEL_ID = "vector_updates"

    fun show(context: Context, settings: Settings, version: String) {
        if (settings.lastNotifiedVersion == version) return
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) return

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "VECTOR updates", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return
        val pending = PendingIntent.getActivity(
            context, 2027, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            NotificationManagerCompat.from(context).notify(
                2027,
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("VECTOR $version is available")
                    .setContentText("A new VECTOR update is ready to download.")
                    .setContentIntent(pending)
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build()
            )
            settings.lastNotifiedVersion = version
        } catch (e: SecurityException) {
            Log.w("VECTOR", "Update notification permission unavailable", e)
        }
    }
}
