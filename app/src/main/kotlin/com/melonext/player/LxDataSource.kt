package com.melonext.player

import android.content.Context
import android.net.Uri
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.common.C
import com.melonext.shared.model.Quality
import okhttp3.OkHttpClient

/**
 * 播放用的 DataSource：把 `melonext://song/<uid>` 解析成真实直链再交给 OkHttp。
 *
 * 为什么拖到"真要读数据"这一刻才解析：
 *
 *  1. 直链有时效（通常几分钟），入队时全解析完，轮到第 20 首时早过期了；
 *  2. 解析要打网络请求，提前解析等于一次点播打十几次请求；
 *  3. 很多源需要 `Referer`/`User-Agent` 之类的请求头，只有解析结果知道要带什么。
 *
 * `open()` 跑在 ExoPlayer 的加载线程上，是阻塞可接受的，所以这里直接 `runBlocking`。
 */
class MeloDataSourceFactory(
    private val context: Context,
    private val client: OkHttpClient,
    /** 期望音质；界面里选了"最高可用"时传源支持的最高档。 */
    private val qualityProvider: () -> Quality,
) : DataSource.Factory {
    override fun createDataSource(): DataSource =
        MeloDataSource(context.applicationContext, client, qualityProvider)
}

private class MeloDataSource(
    private val context: Context,
    private val client: OkHttpClient,
    private val qualityProvider: () -> Quality,
) : BaseDataSource(/* isNetwork = */ true) {

    private var delegate: DataSource? = null
    private var currentUri: Uri? = null

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        val realUri: Uri
        val headers: Map<String, String>

        if (uri.scheme == SCHEME) {
            transferInitializing(dataSpec)
            val uid = Uri.decode(uri.lastPathSegment.orEmpty())
            val resolved = PlaybackResolver.resolveBlocking(uid, qualityProvider())
            realUri = Uri.parse(resolved.url)
            headers = resolved.headers
            currentUri = realUri
        } else {
            realUri = uri
            headers = emptyMap()
        }

        // DefaultDataSource 会按 scheme 分流：file/content 走本地读，http(s) 交给上面的 OkHttp。
        // 下载好的歌是 file://，不经过这一层的话会被当成网络请求发出去。
        val source = DefaultDataSource(
            context,
            OkHttpDataSource.Factory(client)
                .setDefaultRequestProperties(headers)
                .createDataSource(),
        )
        delegate = source
        return source.open(dataSpec.withUri(realUri))
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        delegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

    override fun getUri(): Uri? = currentUri

    override fun close() {
        runCatching { delegate?.close() }
        delegate = null
        currentUri = null
        transferEnded()
    }

    companion object {
        const val SCHEME = "melonext"
    }
}
