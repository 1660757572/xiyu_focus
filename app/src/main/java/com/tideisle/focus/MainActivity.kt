package com.tideisle.focus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/**
 * 应用入口。
 *
 * `enableEdgeToEdge()` 要在 `super.onCreate` 之前调用：
 * 它让应用画到状态栏与导航栏后面，系统栏的图标颜色由 `MochiTheme` 接管。
 *
 * 前后台切换要接进计时状态机：用户离开应用的时间算离场，
 * 熄屏与来电不算，这两条规则都靠这里的生命周期回调驱动。
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as TideisleApplication).container
        setContent {
            TideisleApp(container = container)
        }
    }

    override fun onStart() {
        super.onStart()
        runtime()?.onForeground()
    }

    override fun onStop() {
        runtime()?.onBackground()
        super.onStop()
    }

    /** 拿运行时接线；应用还没装配好时返回 null。 */
    private fun runtime(): com.tideisle.focus.focus.FocusRuntime? {
        val application = application as? TideisleApplication ?: return null
        return application.container.focusRuntime
    }
}
