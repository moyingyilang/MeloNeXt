package com.melonext

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.melonext.data.prefs.SettingsStore
import com.melonext.ui.AppRoot

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // 设置在挂 Compose 之前读出来：第一帧就该是用户选的那套外观，
        // 不能先闪一下默认主题再变。
        SettingsStore.init(this)
        setContent { AppRoot() }
    }
}
