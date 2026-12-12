MeloNeXt 的来源与致谢
=====================

本项目是**独立实现**的一款音乐播放器，不是任何上游项目的官方版本。

一、功能与音源协议参考：LX Music（lx-music-mobile）
---------------------------------------------------
- 项目：https://github.com/lyswhut/lx-music-mobile
- 许可：Apache License 2.0
- 本项目参考/移植了它的**功能结构与自定义音源脚本协议**（`lx.request` / `lx.on` /
  `lx.send` / `EVENT_NAMES` 这一套事件协议，以及各内置音源的接口调用方式）。
  内置音源的实现是**用 Kotlin 重写**的，没有直接复制其 JavaScript 源码；
  但接口地址、参数格式、签名规则来自该项目的公开实现。
- 按 Apache-2.0 的要求：上述被参考的部分保留其原有版权与许可声明，
  相关代码文件在头部注明来源。本项目整体以 AGPL-3.0-or-later 发布。

二、界面设计体系：JMNeXt
------------------------
- 项目：https://github.com/moyingyilang/JMNeXt
- 许可：AGPL-3.0-only
- 本项目的 `ui/theme`（设计令牌、四套表面工艺、玻璃/模糊/颗粒/连续圆角）与若干
  通用组件（GlassSurface、AmbientBackdrop、悬浮胶囊底栏等）**直接移植**自该项目，
  与其同源、同许可家族。移植后的代码沿用 AGPL-3.0。

三、第三方库
------------
- Jetpack Compose / Media3 / OkHttp / kotlinx.serialization / Coil / Haze：各自的原许可
- QuickJS（app.cash.quickjs）：MIT
- AOSP Material Icons：Apache-2.0
