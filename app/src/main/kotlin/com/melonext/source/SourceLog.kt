package com.melonext.source

import android.util.Log
import java.util.concurrent.ConcurrentHashMap

/**
 * 音源相关日志的统一出口。
 *
 * 音源脚本的日志不能直接丢进 logcat 就完事：用户报告"某首歌放不了"时，
 * 需要能翻到脚本的报错。这里保留**每个脚本最近 200 条**在内存里，设置页可以查看，
 * 同时仍然写一份到 logcat。
 */
object SourceLog {

    private const val MAX_PER_SOURCE = 200

    data class Entry(val source: String, val level: String, val message: String, val at: Long)

    private val buffer = ConcurrentHashMap<String, ArrayDeque<Entry>>()

    fun log(source: String, level: String, message: String) {
        val entry = Entry(source, level, message, System.currentTimeMillis())
        val deque = buffer.getOrPut(source) { ArrayDeque<Entry>() }
        synchronized(deque) {
            deque.addLast(entry)
            while (deque.size > MAX_PER_SOURCE) deque.removeFirst()
        }
        when (level) {
            "error" -> Log.e("LxScript", "[$source] $message")
            "warn" -> Log.w("LxScript", "[$source] $message")
            else -> Log.d("LxScript", "[$source] $message")
        }
    }

    fun entries(source: String): List<Entry> {
        val deque = buffer[source] ?: return emptyList()
        synchronized(deque) { return deque.toList() }
    }

    fun clear(source: String) {
        buffer.remove(source)
    }
}
