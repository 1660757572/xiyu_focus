package com.tideisle.core.design

/**
 * 共享顶栏的语义标识。
 *
 * mochi-compose 的共享顶栏靠 `navId` 配对：两页用同一个 `navId`，
 * 顶栏控件会连续变形到另一个页面的样子，而不是淡出再淡入。
 *
 * 标识按语义取名，不带路由前缀——前缀会让两页配不上对，
 * 控件就只会各淡各的。
 */
object TideisleBarIds {

    /** 顶栏右侧第一个控件：每页的主要动作。 */
    const val PRIMARY: String = "tideisle.primary"

    /** 顶栏右侧第二个控件：次要动作。 */
    const val SECONDARY: String = "tideisle.secondary"
}
