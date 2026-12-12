import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}

/** 产品版本：主.次.修订（发布前与用户确认）。 */
val PRODUCT_VERSION = "0.1.0"
private val VERSION_PARTS = PRODUCT_VERSION.split(".").map { it.toInt() }
val VERSION_MAJOR = VERSION_PARTS[0]
val VERSION_MINOR = VERSION_PARTS[1]
val VERSION_PATCH = VERSION_PARTS[2]

android {
    namespace = "com.melonext"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.melonext"
        minSdk = 24
        targetSdk = 36
        // versionCode 与 versionName 从同一处推导，避免两者对不上
        versionCode = VERSION_MAJOR * 1_000_000 + VERSION_MINOR * 10_000 + VERSION_PATCH * 100
        versionName = PRODUCT_VERSION
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                val configured = file(keystoreProps.getProperty("storeFile"))
                storeFile = configured.takeIf { it.exists() }
                    ?: File(System.getenv("HOME") ?: "/root", ".android/melonext-release.jks")
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePropsFile.exists()) signingConfig = signingConfigs.findByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    // lintVital 在真机上要几十秒，且与"能不能装"无关，日常构建不跑
    lint {
        checkReleaseBuilds = false
    }

    packaging {
        resources {
            excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
        }
    }

    buildFeatures {
        compose = true
    }

    kotlin {
        jvmToolchain(17)
    }
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // 玻璃：采样背后已绘制的内容做真模糊
    implementation(libs.haze)
    implementation(libs.haze.blur)

    // 播放内核：ExoPlayer + MediaSession（通知栏 / 锁屏 / 蓝牙 / 后台播放）
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource.okhttp)

    // lx 音源脚本运行时：QuickJS（自带各 ABI 的 .so，不需要 NDK）
    implementation(libs.quickjs)

    testImplementation(libs.junit)
}
