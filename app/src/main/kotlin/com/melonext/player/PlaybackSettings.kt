package com.melonext.player

import com.melonext.shared.model.Quality

/**
 * 播放的全局开关。
 *
 * 单独放一个对象而不是塞进设置：DataSource 在**服务进程**里读它（`open()` 那一刻
 * 才知道要什么音质），设置界面在 Activity 里写它。两边都不需要跨进程通信 ——
 * 服务与应用在同一进程，只是生命周期不同。
 */
object PlaybackSettings {
    /** 期望音质。选中的档位该源不支持时，解析层会退到源支持的最好一档。 */
    @Volatile
    var quality: Quality = Quality.K320
}
