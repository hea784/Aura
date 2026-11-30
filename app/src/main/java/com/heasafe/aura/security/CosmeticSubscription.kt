package com.heasafe.aura.security

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * gkd 式广告位订阅：从用户提供的 https 订阅地址下载 CSS 选择器（每行一个），
 * 合并进 filesDir/cosmetic.txt，重启浏览页后由 document-start 注入隐藏广告位。
 * 硬约束：仅 https；host 与路径白名单由调用方校验（本类只做最小的 scheme 校验）。
 */
object CosmeticSubscription {
    const val MAX_BYTES = 512 * 1024
    const val MAX_SELECTORS = 5000

    suspend fun download(context: Context, url: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val u = URI(url)
            if (u.scheme != "https") return@withContext Result.failure(IllegalArgumentException("订阅地址必须为 https"))
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            if (conn.responseCode != 200) {
                val code = conn.responseCode
                conn.disconnect()
                return@withContext Result.failure(IllegalStateException("订阅下载失败: HTTP $code"))
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            conn.disconnect()
            if (bytes.size > MAX_BYTES) return@withContext Result.failure(IllegalStateException("订阅过大"))
            val text = String(bytes, Charsets.UTF_8)
            val selectors = text.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("!") }
                .filter { isSafeSelector(it) }
                .take(MAX_SELECTORS)
                .toList()
            if (selectors.isEmpty()) return@withContext Result.failure(IllegalStateException("订阅无有效选择器"))

            val target = File(context.filesDir, "cosmetic.txt")
            val existing = if (target.exists()) target.readLines().filter { it.isNotBlank() } else emptyList()
            val merged = (existing + selectors).distinct().take(MAX_SELECTORS)
            target.writeText(merged.joinToString("\n") + "\n")
            TrackerBlocklist.reload(context)
            Result.success("已导入 ${selectors.size} 条规则（合计 ${merged.size}）")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 只接受简单 CSS 选择器，拒绝包含 ; { } 等可能注入脚本的字符。 */
    private fun isSafeSelector(s: String): Boolean {
        if (s.length > 200) return false
        if (s.any { it in ";{}<>\"" }) return false
        return s.all { ch -> ch.isLetterOrDigit() || ch in "#.*[]():,>-+ \t_" || ch.code in 0x4E00..0x9FFF }
    }
}
