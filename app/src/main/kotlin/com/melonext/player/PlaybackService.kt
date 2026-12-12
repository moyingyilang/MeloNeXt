package com.melonext.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.melonext.MainActivity
import com.melonext.data.net.Http
import com.melonext.shared.model.Quality

/**
 * 播放服务。
 *
 * 为什么要有 Service 而不是在 Activity 里建 ExoPlayer：
 * 后台播放、通知栏与锁屏控制、蓝牙耳机按键、切后台不被回收 —— 这些都要求播放器
 * 活在一个前台服务里。Media3 的 [MediaSessionService] 把"前台服务 + 媒体通知 +
 * 会话"这一整套接好了，界面只需要一个 MediaController。
 *
 * 界面**不持有** ExoPlayer：Activity 可能被销毁重建，播放器不该跟着走。
 */
class PlaybackService : MediaSessionService() {

    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val exo = ExoPlayer.Builder(this)
            // 播放地址是 melonext://song/<uid>，由 MeloDataSource 在真正读取时解析成直链
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(MeloDataSourceFactory(this, Http.client) { maxQuality }),
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            // 拔耳机/蓝牙断开自动暂停：不这么做，音乐会在扬声器里外放
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player = exo

        // 点通知回到应用
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        mediaSession = MediaSession.Builder(this, exo)
            .setSessionActivity(sessionActivity)
            .setCallback(SessionCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    /**
     * 从最近任务里划掉应用时：还在播就继续保持（用户可能只是清一下列表），
     * 已经暂停就停掉服务 —— 否则通知栏会留一个"假播放"。
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        player = null
        super.onDestroy()
    }

    private inner class SessionCallback : MediaSession.Callback

    private val maxQuality: Quality
        get() = PlaybackSettings.quality
}
