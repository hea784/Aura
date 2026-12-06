package com.heasafe.aura.security

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.CookieSyncManager
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.heasafe.aura.core.MainThread
import org.json.JSONObject
import java.io.ByteArrayInputStream

/**
 * 安全的 WebView 容器：
 *  - 关闭文件访问、Cookie、第三方 Cookie、定位、弹窗、下载、混合内容；
 *  - 导航与资源请求前统一做 UrlGuard + TrackerBlocklist 判定；
 *  - 与页面的数据通道只用 addWebMessageListener（无 addJavascriptInterface）；
 *  - 所有回调切主线程，规避跨线程触碰 View 的崩溃。
 */
class SecureWebView(
    context: Context,
    private val securityLog: SecurityLog,
    private val onBlocked: (String) -> Unit = {},
    private val onPageFinished: (String) -> Unit = {},
    private val onMessage: (String) -> Unit = {},
    private val onScroll: (scrollY: Int, oldScrollY: Int) -> Unit = { _, _ -> },
    strictHttps: Boolean = false,
    isHostAllowed: (String) -> Boolean = { false },
    private val onTrackerBlocked: (String) -> Unit = {},
    /** 渲染进程崩溃后通知上层重建 WebView（摘除已死的实例会白屏，必须重建）。 */
    private val onRendererGone: () -> Unit = {}
) {

    /** 运行时可更新策略：改设置时原地生效，避免重建 WebView 导致白屏。 */
    @Volatile var strictHttps: Boolean = strictHttps
    @Volatile var isHostAllowed: (String) -> Boolean = isHostAllowed

    val webView: WebView = WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentHost: String = ""
    // 必须声明在 init 之前：Kotlin 按文本顺序初始化，放在 init 之后会把 init 里置的 true 覆盖回 false
    private var cosmeticRegistered = false
    private var adCleanerRegistered = false

    init {
        TrackerBlocklist.load(context)
        applyHardening()
        registerCosmetic()
        registerAdCleaner()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applyHardening() {
        // 关闭 WebView 远程调试，避免 release 包被 adb/Chrome inspect 注入
        WebView.setWebContentsDebuggingEnabled(false)
        // 滚动回调：供 UI 自动隐藏顶部工具层
        webView.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            onScroll(scrollY, oldScrollY)
        }
        webView.settings.apply {
            javaScriptEnabled = true // 现代站点必需；危险能力在下面逐项关闭
            domStorageEnabled = false
            databaseEnabled = false
            loadWithOverviewMode = false
            useWideViewPort = true
            builtInZoomControls = false
            displayZoomControls = false
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_NO_CACHE
            setGeolocationEnabled(false)
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = false
            setNeedInitialFocus(false)
        }

        CookieManager.getInstance().apply {
            setAcceptCookie(false)
            setAcceptThirdPartyCookies(webView, false)
            removeAllCookies(null)
            flush()
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return true
                return decideNavigation(url)
            }

            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val url = request?.url?.toString() ?: return null
                val scheme = runCatching { java.net.URI(url).scheme?.lowercase() }.getOrNull() ?: ""
                // 非网络协议不进 SSRF 防护面：data:/blob:/about: 等交给 WebView 正常处理，
                // 只有 file/content/javascript/jar 这类本地/脚本协议才拒绝
                if (scheme != "http" && scheme != "https") {
                    if (scheme in LOCAL_SCHEMES) {
                        MainThread.run(mainHandler) {
                            securityLog.add(SecurityLog.Event.Type.BLOCKED_URL, "拦截本地协议子资源: $scheme")
                        }
                        return emptyResponse()
                    }
                    return null
                }
                val host = runCatching { java.net.URI(url).host }.getOrNull()
                // 按站放行：用户在本站关闭拦截时，跳过规则（仍保留 scheme/本地地址硬闸门）
                val siteAllowed = host != null && isHostAllowed(host.lowercase())
                // 子资源用无 DNS 快速校验（dnsCheck=false）：几十个新 host 各做一次同步
                // DNS 会把页面加载拖慢到十几秒；SSRF 风险面在主文档（已有完整校验）
                val verdict = UrlGuard.validate(url, dnsCheck = false)
                if (verdict is UrlGuard.Result.Rejected) {
                    MainThread.run(mainHandler) {
                        securityLog.add(SecurityLog.Event.Type.BLOCKED_URL, "拦截子资源: ${verdict.reason}")
                    }
                    return emptyResponse()
                }
                if (siteAllowed) return null
                // 带上当前站点 host：启发式只拦第三方，避免误伤站内 /ads/ 等自有路径
                val tracker = TrackerBlocklist.shouldBlock(url, currentHost)
                if (tracker != null) {
                    MainThread.run(mainHandler) {
                        securityLog.add(SecurityLog.Event.Type.TRACKER, "拦截跟踪/广告: $tracker")
                        onTrackerBlocked(tracker)
                    }
                    return emptyResponse()
                }
                return null
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                url?.let { onPageFinished(it) }
                injectVideoProbe() // 页面就绪后探测站内视频，供自动模式判断
                injectCosmeticFallback() // 不支持 document-start 时补注入 cosmetic
                injectAdCleanerFallback() // 同上：补注入站内广告 DOM 清理
                reinjectPageState() // 新文档会清掉 evaluateJavascript 注入的样式，按需恢复
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: android.webkit.WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    securityLog.add(SecurityLog.Event.Type.OTHER, "页面加载失败: ${error?.description}")
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onReceivedError(
                view: WebView?, errorCode: Int, description: String?, failingUrl: String?
            ) {
                @Suppress("DEPRECATION")
                super.onReceivedError(view, errorCode, description, failingUrl)
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: android.webkit.RenderProcessGoneDetail?
            ): Boolean {
                securityLog.add(SecurityLog.Event.Type.OTHER, "渲染进程崩溃，已隔离并重建")
                // 返回 true 即承诺自行处理：把已死的 WebView 摘下来，避免残影与二次崩溃。
                // 关键：必须通知上层重建——只摘除不重建会永久白屏。
                view?.let { v -> (v.parent as? ViewGroup)?.removeView(v) }
                MainThread.run(mainHandler) { onRendererGone() }
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest?) {
                // 摄像头 / 麦克风 / 定位一律拒绝
                securityLog.add(SecurityLog.Event.Type.PERMISSION, "拒绝权限请求: ${request?.resources?.joinToString()}")
                request?.deny()
            }

            override fun onPermissionRequestCanceled(request: PermissionRequest?) {
                super.onPermissionRequestCanceled(request)
            }

            override fun onJsAlert(
                view: WebView?, url: String?, message: String?, result: JsResult?
            ): Boolean {
                result?.cancel() // 禁止页面弹窗打扰
                return true
            }

            override fun onJsConfirm(
                view: WebView?, url: String?, message: String?, result: JsResult?
            ): Boolean {
                result?.cancel()
                return true
            }

            override fun onJsPrompt(
                view: WebView?, url: String?, message: String?, defaultValue: String?, result: android.webkit.JsPromptResult?
            ): Boolean {
                result?.cancel()
                return true
            }

            override fun onCreateWindow(
                view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message?
            ): Boolean {
                securityLog.add(SecurityLog.Event.Type.OTHER, "拦截页面新窗口")
                return false
            }

            override fun onShowFileChooser(
                webView: WebView?, filePathCallback: android.webkit.ValueCallback<Array<android.net.Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                securityLog.add(SecurityLog.Event.Type.OTHER, "拦截文件选择")
                filePathCallback?.onReceiveValue(null)
                return true
            }
        }

        webView.setDownloadListener { url, _, _, _, _ ->
            securityLog.add(SecurityLog.Event.Type.DOWNLOAD, "拦截下载: $url")
            onBlocked("已拦截下载请求：下载可能携带风险")
        }

        installMessageListener()
    }

    private fun decideNavigation(url: String): Boolean {
        return when (val result = UrlGuard.validate(url)) {
            is UrlGuard.Result.Rejected -> {
                securityLog.add(SecurityLog.Event.Type.BLOCKED_URL, result.reason)
                onBlocked(result.reason)
                true
            }
            is UrlGuard.Result.Allowed -> {
                if (strictHttps && result.url.startsWith("http://")) {
                    val reason = "仅 HTTPS 模式已开启，拦截明文请求：${result.host}"
                    securityLog.add(SecurityLog.Event.Type.BLOCKED_URL, reason)
                    onBlocked(reason)
                    true
                } else {
                    currentHost = result.host
                    false // 放行，由本 WebView 自己加载
                }
            }
        }
    }

    /** 页面 -> 原生只用 WebMessageListener，绝不 addJavascriptInterface。 */
    private fun installMessageListener() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        try {
            WebViewCompat.addWebMessageListener(
                webView, "AuraBridge", setOf("*"),
                androidx.webkit.WebViewCompat.WebMessageListener { _, message, _, _, _ ->
                    MainThread.run(mainHandler) {
                        if (message.type == WebMessageCompat.TYPE_STRING) {
                            message.data?.let { onMessage(it) }
                        }
                    }
                }
            )
        } catch (e: Exception) {
            securityLog.add(SecurityLog.Event.Type.OTHER, "消息通道不可用: ${e.message}")
        }
    }

    fun load(url: String) {
        MainThread.run(mainHandler) {
            when (val result = UrlGuard.validate(url)) {
                is UrlGuard.Result.Rejected -> {
                    securityLog.add(SecurityLog.Event.Type.BLOCKED_URL, result.reason)
                    onBlocked(result.reason)
                }
                is UrlGuard.Result.Allowed -> {
                    currentHost = result.host
                    // 第二道闸门：再次校验 host，确保满足 http/https + 非本地/私有/保留地址
                    if (UrlGuard.isBlockedHost(result.host)) {
                        val reason = "出于安全考虑，禁止访问本地或内网地址：${result.host}"
                        securityLog.add(SecurityLog.Event.Type.BLOCKED_URL, reason)
                        onBlocked(reason)
                    } else if (strictHttps && result.url.startsWith("http://")) {
                        val reason = "仅 HTTPS 模式已开启，拦截明文地址：${result.host}"
                        securityLog.add(SecurityLog.Event.Type.BLOCKED_URL, reason)
                        onBlocked(reason)
                    } else {
                        val clean = UrlCleaner.stripTrackingParams(result.url)
                        webView.loadUrl(clean)
                    }
                }
            }
        }
    }

    /** 画质增强：注入 CSS filter（对比度 / 饱和度 / 锐化观感），参考 Kazumi 的清晰度取向。
     *  期望值存入 [enhanceFilter]，新文档加载完成后由 [reinjectPageState] 恢复。 */
    @Volatile private var enhanceFilter: String? = null

    fun applyVisualEnhancement(contrast: Float, saturate: Float, brightness: Float) {
        val css = "contrast($contrast) saturate($saturate) brightness($brightness)"
        enhanceFilter = css
        MainThread.run(mainHandler) { injectEnhanceNow(css) }
    }

    fun clearVisualEnhancement() {
        enhanceFilter = null
        MainThread.run(mainHandler) {
            webView.evaluateJavascript(
                "(function(){var s=document.getElementById('aura-visual-style');if(s)s.remove();})();", null
            )
        }
    }

    private fun injectEnhanceNow(css: String) {
        val js = """
                (function(){
                  var s=document.getElementById('aura-visual-style');
                  if(!s){s=document.createElement('style');s.id='aura-visual-style';document.head.appendChild(s);}
                  s.textContent='html,body{filter:$css !important;}';
                })();
            """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    /** 短视频模式：注入滚动吸附与沉浸式样式（竖向 feed 观感）。
     *  期望状态存入 [shortMode]，新文档加载完成后由 [reinjectPageState] 恢复。 */
    @Volatile var shortMode: Boolean = false
        private set

    fun enableShortVideoMode() {
        shortMode = true
        MainThread.run(mainHandler) { injectShortModeNow() }
    }

    fun disableShortVideoMode() {
        shortMode = false
        MainThread.run(mainHandler) {
            webView.evaluateJavascript(
                "(function(){var s=document.getElementById('aura-short-mode');if(s)s.remove();})();", null
            )
        }
    }

    private fun injectShortModeNow() {
        val js = """
                (function(){
                  var s=document.getElementById('aura-short-mode');
                  if(!s){s=document.createElement('style');s.id='aura-short-mode';document.head.appendChild(s);}
                  s.textContent='html{scroll-snap-type:y mandatory !important;} video{scroll-snap-align:start !important;max-height:100vh !important;object-fit:cover !important;} ::-webkit-scrollbar{display:none !important;}';
                })();
            """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    /** 新文档会清掉 evaluateJavascript 注入的样式；页面就绪后按期望状态恢复。 */
    private fun reinjectPageState() {
        enhanceFilter?.let { injectEnhanceNow(it) }
        if (shortMode) injectShortModeNow()
    }

    /** 页面加载完成后注入视频探测脚本：识别站内视频形态并回传元数据。 */
    fun injectVideoProbe() {
        MainThread.run(mainHandler) {
            try {
                val script = webView.context.assets.open("video_probe.js")
                    .bufferedReader().use { it.readText() }
                webView.evaluateJavascript(script, null)
            } catch (e: Exception) {
                securityLog.add(SecurityLog.Event.Type.OTHER, "视频探测脚本加载失败: ${e.message}")
            }
        }
    }

    /** 防指纹：在文档开始前注入反跟踪脚本（不支持时回退页面完成后注入）。 */
    private var antiFpRegistered = false

    fun injectAntiFingerprint() {
        if (antiFpRegistered) return // document-start 注册是全局叠加的，不能重复
        antiFpRegistered = true
        MainThread.run(mainHandler) {
            try {
                val script = webView.context.assets.open("anti_fingerprint.js")
                    .bufferedReader().use { it.readText() }
                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    WebViewCompat.addDocumentStartJavaScript(webView, script, setOf("*"))
                } else {
                    webView.evaluateJavascript(script, null)
                }
            } catch (e: Exception) {
                securityLog.add(SecurityLog.Event.Type.OTHER, "防指纹脚本加载失败: ${e.message}")
            }
        }
    }

    /** 注册 cosmetic CSS（document-start 优先，避免广告位闪现）。 */
    private fun registerCosmetic() {
        MainThread.run(mainHandler) {
            try {
                val css = TrackerBlocklist.cosmeticCss()
                if (css.isEmpty()) return@run
                val script = cosmeticScript(css)
                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    WebViewCompat.addDocumentStartJavaScript(webView, script, setOf("*"))
                    cosmeticRegistered = true
                }
            } catch (e: Exception) {
                securityLog.add(SecurityLog.Event.Type.OTHER, "cosmetic 注入失败: ${e.message}")
            }
        }
    }

    /** 不支持 document-start 时，页面完成后注入 cosmetic CSS。 */
    private fun injectCosmeticFallback() {
        if (cosmeticRegistered) return
        MainThread.run(mainHandler) {
            try {
                val css = TrackerBlocklist.cosmeticCss()
                if (css.isNotEmpty()) webView.evaluateJavascript(cosmeticScript(css), null)
            } catch (_: Exception) {}
        }
    }

    private fun cosmeticScript(css: String): String =
        "(function(){var s=document.getElementById('aura-cosmetic');if(!s){s=document.createElement('style');" +
            "s.id='aura-cosmetic';(document.head||document.documentElement).appendChild(s);}" +
            "s.textContent=${JSONObject.quote(css)};})();"

    /** 站内广告清理脚本：CSS 隐藏之外再做 DOM 结构清理（直投/内联 iframe/推广卡片）。 */
    private fun registerAdCleaner() {
        MainThread.run(mainHandler) {
            try {
                val js = webView.context.assets.open("ad_cleaner.js")
                    .bufferedReader().use { it.readText() }
                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    WebViewCompat.addDocumentStartJavaScript(webView, js, setOf("*"))
                    adCleanerRegistered = true
                }
            } catch (e: Exception) {
                securityLog.add(SecurityLog.Event.Type.OTHER, "广告清理脚本加载失败: ${e.message}")
            }
        }
    }

    /** 不支持 document-start 时，页面完成后注入广告清理脚本。 */
    private fun injectAdCleanerFallback() {
        if (adCleanerRegistered) return
        MainThread.run(mainHandler) {
            try {
                val js = webView.context.assets.open("ad_cleaner.js")
                    .bufferedReader().use { it.readText() }
                webView.evaluateJavascript(js, null)
            } catch (_: Exception) {}
        }
    }

    /** 本地 / 脚本类协议：子资源请求一律拒绝（SSRF 硬闸门之外的补充）。 */
    private val LOCAL_SCHEMES = setOf("file", "content", "javascript", "jar", "filesystem")

    fun purge() {
        MainThread.run(mainHandler) {
            webView.clearCache(true)
            webView.clearHistory()
            webView.clearFormData()
            CookieManager.getInstance().removeAllCookies(null)
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
    }

    private fun emptyResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain", "UTF-8", ByteArrayInputStream("".toByteArray())
    )
}
