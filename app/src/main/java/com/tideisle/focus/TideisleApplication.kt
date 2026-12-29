package com.tideisle.focus

import android.app.Application

/**
 * 应用入口。
 *
 * 进程级的依赖在这里装配一次，页面拿到的仍然是各自模块暴露的类型。
 */
class TideisleApplication : Application() {

    /** 应用的依赖容器。 */
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
