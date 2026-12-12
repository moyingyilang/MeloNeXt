package com.melonext

import android.app.Application
import com.melonext.data.download.Downloader
import com.melonext.data.playlist.PlaylistStore
import com.melonext.data.prefs.SettingsStore
import com.melonext.source.ScriptManager
import com.melonext.source.SourceRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 进程入口。
 *
 * 只做与界面无关的一次性初始化。顺序有依赖：
 * 设置 → 脚本列表 → 音源注册（把播放器的解析函数接上）。
 *
 * 不做重活：脚本虚拟机是**用户启用时才启动**的，不能在这里提前跑脚本 ——
 * 那会把冷启动时间拖长好几秒，而且用户没开音源时纯属浪费。
 */
class MeloApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        instance = this
        SettingsStore.init(this)
        PlaylistStore.init(this)
        Downloader.init(this, com.melonext.data.net.Http.client)
        ScriptManager.init(this)
        SourceRegistry.init()
        // 恢复上次启用的脚本（异步，不阻塞启动；失败只记错误，界面照常可用）
        appScope.launch { ScriptManager.restoreActive() }
    }

    companion object {
        lateinit var instance: MeloApp
            private set
    }
}
