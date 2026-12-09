package com.heasafe.aura

import android.app.Application
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewStartUpConfig
import androidx.webkit.WebViewStartUpResult
import androidx.webkit.WebViewStartupException
import androidx.webkit.WebViewOutcomeReceiver
import com.heasafe.aura.security.TrackerBlocklist
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

class AuraApplication : Application() {
    private lateinit var startupExecutor: java.util.concurrent.ExecutorService

    override fun onCreate() {
        super.onCreate()

        // WebView 首次启动是耗时操作（通常阻塞 UI 线程）。用稳定版异步启动 API
        // 把能放到后台的部分提前跑完，UI 线程阻塞部分推迟到真正创建 WebView 时，
        // 减少首次进入浏览页的卡顿。任何 WebView / WebViewFeature API 都必须等回调后再调用。
        startupExecutor = Executors.newSingleThreadExecutor { t -> Thread(t, "aura-webview-startup") }
        val config = WebViewStartUpConfig.Builder(startupExecutor)
            .setShouldRunUiThreadStartUpTasks(false)
            .build()
        WebViewCompat.startUpWebView(
            this,
            config,
            object : WebViewOutcomeReceiver<WebViewStartUpResult, WebViewStartupException> {
                override fun onResult(result: WebViewStartUpResult) {
                    warmRules()
                }

                override fun onError(error: WebViewStartupException) {
                    // 预热失败不应阻塞 App 使用：规则仍可在首次进入浏览页时按需加载，
                    // WebView 也会在真正的 new WebView() 时完成启动。
                    warmRules()
                }
            }
        )
    }

    /** 规则解析是 CPU 密集型（7 万+ 行），必须离开回调所在的 UI 线程。 */
    private fun warmRules() {
        GlobalScope.launch(Dispatchers.IO) {
            TrackerBlocklist.load(this@AuraApplication)
            startupExecutor.shutdown()
        }
    }
}
