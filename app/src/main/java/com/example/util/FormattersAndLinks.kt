package com.example.util

import com.example.model.VideoPlatform
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

object Formatters {
    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(persianDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatDurationMs(durationMs: Long): String {
        if (durationMs <= 0L) return "۰۰:۰۰"
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        val raw = if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
        return toPersianDigits(raw)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            toPersianDigits(String.format(Locale.US, "%.1f مگابایت", mb))
        } else {
            val kb = (bytes / 1024.0).coerceAtLeast(1.0)
            toPersianDigits(String.format(Locale.US, "%.0f کیلوبایت", kb))
        }
    }

    fun isValidHttpUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.US)
            val host = uri.host
            (scheme == "http" || scheme == "https") && !host.isNullOrBlank() && host.contains('.')
        } catch (_: Exception) {
            false
        }
    }

    fun detectPlatform(raw: String): VideoPlatform? {
        val trimmed = raw.trim()
        if (!isValidHttpUrl(trimmed)) return null
        val host = try {
            URI(trimmed).host?.lowercase(Locale.US).orEmpty()
        } catch (_: Exception) {
            return null
        }
        return when {
            host.contains("youtube.com") || host.contains("youtu.be") -> VideoPlatform.YOUTUBE
            host.contains("instagram.com") || host.contains("instagr.am") -> VideoPlatform.INSTAGRAM
            host.contains("tiktok.com") -> VideoPlatform.TIKTOK
            else -> VideoPlatform.DIRECT
        }
    }

    fun isSocialVideoPlatform(platform: VideoPlatform?): Boolean {
        return platform == VideoPlatform.YOUTUBE ||
            platform == VideoPlatform.INSTAGRAM ||
            platform == VideoPlatform.TIKTOK
    }

    fun sanitizeExternalUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val trimmed = url.trim()
        return if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            trimmed
        } else {
            null
        }
    }

    fun buildQueryUrl(baseUrl: String, query: String): String {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        return baseUrl + encoded
    }

    fun maskKey(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.length <= 8) return "••••••••"
        return "${trimmed.take(4)}••••••••${trimmed.takeLast(4)}"
    }
}
