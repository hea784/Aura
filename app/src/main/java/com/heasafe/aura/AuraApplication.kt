package com.heasafe.aura

import android.app.Application
import com.heasafe.aura.security.TrackerBlocklist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

class AuraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // 所有安全策略在进程内执行，无网络上报、无后台服务。
        // 启动即后台预热拦截规则（7 万+ 行）：进浏览页时 SecureWebView 的同步 load()
        // 命中 loaded=true 直接返回，避免主线程组合期解析规则导致掉帧。
        GlobalScope.launch(Dispatchers.IO) { TrackerBlocklist.load(this@AuraApplication) }
    }
}
