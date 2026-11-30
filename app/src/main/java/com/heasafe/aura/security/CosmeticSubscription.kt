package com.heasafe.aura.security

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * gkd 式广告位订阅：从用户提供的 https 订阅地址下载 CSS 选择器（每行一个），
 * 合并进 filesDir/cosmetic.txt，重启浏览页后由 document-start 注入隐藏广告位。
 * 硬约束：仅 https；每一跳（含重定向目标）都过 UrlGuard，拒绝内网/环回/保留地址。
 */
object CosmeticSubscription {
    const val MAX_BYTES = 512 * 1024
    const val MAX_SELECTORS = 5000
    private const val MAX_REDIRECTS = 3

    suspend fun download(context: Context, url: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val bytes = fetch(url)
            val selectors = parseSelectors(String(bytes, Charsets.UTF_8))
            if (selectors.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("订阅无有效选择器"))
            }

            val target = File(context.filesDir, "cosmetic.txt")
            val existing = if (target.exists()) target.readLines() else emptyList()
            val merged = mergeSelectors(existing, selectors)
            target.writeText(merged.joinToString("\n") + "\n")
            TrackerBlocklist.reload(context)
            Result.success("已导入 ${selectors.size} 条规则（合计 ${merged.size}）")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 下载并跟随重定向；每一跳都重新过 UrlGuard，避免 302 跳到内网。 */
    private fun fetch(url: String): ByteArray {
        var current = url
        repeat(MAX_REDIRECTS + 1) {
            val conn = openValidated(current)
            val code = try { conn.responseCode } catch (e: Exception) { conn.disconnect(); throw e }
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) throw IllegalStateException("订阅下载失败: HTTP $code")
                current = URL(URL(current), location).toString()
                return@repeat
            }
            if (code != 200) {
                conn.disconnect()
                throw IllegalStateException("订阅下载失败: HTTP $code")
            }
            val bytes = conn.inputStream.use { readBounded(it) }
            conn.disconnect()
            return bytes
        }
        throw IllegalStateException("订阅重定向次数过多")
    }

    /** 有界读取：超 MAX_BYTES 立即中断，不能把整个响应读完内存后才检查。 */
    private fun readBounded(input: java.io.InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(chunk)
            if (n <= 0) break
            total += n
            if (total > MAX_BYTES) throw IllegalStateException("订阅过大")
            out.write(chunk, 0, n)
        }
        return out.toByteArray()
    }

    private fun openValidated(rawUrl: String): HttpURLConnection {
        val guarded = when (val g = UrlGuard.validate(rawUrl)) {
            is UrlGuard.Result.Rejected -> throw IllegalArgumentException(g.reason)
            is UrlGuard.Result.Allowed -> g
        }
        if (!guarded.url.startsWith("https://")) {
            throw IllegalArgumentException("订阅地址必须为 https")
        }
        return (URL(guarded.url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 15000
            readTimeout = 15000
        }
    }

    /**
     * 纯文本 → 选择器列表：丢空行与注释，含注入字符的行整行丢弃，上限 MAX_SELECTORS。
     * 注释约定：`!` 开头，或 `#` 后跟空白（`#ad-banner` 是合法的 ID 选择器，不能当注释）。
     */
    internal fun parseSelectors(text: String): List<String> = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("!") && !isCommentLine(it) }
        .filter { isSafeSelector(it) }
        .take(MAX_SELECTORS)
        .toList()

    private fun isCommentLine(line: String): Boolean =
        line.startsWith("# ") || line == "#" || line.startsWith("#\t")

    /** 已有规则在前、新规则在后，去重并截断到上限。 */
    internal fun mergeSelectors(existing: List<String>, incoming: List<String>): List<String> =
        (existing.filter { it.isNotBlank() } + incoming).distinct().take(MAX_SELECTORS)

    /**
     * 只接受简单 CSS 选择器：拒绝 ; { } < > " 等注入字符；
     * 属性选择器运算符（= ^ $）只在方括号内合法，方括号必须配对。
     */
    internal fun isSafeSelector(s: String): Boolean {
        if (s.length > 200) return false
        if (s.any { it in ";{}<>\"" }) return false
        var depth = 0
        for (ch in s) {
            when {
                ch == '[' -> depth++
                ch == ']' -> { depth--; if (depth < 0) return false }
                ch in "=^$" -> if (depth == 0) return false
                ch.isLetterOrDigit() -> Unit
                ch in "#.*():,>-+~|_ \t" -> Unit
                ch.code in 0x4E00..0x9FFF -> Unit
                else -> return false
            }
        }
        return depth == 0
    }
}
