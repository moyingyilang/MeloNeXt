package com.melonext.source

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 音源脚本管理：导入、启用、卸载。
 *
 * 脚本存在 `filesDir/scripts/<id>.js`，元信息从脚本头部的 JSDoc 注释里读
 * （`@name` / `@description` / `@version` / `@author` / `@homepage`）——
 * 这与 lx 完全一致，所以用户从任何地方拿到的 `.js` 都能直接导入。
 *
 * **同一时刻只跑一个脚本**：这是 lx 的约定（一个脚本声明多个平台）。
 * 多脚本并行会让"同一平台有两个来源"的取舍变复杂，先不做。
 */
object ScriptManager {

    @Serializable
    data class ScriptMeta(
        val id: String,
        val name: String,
        val description: String = "",
        val version: String = "",
        val author: String = "",
        val homepage: String = "",
        val fileName: String,
        val importedAt: Long = System.currentTimeMillis(),
    )

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    private val _installed = MutableStateFlow<List<ScriptMeta>>(emptyList())
    val installed: StateFlow<List<ScriptMeta>> = _installed.asStateFlow()

    private val _activeId = MutableStateFlow<String?>(null)
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    private val _activeSources = MutableStateFlow<List<ScriptSource>>(emptyList())
    val activeSources: StateFlow<List<ScriptSource>> = _activeSources.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var engine: UserApiEngine? = null
    private var dir: File? = null
    private var metaFile: File? = null
    /** 上次启用的脚本 id（与 index.json 分开存：它只是"当前选择"，丢了不影响脚本本身）。 */
    private var activeFile: File? = null

    fun init(context: Context) {
        val d = File(context.filesDir, "scripts").apply { mkdirs() }
        dir = d
        metaFile = File(d, "index.json")
        activeFile = File(d, "active.txt")
        _activeId.value = activeFile?.takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.isNotBlank() }
        _installed.value = runCatching {
            val f = metaFile!!
            if (f.exists()) json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(ScriptMeta.serializer()), f.readText())
            else emptyList()
        }.getOrDefault(emptyList())
    }

    /** 从文本导入一个脚本。文件名用 `@name` 生成，重名时追加序号。 */
    fun import(text: String): Result<ScriptMeta> = runCatching {
        val d = dir ?: error("未初始化")
        val header = parseHeader(text)
        require(header.name.isNotBlank()) { "脚本缺少 @name 元信息" }
        require(text.contains("lx.") || text.contains("EVENT_NAMES")) { "这看起来不是 lx 音源脚本" }

        val id = header.name.hashCode().toUInt().toString(16) + "-" + System.currentTimeMillis().toString(36)
        val fileName = "$id.js"
        File(d, fileName).writeText(text)

        val meta = ScriptMeta(
            id = id,
            name = header.name,
            description = header.description,
            version = header.version,
            author = header.author,
            homepage = header.homepage,
            fileName = fileName,
        )
        _installed.value = _installed.value + meta
        persist()
        meta
    }

    fun remove(id: String) {
        val d = dir ?: return
        _installed.value.firstOrNull { it.id == id }?.let { File(d, it.fileName).delete() }
        _installed.value = _installed.value.filterNot { it.id == id }
        if (_activeId.value == id) {
            deactivate()
            _activeId.value = null
            activeFile?.delete()
        }
        persist()
    }

    /** 启用某个脚本：建虚拟机、执行、读它在 inited 里声明的平台。 */
    suspend fun activate(id: String): Result<List<UserApiEngine.DeclaredSource>> {
        val d = dir ?: return Result.failure(IllegalStateException("未初始化"))
        val meta = _installed.value.firstOrNull { it.id == id }
            ?: return Result.failure(IllegalStateException("脚本不存在"))
        val text = File(d, meta.fileName).let { if (it.exists()) it.readText() else return Result.failure(IllegalStateException("脚本文件丢失")) }

        deactivate()
        val e = UserApiEngine(
            info = UserApiEngine.ApiInfo(
                id = meta.id,
                name = meta.name,
                description = meta.description,
                version = meta.version,
                author = meta.author,
                homepage = meta.homepage,
            ),
            script = text,
        )
        val started = e.start()
        if (started.isFailure) {
            e.close()
            _lastError.value = started.exceptionOrNull()?.message
            return Result.failure(started.exceptionOrNull() ?: IllegalStateException("脚本启动失败"))
        }
        engine = e
        _activeId.value = id
        activeFile?.writeText(id)
        _lastError.value = null
        _activeSources.value = e.sources.value.map { ScriptSource(e, it) }
        return Result.success(e.sources.value)
    }

    fun deactivate() {
        engine?.close()
        engine = null
        _activeSources.value = emptyList()
    }

    /** 启动时恢复上次的选择；失败只记错误，不影响应用可用性。 */
    suspend fun restoreActive(): Result<List<UserApiEngine.DeclaredSource>>? {
        val id = _activeId.value ?: return null
        return activate(id)
    }

    private fun persist() {
        val f = metaFile ?: return
        runCatching {
            f.writeText(json.encodeToString(kotlinx.serialization.builtins.ListSerializer(ScriptMeta.serializer()), _installed.value))
        }
    }

    private data class Header(
        val name: String = "",
        val description: String = "",
        val version: String = "",
        val author: String = "",
        val homepage: String = "",
    )

    /** 读脚本头部的 `@name` 之类的注释块（不执行脚本）。 */
    private fun parseHeader(text: String): Header {
        fun field(vararg keys: String): String {
            for (k in keys) {
                val m = Regex("""@$k\s+([^\r\n*]+)""").find(text) ?: continue
                return m.groupValues[1].trim()
            }
            return ""
        }
        return Header(
            name = field("name"),
            description = field("description", "desc"),
            version = field("version"),
            author = field("author", "by"),
            homepage = field("homepage", "repository", "repo"),
        )
    }
}
