# MeloNeXt

用**纯 Kotlin** 重写的音乐播放器，界面沿用 [JMNeXt](https://github.com/moyingyilang/JMNeXt) 那套
Compose 玻璃设计体系；功能与自定义音源协议对齐 [LX Music](https://github.com/lyswhut/lx-music-mobile)。

> 状态：**早期开发中**（0.1.0-dev），目前能装、能改外观，播放与音源正在接。

## 为什么重写

原来的 lx-music-mobile 是 React Native：约 3.8 万行 JS + 一套原生桥。它很能打，但

- JS 引擎常驻内存、启动慢，列表滚动与切歌在低端机上可感知地卡；
- 播控、通知、文件、密码学全要走桥，每加一个功能都要在三端各写一遍；
- 界面是 RN 的那套排版，跟 Android 原生观感始终隔一层。

这里换成 **Kotlin + Compose + Media3**：UI 与播放器同进程、同线程模型，没有 JS 桥；
数据层写成纯 JVM 模块，日后接桌面端可以直接复用源码。

**没有任何 Python。** 唯一的脚本运行时是内嵌的 QuickJS —— 那是为了跑 lx 的音源脚本，
属于"插件能力"，不是应用的技术栈。

## 外观

一套令牌系统产出四种表面工艺，都支持深浅色：

| 工艺 | 像谁 | 特征 |
|---|---|---|
| `WindowGlass` | Windows 11 亚克力 | 8dp 圆角、发丝描边、真实背景模糊、颗粒质感 |
| `FlatBlur` | 纯磨砂 | 只留模糊：无描边、无高光、无颗粒 |
| `Miuix` | HyperOS / MIUI | 大圆角实心卡片、连续圆角、弹性按压 |
| `Material` | Material You 3 | 按 M3 颜色角色分层，可跟随系统动态取色 |

在此之上还可以叠：动效性格（标准 / Plasma / HyperOS）、玻璃质量三档、通透模式、
悬浮胶囊底栏、莫奈取色套用到模糊、背景跟随封面（模糊半径可调，0 = 清晰）。

## 技术栈

| 层 | 方案 |
|---|---|
| UI | Jetpack Compose (M3) + 自研令牌体系 + Haze 真实背景模糊 |
| 播放 | Media3 ExoPlayer + MediaSessionService（通知栏 / 锁屏 / 蓝牙 / 后台） |
| 网络 | OkHttp；数据层纯 JVM，可跨平台复用 |
| 序列化 | kotlinx.serialization |
| 图片 | Coil 3 |
| 音源脚本 | 内嵌 QuickJS（`app.cash.quickjs`），完整实现 lx 的 `lx.request` / `lx.on` / `lx.send` 协议 |
| 存储 | JSON 文件（设置 / 歌单），无注解处理器 |

## 音源

- **自定义音源**：直接导入 lx 生态的 `.js` 音源脚本（`EVENT_NAMES.inited` /
  `request` / `musicUrl` / `lyric` / `pic`），跑在独立的 QuickJS 沙箱里，
  网络请求由宿主代理。
- **内置音源**：用 Kotlin 逐个重写（不需要 JS 运行时也能用）。

## 构建

```bash
./gradlew :app:assembleDebug
```

需要 JDK 17、Android SDK（compileSdk 37）。在 arm64 设备上本机构建时，
aapt2 要指向 arm64 版本：

```properties
# ~/.gradle/gradle.properties
android.aapt2FromMavenOverride=/opt/android-sdk/build-tools/36.0.0/aapt2
```

## 路线图

- [x] 项目骨架、四套外观、设置页、背景跟随封面
- [x] 播放服务（Media3 + 后台播放 + 通知）+ 迷你播放条 + 播放页
- [x] 内置音源：酷我（搜索 / 歌词 / 封面，接口已实测可用）
- [x] 自定义音源脚本：QuickJS 宿主 + 导入界面（`lx.request`/`on`/`send` + crypto/buffer/zlib 桥）
- [x] LRC 解析器（多时间戳、翻译行、逐字歌词、offset）+ 单元测试
- [x] 播放页歌词（随进度滚动、点行跳转、二分定位）+ 收藏到歌单
- [x] 歌单：新建 / 添加 / 移出 / 全部播放（JSON 持久化）
- [x] 下载：直链落盘 + 进度 + 本地播放（file:// 走 DefaultDataSource）
- [x] 两套版式切换（JMNeXt 悬浮胶囊 / lx 贴底标签栏 + 紧凑列表）
- [ ] 榜单 / 热搜 / 歌单详情
- [ ] 本地音乐（MediaStore 扫描）
- [ ] 桌面歌词
- [ ] 桌面端（复用 `:shared`）

## 许可

**AGPL-3.0-or-later**，见 [LICENSE](LICENSE)。修改后的版本如果对外提供服务，
也需要以同一许可开放源代码。

界面设计体系与部分组件移植自 [JMNeXt](https://github.com/moyingyilang/JMNeXt)
（同为 AGPL-3.0）；音源协议与接口参考自 [LX Music](https://github.com/lyswhut/lx-music-mobile)
（Apache-2.0）。详见 [CREDITS.md](CREDITS.md)。

本项目与 LX Music 官方无关。
