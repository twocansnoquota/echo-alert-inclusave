package com.inclusave.echoalert

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed class ApkUpdateResult {
    data class Ready(val apkFile: File, val sha256: String) : ApkUpdateResult()
    data class Failed(val reason: String) : ApkUpdateResult()
}

/**
 * Inclusave Central Command verified OTA updater.
 * - Background pre-staging into cache/updates/ with SHA-256 verification (skips redundant downloads)
 * - Atomic state snapshot to filesDir (preserved across same-signature Android upgrades)
 * - Smooth PackageInstaller.Session install (Android 12+ low-friction user action) with FileProvider fallback
 */
object AppUpdater {
    private const val SNAPSHOT_FILE = "inclusave_ota_state_snapshot.json"

    fun currentVersionCode(ctx: Context): Long {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        } catch (_: Exception) {
            1L
        }
    }

    /** Persist critical UI/playback/user state before applying an OTA update so zero state is lost. */
    fun saveStateSnapshot(ctx: Context, state: Map<String, String>) {
        try {
            val obj = JSONObject()
            obj.put("saved_at_ms", System.currentTimeMillis())
            obj.put("from_version_code", currentVersionCode(ctx))
            state.forEach { (k, v) -> obj.put(k, v) }
            val tmp = File(ctx.filesDir, "$SNAPSHOT_FILE.tmp")
            val dst = File(ctx.filesDir, SNAPSHOT_FILE)
            tmp.writeText(obj.toString())
            if (dst.exists()) dst.delete()
            tmp.renameTo(dst)
        } catch (_: Exception) {
            // Non-fatal: SharedPreferences and Room/SQLite are also preserved natively by Android
        }
    }

    /** Restore saved state snapshot after an OTA upgrade completes. */
    fun restoreStateSnapshot(ctx: Context): Map<String, String> {
        return try {
            val dst = File(ctx.filesDir, SNAPSHOT_FILE)
            if (!dst.exists()) return emptyMap()
            val obj = JSONObject(dst.readText())
            val map = mutableMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optString(k, "")
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun resolveApkUrl(apkUrl: String, serverUrl: String): String {
        val raw = apkUrl.trim()
        if (raw.startsWith("http://") || raw.startsWith("https://")) return raw
        val cleanBase = serverUrl.trimEnd('/')
        return if (raw.startsWith("/")) "$cleanBase$raw" else "$cleanBase/$raw"
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Checks if a target version APK is already downloaded and SHA-256 verified in cache. */
    fun getStagedApkIfReady(ctx: Context, targetVersionCode: Long, expectedSha256: String): File? {
        val file = File(File(ctx.cacheDir, "updates"), "inclusave_v${targetVersionCode}.apk")
        if (!file.exists() || file.length() < 100_000L) return null
        val want = expectedSha256.trim().lowercase()
        if (want.isNotBlank() && computeSha256(file) != want) {
            file.delete()
            return null
        }
        return file
    }

    /** Silently pre-stages an update in the background without interrupting active playback or alerts. */
    fun stageUpdateInBackground(
        ctx: Context,
        targetVersionCode: Long,
        apkUrl: String,
        serverUrl: String,
        expectedSha256: String,
        onProgress: (Int) -> Unit = {}
    ): ApkUpdateResult {
        val existing = getStagedApkIfReady(ctx, targetVersionCode, expectedSha256)
        if (existing != null) {
            onProgress(100)
            return ApkUpdateResult.Ready(existing, expectedSha256.trim().lowercase())
        }
        val res = downloadAndVerify(ctx, apkUrl, serverUrl, expectedSha256, onProgress)
        if (res is ApkUpdateResult.Ready) {
            val staged = File(File(ctx.cacheDir, "updates"), "inclusave_v${targetVersionCode}.apk")
            if (staged.exists()) staged.delete()
            if (res.apkFile.renameTo(staged)) {
                return ApkUpdateResult.Ready(staged, res.sha256)
            }
        }
        return res
    }

    fun downloadAndVerify(
        ctx: Context,
        apkUrl: String,
        serverUrl: String,
        expectedSha256: String,
        onProgress: (Int) -> Unit
    ): ApkUpdateResult {
        val resolved = resolveApkUrl(apkUrl, serverUrl)
        if (!resolved.startsWith("http://") && !resolved.startsWith("https://")) {
            return ApkUpdateResult.Failed("Invalid APK URL")
        }
        val updatesDir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val outFile = File(updatesDir, "echo-alert-update.apk")
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(resolved).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) {
                return ApkUpdateResult.Failed("Download failed (HTTP ${conn.responseCode})")
            }
            val totalBytes = conn.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        downloaded += n
                        if (totalBytes > 0L) {
                            onProgress(((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100))
                        }
                    }
                }
            }
            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            val want = expectedSha256.trim().lowercase()
            if (want.isNotBlank() && actualSha != want) {
                outFile.delete()
                return ApkUpdateResult.Failed("Security check failed: APK SHA-256 mismatch")
            }
            onProgress(100)
            ApkUpdateResult.Ready(outFile, actualSha)
        } catch (e: Exception) {
            outFile.delete()
            ApkUpdateResult.Failed(e.message ?: "Download error")
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Applies a verified APK using Android's PackageInstaller.Session API (smooth, atomic,
     * preserves all app state/SharedPreferences/databases) with FileProvider ACTION_VIEW fallback.
     */
    fun installApk(ctx: Context, apkFile: File): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.packageManager.canRequestPackageInstalls()) {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${ctx.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(settingsIntent)
                return "Allow 'Install unknown apps' for Inclusave, then tap Update again."
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val installer = ctx.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(ctx.packageName)
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                val sessionId = installer.createSession(params)
                installer.openSession(sessionId).use { session ->
                    session.openWrite("inclusave_ota.apk", 0, apkFile.length()).use { out ->
                        FileInputStream(apkFile).use { input -> input.copyTo(out) }
                        session.fsync(out)
                    }
                    val callbackIntent = Intent(ctx, MainActivity::class.java).apply {
                        action = "${ctx.packageName}.OTA_INSTALL_STATUS"
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                    val pi = PendingIntent.getActivity(ctx, sessionId, callbackIntent, flags)
                    session.commit(pi.intentSender)
                }
                return null
            }
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(installIntent)
            null
        } catch (e: Exception) {
            // Fallback to FileProvider ACTION_VIEW if Session API is restricted on a given OEM
            try {
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apkFile)
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(installIntent)
                null
            } catch (fallbackErr: Exception) {
                fallbackErr.message ?: e.message ?: "Could not launch installer"
            }
        }
    }
}
