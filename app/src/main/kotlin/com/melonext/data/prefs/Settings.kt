package com.melonext.data.prefs

import android.content.Context
import com.melonext.ui.UiLayout
import com.melonext.ui.UiOptions
import com.melonext.ui.components.GlassQuality
import com.melonext.ui.components.LoadingAnim
import com.melonext.ui.theme.MotionStyle
import com.melonext.ui.theme.ThemeStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** 深浅色偏好。 */
enum class ThemeMode { Auto, Light, Dark }

/**
 * 应用设置。
 *
 * **全部字段都有默认值，读失败就是默认设置** —— 一个脏字段不该让应用起不来
 * （JMNeXt 有过 "release 包一启动就崩" 的教训，那种问题最不该发生在设置上）。
 *
 * 枚举一律按 `name` 存字符串：这样以后重排枚举顺序、加新取值都不会读崩旧配置。
 */
@Serializable
data class AppSettings(
    val themeMode: String = ThemeMode.Auto.name,
    /** 表面工艺（ThemeStyle.name）。 */
    val style: String = ThemeStyle.Default.name,
    /** 强调色（0 = 用风格自带的那套；否则 0xAARRGGBB）。 */
    val accentColor: Long = 0,
    /** Material 动态取色。 */
    val dynamicColor: Boolean = false,

    val uiLayout: String = UiLayout.Bento.name,
    val motionStyle: String = MotionStyle.Standard.name,
    val glassQuality: String = GlassQuality.Medium.name,
    val loadingAnim: String = LoadingAnim.Classic.name,
    val floatingBottomBar: Boolean = true,
    val monetBlur: Boolean = false,
    val ultraTranslucent: Boolean = false,
    val predictiveBack: Boolean = false,

    /** 背景：Gradient / Solid / Image / Cover。 */
    @SerialName("backdropMode") val backdropMode: String = "Cover",
    /** 用户挑的背景图（content:// 或 https）。 */
    val backdropUrl: String? = null,
    val backdropSolid: Long = 0,
    val backdropBlur: Int = 24,
    val backdropDim: Float = 0.12f,
) {
    /** 深浅色（宽容解析：脏值当成跟随系统）。 */
    fun themeModeOrDefault(): ThemeMode =
        runCatching { ThemeMode.valueOf(themeMode) }.getOrDefault(ThemeMode.Auto)

    fun toUiOptions() = UiOptions(
        floatingBottomBar = floatingBottomBar,
        monetBlur = monetBlur,
        ultraTranslucent = ultraTranslucent,
        predictiveBack = predictiveBack,
        motionStyle = MotionStyle.fromName(motionStyle),
        glassQuality = runCatching { GlassQuality.valueOf(glassQuality) }.getOrDefault(GlassQuality.Medium),
        loadingAnim = runCatching { LoadingAnim.valueOf(loadingAnim) }.getOrDefault(LoadingAnim.Classic),
        uiLayout = runCatching { UiLayout.valueOf(uiLayout) }.getOrDefault(UiLayout.Bento),
    )
}

/**
 * 设置的唯一来源：内存里一份 [StateFlow]，落盘是异步的。
 *
 * 为什么不用 DataStore：这里是一整块 `@Serializable` 的对象，改动几乎总是「改一两个字段」，
 * 一个 JSON 文件 + 整体重写已经完全够用，而且桌面端能原样复用（不依赖 Android）。
 */
object SettingsStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val _state = MutableStateFlow(AppSettings())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    private var file: File? = null

    /** 在 Application 里调用一次。读不出来就用默认值，不抛。 */
    fun init(context: Context) {
        val f = File(context.filesDir, "settings.json")
        file = f
        _state.value = runCatching {
            if (f.exists()) json.decodeFromString(AppSettings.serializer(), f.readText()) else AppSettings()
        }.getOrDefault(AppSettings())
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_state.value)
        if (next == _state.value) return
        _state.value = next
        save(next)
    }

    /**
     * 落盘。串行化到一条 IO 线程上：连续改几个开关时不会出现两次写交叉，
     * 也保证「后改的赢」；先写临时文件再 rename，避免中途被杀留下半个 JSON。
     */
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private fun save(settings: AppSettings) {
        val f = file ?: return
        writeScope.launch {
            runCatching {
                val text = json.encodeToString(AppSettings.serializer(), settings)
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(f)) {
                    f.writeText(text)
                    tmp.delete()
                }
            }
        }
    }
}
