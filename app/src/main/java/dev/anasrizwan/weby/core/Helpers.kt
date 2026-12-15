package dev.anasrizwan.weby.core

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import java.net.Inet4Address
import java.net.NetworkInterface

/** Extracts one-time codes from SMS text. Pure Kotlin so it can be unit-tested. */
object Otp {
    private val keyword = Regex(
        "(otp|one[- ]?time|verification|verify|passcode|security code|login code|sign[- ]?in code|\\bcode\\b|\\bpin\\b)",
        RegexOption.IGNORE_CASE,
    )
    private val digits = Regex("(?<![\\d-])(\\d{4,8})(?![\\d-])")

    fun extract(body: String): String? {
        if (!keyword.containsMatchIn(body)) return null
        val found = digits.findAll(body).map { it.groupValues[1] }.toList()
        return found.firstOrNull { it.length == 6 } ?: found.firstOrNull()
    }
}

/** Parses tags like "v1.2.3" into comparable versions. Must stay in sync with versionCode in app/build.gradle.kts. */
object Versions {
    private val re = Regex("""^v?(\d+)\.(\d+)\.(\d+)""")

    fun parse(tag: String): IntArray? {
        val m = re.find(tag.trim()) ?: return null
        return intArrayOf(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
    }

    fun code(v: IntArray): Int = v[0] * 10_000 + v[1] * 100 + v[2]
    fun codeOf(tag: String): Int? = parse(tag)?.let { code(it) }
}

object Clip {
    fun copy(ctx: Context, text: String, sensitive: Boolean = false) {
        val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText("Weby", text)
        if (sensitive && Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        cm.setPrimaryClip(clip)
    }
}

object Links {
    const val REPO = "https://github.com/AnasRiz911/Weby"
    const val DEVELOPER = "https://github.com/AnasRiz911"
    const val PAGES = "https://anasriz911.github.io/Weby"
    const val PRIVACY = "$PAGES/privacy"
    const val TERMS = "$PAGES/terms"
    const val RELEASES = "$REPO/releases"
    const val ISSUES = "$REPO/issues/new/choose"
    const val LICENSE = "$REPO/blob/main/LICENSE"
}

/** First site-local IPv4 addresses of this device, for manual pairing when mDNS is blocked. */
fun localIpv4(): List<String> = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .filter { it.isSiteLocalAddress }
        .mapNotNull { it.hostAddress }
}.getOrDefault(emptyList())
