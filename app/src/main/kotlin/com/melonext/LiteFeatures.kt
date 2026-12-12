package com.melonext

/**
 * "lite" 变体开关。
 *
 * JMNeXt 用它把低性能设备上的玻璃、动效整段编译掉。本应用暂时只有一档，
 * 但主题/组件里已经读这个常量（编译期常量 → R8 能把分支整段删掉），
 * 保持为 `true`，日后要出精简包时只改这两行。
 */
object LiteFeatures {
    const val ENABLED: Boolean = false

    /** 列表条目进出场动画。关掉能减少滚动时的逐帧重排（低端机的抖动来源）。 */
    const val itemAnimations: Boolean = true
}
