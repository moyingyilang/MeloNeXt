package com.melonext

import android.app.Application

/**
 * 进程入口。
 *
 * 这里只做**与界面无关**的一次性初始化（后面接播放服务、音源注册、设置存储）。
 * 有状态的业务一律进各自的单例 / 服务的 `onCreate`，不在 Application 里做重活 ——
 * Application 里做的事都会计入冷启动时间。
 */
class MeloApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: MeloApp
            private set
    }
}
