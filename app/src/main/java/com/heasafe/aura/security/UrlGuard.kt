package com.heasafe.aura.security

import java.net.IDN
import java.net.InetAddress
import java.net.URI
import java.util.Locale

/**
 * Aura 的 URL 安全闸门。纯 JVM 逻辑，便于单元测试。
 *
 * 硬性规则：
 *  - 仅允许 http / https 两种 scheme。
 *  - 加载前校验 host：拒绝 localhost、环回地址、私有地址、保留地址。
 *  - 拒绝畸形 URL、超长 URL、内嵌凭据。
 */
object UrlGuard {

    const val MAX_URL_LENGTH = 4096

    sealed class Result {
        data class Allowed(val url: String, val host: String) : Result()
        data class Rejected(val reason: String) : Result()
    }

    /**
     * [dnsCheck] = true（主文档导航）：对域名做真实 DNS 解析判定内网地址，防 SSRF。
     * false（子资源）：跳过 DNS，只做字符串级判定（localhost / IP 字面量段 / 同形字）。
     * 原因：一个网页有几十上百个子资源、几十个新 host，每个都同步 DNS 会让页面
     * 加载时间从秒级劣化到十几秒（弱网下每次查询数百毫秒起）；而子资源的 SSRF
     * 风险面在主文档（已有完整 DNS 校验），子资源域名的 DNS 校验收益极低。
     */
    /**
     * 应用网络层（AndroidManifest usesCleartextTraffic=false + network_security_config）
     * 禁止一切明文流量，WebView 加载 http:// 必然 ERR_CLEARTEXT_NOT_PERMITTED。
     * 因此在添加站点时用同一判断拒绝 http，避免保存一个永远打不开的站点。
     */
    fun isLoadableUrl(url: String): Boolean =
        validate(url, dnsCheck = false).let { it is Result.Allowed && it.url.startsWith("https://") }

    fun validate(raw: String, dnsCheck: Boolean = true): Result {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return Result.Rejected("地址为空")
        if (trimmed.length > MAX_URL_LENGTH) return Result.Rejected("地址过长")

        // 仅当用户给了已知协议（或显式 :// 形式）时保留原样；其余一律视为裸地址补 https://。
        // 这样 example.com:8080 不会被误判成 scheme "example.com" 拒掉，
        // 而 javascript:/data:/file: 等危险协议仍按原样进白名单拒绝。
        val schemeMatch = SCHEME_REGEX.find(trimmed)
        val withScheme = when {
            schemeMatch == null -> "https://$trimmed"
            schemeMatch.value.removeSuffix(":").lowercase(Locale.ROOT) in KNOWN_SCHEMES -> trimmed
            trimmed.substringAfter(':').startsWith("//") -> trimmed // 未知协议的 :// 形式，交白名单拒绝
            else -> "https://$trimmed" // 未知前缀 + 无 :// → 是 host:port，不是协议
        }
        // URI 解析前先做 IDN 归一化（java.net.URI 不接受非 ASCII host）
        val asciiInput = idnNormalize(withScheme)
        val uri = try {
            URI(asciiInput)
        } catch (e: Exception) {
            return Result.Rejected("地址格式不合法")
        }

        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") {
            return Result.Rejected("仅支持 http / https 网页，已拦截 $scheme")
        }

        if (uri.userInfo != null) return Result.Rejected("禁止 URL 中内嵌账号密码")

        // java.net.URI 对非 ASCII（IDN）host 返回 null，回退从 authority 做 IDN 归一化
        val host = uri.host
            ?: uri.rawAuthority?.substringBefore(':')?.let {
                runCatching { IDN.toASCII(it, IDN.ALLOW_UNASSIGNED) }.getOrNull()
            }
            ?: return Result.Rejected("无法解析主机名")
        if (host.length > 253) return Result.Rejected("主机名过长")

        // 同形字检测必须落在 punycode 之前的原始 host 上：转成 xn-- 后就永远检不到了
        val rawHost = extractRawHost(withScheme)
        if (isHomographHost(rawHost)) return Result.Rejected("疑似同形字钓鱼域名（混合拉丁与西里尔/希腊字母）：$rawHost")

        // IDN / punycode 归一化后统一做小写判定，防止大小写或同形字绕过
        val normalizedHost = try {
            IDN.toASCII(host, IDN.ALLOW_UNASSIGNED).lowercase(Locale.ROOT)
        } catch (e: Exception) {
            return Result.Rejected("主机名包含非法字符")
        }

        if (isBlockedHost(normalizedHost, dnsCheck)) {
            return Result.Rejected("出于安全考虑，禁止访问本地或内网地址：$normalizedHost")
        }

