package com.kingzcheung.xime.association

import android.content.Context
import android.util.Log
import com.kingzcheung.xime.rime.RimeEngine
import com.kingzcheung.xime.settings.DictionaryHelper
import com.kingzcheung.xime.settings.SchemaManager
import com.kingzcheung.xime.settings.UserDictIoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 纯本地联想引擎：按当前方案加载本地 `.dict.yaml` 与 `<词典名>.userdb`，
 * 不加载 AI 模型、不依赖插件。
 *
 * 用户词库只在首次加载时读取一次（读取 userdb 会重建输入会话，不能在上屏热路径里
 * 反复触发）；之后新上屏的多字词增量加入内存索引。
 */
internal object LocalAssociationEngine {
    private const val TAG = "LocalAssociationEngine"

    private data class Loaded(
        val schemaId: String,
        val dictName: String,
        val index: LocalAssociationIndex,
        @Volatile var userDictLoaded: Boolean,
    )

    private val mutex = Mutex()

    @Volatile
    private var loaded: Loaded? = null

    suspend fun ensureLoaded(context: Context, schemaId: String): LocalAssociationIndex? {
        if (schemaId.isBlank()) return null
        val appContext = context.applicationContext
        val current = loaded
        if (current != null && current.schemaId == schemaId) {
            // 初始化时引擎尚未就绪导致用户词库没读到：首次联想时补读一次
            if (!current.userDictLoaded && RimeEngine.isInitialized()) {
                mutex.withLock {
                    val again = loaded
                    if (again != null && again.schemaId == schemaId && !again.userDictLoaded) {
                        loadUserWords(appContext, again)
                    }
                }
            }
            return current.index
        }
        return mutex.withLock {
            val again = loaded
            if (again != null && again.schemaId == schemaId) return@withLock again.index
            val dictName = SchemaManager.getReferencedDictName(appContext, schemaId) ?: schemaId
            val localEntries = withContext(Dispatchers.IO) {
                DictionaryHelper.loadDictionary(appContext, schemaId)
            }
            val state = Loaded(
                schemaId = schemaId,
                dictName = dictName,
                index = LocalAssociationIndex.build(localEntries, emptyList()),
                userDictLoaded = false,
            )
            loaded = state
            if (RimeEngine.isInitialized()) {
                loadUserWords(appContext, state)
            }
            state.index
        }
    }

    private suspend fun loadUserWords(context: Context, state: Loaded) {
        val entries = withContext(Dispatchers.IO) {
            runCatching { UserDictIoManager.readEntries(state.dictName) }
                .onFailure { Log.w(TAG, "Failed to read user dict ${state.dictName}", it) }
                .getOrNull()
        }
        if (entries == null) return
        for (entry in entries) {
            val word = entry.word.trim()
            if (word.codePointCount(0, word.length) >= 2) {
                state.index.addUserWord(word, entry.weight ?: 1)
            }
        }
        state.userDictLoaded = true
    }

    suspend fun predictResult(
        context: Context,
        schemaId: String,
        contextText: String,
        limit: Int,
    ): LocalAssociationResult {
        val index = ensureLoaded(context, schemaId) ?: return LocalAssociationResult()
        return withContext(Dispatchers.Default) { index.predictResult(contextText, limit) }
    }

    /** 记录新上屏的多字词，立即可作为联想候选，无需重建索引。 */
    fun recordCommitted(text: String) {
        val state = loaded ?: return
        val cpCount = text.codePointCount(0, text.length)
        if (cpCount < 2 || cpCount > LocalAssociationIndex.MAX_WORD_LENGTH) return
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (!Character.isLetter(cp)) return
            i += Character.charCount(cp)
        }
        state.index.addUserWord(text, 1)
    }

    /** 用户词库内容变更后清空缓存，下次联想按新词库重建。 */
    fun invalidate() {
        loaded = null
    }
}
