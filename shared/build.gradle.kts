// :shared —— 纯 JVM 数据层（模型 / 音源定义 / 歌词解析 / HTTP）。
//
// 这里**不出现任何 Android 依赖**：日后加桌面端时，桌面构建可以按路径直接引入这份源码
// （JMNeXt 就是这么做的），容器里也能脱离 Android SDK 单独编译验证。
plugins {
    id("org.jetbrains.kotlin.jvm")
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

dependencies {
    // api 而不是 implementation：这些类型会出现在 :app 的公开签名里
    api(libs.kotlinx.serialization.json)
    api(libs.kotlinx.coroutines.core)
    api(libs.okhttp)
    api(libs.retrofit)
    api(libs.retrofit.serialization)

    testImplementation(libs.junit)
}
