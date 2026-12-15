package dev.anasrizwan.weby.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import dev.anasrizwan.weby.BuildConfig
import dev.anasrizwan.weby.core.Versions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String?,
    val pageUrl: String,
    val prerelease: Boolean,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val checkedAt: Long) : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class Ready(val info: UpdateInfo, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Checks the project's GitHub Releases for a newer build, downloads it, verifies its SHA-256 (when GitHub
 * provides one) and hands it to Android's package installer. Android itself only installs the update if it is
 * signed with the same key as the installed app.
 */
object UpdateController {
    val state = MutableStateFlow<UpdateState>(UpdateState.Idle)

    /** Fetches the newest published release that has an APK, or null. Safe to call from any coroutine. */
    suspend fun latest(): UpdateInfo? = withContext(Dispatchers.IO) {
        val c = URL("https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases?per_page=10")
            .openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8_000
            c.readTimeout = 10_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            c.setRequestProperty("User-Agent", "Weby/${BuildConfig.VERSION_NAME}")
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val arr = JSONArray(c.inputStream.bufferedReader().use { it.readText() })

            var best: UpdateInfo? = null
            for (i in 0 until arr.length()) {
                val r = arr.getJSONObject(i)
                if (r.optBoolean("draft")) continue
                val code = Versions.codeOf(r.optString("tag_name")) ?: continue
                val assets = r.optJSONArray("assets") ?: continue
                var apk: org.json.JSONObject? = null
                for (j in 0 until assets.length()) {
                    val a = assets.getJSONObject(j)
                    if (a.optString("name").endsWith(".apk", ignoreCase = true)) { apk = a; break }
                }
                if (apk == null) continue
                if (best == null || code > best.versionCode) {
                    best = UpdateInfo(
                        versionName = r.getString("tag_name").removePrefix("v"),
                        versionCode = code,
                        notes = r.optString("body").take(2000),
                        apkUrl = apk.getString("browser_download_url"),
                        apkSize = apk.optLong("size"),
                        sha256 = apk.optString("digest").removePrefix("sha256:").takeIf { it.length == 64 },
                        pageUrl = r.optString("html_url"),
                        prerelease = r.optBoolean("prerelease"),
                    )
                }
            }
            best
        } finally {
            c.disconnect()
        }
    }

    /** [silent] checks (on app start) never show errors. */
    suspend fun check(silent: Boolean) {
        val prev = state.value
        if (prev is UpdateState.Checking || prev is UpdateState.Downloading || prev is UpdateState.Ready) return
        state.value = UpdateState.Checking
        try {
            val info = latest()
            state.value = if (info != null && info.versionCode > BuildConfig.VERSION_CODE) {
                UpdateState.Available(info)
            } else {
                UpdateState.UpToDate(System.currentTimeMillis())
            }
        } catch (_: Exception) {
            state.value = if (silent) (if (prev is UpdateState.Available) prev else UpdateState.Idle)
            else UpdateState.Failed("Couldn't check for updates. Check your internet connection and try again.")
        }
    }

    suspend fun download(ctx: Context, info: UpdateInfo) = withContext(Dispatchers.IO) {
        state.value = UpdateState.Downloading(info, 0f)
        try {
            val dir = File(ctx.cacheDir, "updates").apply {
                mkdirs()
                listFiles()?.forEach { it.delete() }
            }
            val out = File(dir, "Weby-${info.versionName}.apk")
            val c = URL(info.apkUrl).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = true
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "Weby/${BuildConfig.VERSION_NAME}")
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: info.apkSize
            val md = MessageDigest.getInstance("SHA-256")
            c.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(32 * 1024)
                    var done = 0L
                    var lastReported = 0f
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        md.update(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val p = (done.toFloat() / total).coerceIn(0f, 1f)
                            if (p - lastReported >= 0.01f) {
                                lastReported = p
                                state.value = UpdateState.Downloading(info, p)
                            }
                        }
                    }
                }
            }
            c.disconnect()
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            val expected = info.sha256
            if (expected != null && !expected.equals(hex, ignoreCase = true)) {
                out.delete()
                throw IOException("Checksum mismatch")
            }
            state.value = UpdateState.Ready(info, out)
        } catch (_: Exception) {
            state.value = UpdateState.Failed("The download didn't finish. Please try again.")
        }
    }

    /** Opens Android's installer. Returns false if the user first has to allow installs from Weby. */
    fun install(ctx: Context, file: File): Boolean {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return true
    }

    fun dismiss() {
        if (state.value is UpdateState.Available || state.value is UpdateState.Failed) {
            state.value = UpdateState.Idle
        }
    }
}
