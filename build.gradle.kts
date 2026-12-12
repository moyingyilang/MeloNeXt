// 顶层构建。插件版本统一从 gradle/libs.versions.toml 取。
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    // :shared 是纯 Kotlin/JVM 模块（不含任何 Android 依赖），日后桌面端按同一份源码引入即可
    alias(libs.plugins.kotlin.jvm) apply false
}