        // 校验什么就加载什么：返回归一化后的 URL（scheme/host 小写 punycode），避免校验/加载对象不一致
        val port = if (uri.port != -1) ":${uri.port}" else ""
        val path = uri.rawPath ?: ""
        val query = uri.rawQuery?.let { "?$it" } ?: ""
        val frag = uri.rawFragment?.let { "#$it" } ?: ""
        val normalizedUrl = "$scheme://$normalizedHost$port$path$query$frag"
        return Result.Allowed(normalizedUrl, normalizedHost)
    }

    /**
     * 同形字钓鱼检测：主机名含西里尔/希腊等易混淆字母即拒绝（无论混合拉丁或整域替换，
     * 如 аррӏе.com 全西里尔仿冒 apple）。中文等 CJK 属正常 IDN，不拦截。
     */
    fun isHomographHost(host: String): Boolean {
        val lower = host.lowercase(Locale.ROOT)
        return lower.any { it in 'Ѐ'..'ӿ' || it in 'Ͱ'..'Ͽ' }
    }

    /**
     * 拒绝本地 / 环回 / 私有 / 保留 / 链路本地 / 多播 / 未指定地址。
     * 对不能直接解析的字面量做保守拦截（宁可多拦，不放行风险地址）。
     */
    private val hostVerdict = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Boolean>>()

    fun isBlockedHost(hostInput: String, dnsCheck: Boolean = true): Boolean {
        val host = hostInput.trim().trimEnd('.').lowercase(Locale.ROOT)
        // 跳过 DNS 的快速路径（子资源）：只做零成本的字符串级判定
        if (!dnsCheck) return isBlockedHostFast(host)
        val now = System.currentTimeMillis()
        hostVerdict[host]?.let { (t, v) -> if (now - t < 30_000) return v }
        val v = computeBlocked(host)
        hostVerdict[host] = now to v
        return v
    }

    /**
     * 无 DNS 的字符串级判定（子资源用）：localhost / 本地协议字面量 / 非标准 IP 字面量。
     * 标准 IP 字面量在 isSuspiciousIpLiteral 拒绝非标准形式后，
     * 用纯解析（InetAddress.getByName 对 IP 字面量不触发网络）判定私有段。
     */
    private fun isBlockedHostFast(host: String): Boolean {
        if (host.isEmpty()) return true
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return true
        if (host == "localhost.localdomain") return true
        if (isSuspiciousIpLiteral(host)) return true
        // 纯数字/冒号形式 = IP 字面量，getByName 是零网络解析
        val looksLikeIp = host.all { it.isDigit() || it == '.' } || host.contains(':')
        if (looksLikeIp) {
            val asAddress = try { InetAddress.getByName(host) } catch (e: Exception) { null }
            if (asAddress != null && isUnsafeAddress(asAddress)) return true
        }
        return false
    }

    private fun computeBlocked(host: String): Boolean {
        if (host.isEmpty()) return true
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return true
        if (host == "localhost.localdomain") return true

        // 先拦非标准 IP 字面量（十六进制/八进制/整数/短格式），不依赖 InetAddress 解析差异
        if (isSuspiciousIpLiteral(host)) return true

        // 标准 IPv4 / IPv6 字面量交由 InetAddress 判定私有/环回等
        val asAddress = try {
            InetAddress.getByName(host)
        } catch (e: Exception) {
            null
        }
        if (asAddress != null && isUnsafeAddress(asAddress)) return true

        return false
    }

    private fun isUnsafeAddress(addr: InetAddress): Boolean = with(addr) {
        if (isAnyLocalAddress || isLoopbackAddress || isLinkLocalAddress ||
            isSiteLocalAddress || isMulticastAddress
        ) return true
        // Android 上 InetAddress 没有 isReserved/isZeroAddress（JDK 19+ 才有），
        // 这里按字节手工覆盖 0.0.0.0、240.0.0.0/4、255.255.255.255 等保留段。
        val bytes = address
        if (bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            if (b0 == 0 || b0 >= 240) return true
        }
        return false
    }

    /**
     * 非标准 IP 字面量保守拦截：十六进制(0x7f000001/0x7f.0.0.1)、八进制(0177.0.0.1)、
     * 整数(2130706433)、短格式(127.1)。Chromium 会解析这些而 InetAddress 未必，
     * 故一律拒绝，避免校验/加载解析器差异造成 SSRF 绕过。标准四段十进制/标准 IPv6 放行交由 InetAddress。
     */
    private fun isSuspiciousIpLiteral(host: String): Boolean {
        val core = host.removePrefix("[").removeSuffix("]")
        if (core.contains(':')) return false // 标准 IPv6 交由 InetAddress
        if (core.contains("0x") || core.contains("0X")) return true
        val labels = core.split('.')
        val allNumeric = labels.all { it.isNotEmpty() && it.all { c -> c.isDigit() } }
        if (allNumeric) {
            if (labels.size != 4) return true // 整数 / 短格式
            if (labels.any { it.length > 1 && it.startsWith("0") }) return true // 前导零=八进制
            if (labels.any { (it.toIntOrNull() ?: -1) !in 0..255 }) return true
            return false // 标准四段十进制
        }
        // 混合十六进制分量（0x7f.0.0.1）
        if (labels.any { it.startsWith("0x") || it.startsWith("0X") }) return true
        return false
    }

    private val SCHEME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")

    /** 需要原样保留进白名单判定的已知协议（危险协议靠后面的 http/https 白名单拒绝）。 */
    private val KNOWN_SCHEMES = setOf(
        "http", "https", "javascript", "data", "file", "ftp", "ftps",
        "blob", "content", "intent", "ws", "wss", "about", "chrome", "jar"
    )

    /** 从用户原始输入里提取 host（不含 scheme/userinfo/端口/路径），供同形字检测。 */
    private fun extractRawHost(input: String): String {
        val noScheme = if (input.contains("://")) input.substringAfter("://") else input
        val authority = noScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        return authority.substringAfterLast('@').substringBefore(':')
    }

    /** 把 http/https URL 的 authority host 预先转 punycode，保留 userinfo/port/path。 */
    private fun idnNormalize(input: String): String {
        val m = Regex("^(https?://)([^/?#]*)(.*)$", RegexOption.IGNORE_CASE).find(input) ?: return input
        val prefix = m.groupValues[1]
        val auth = m.groupValues[2]
        val rest = m.groupValues[3]
        val userinfo = if (auth.contains('@')) auth.substringBeforeLast('@') + "@" else ""
        val hostPort = auth.substringAfterLast('@')
        val host = hostPort.substringBefore(':')
        val port = if (hostPort.contains(':')) ":" + hostPort.substringAfter(':') else ""
        val ascii = runCatching { IDN.toASCII(host, IDN.ALLOW_UNASSIGNED) }.getOrDefault(host)
        return prefix + userinfo + ascii + port + rest
    }
}
