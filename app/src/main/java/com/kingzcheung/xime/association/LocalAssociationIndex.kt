package com.kingzcheung.xime.association

import com.kingzcheung.xime.settings.DictEntry

/** 本地联想候选词条：词、权重、是否来自用户词库。 */
internal data class LocalAssocEntry(
    val word: String,
    val weight: Int,
    val isUser: Boolean,
)

/**
 * 本地联想结果：[prefix] 是本次匹配的上文后缀（选中候选时只补候选去掉该前缀的缺失部分），
 * [candidates] 是以该前缀开头的完整多字词。
 */
internal data class LocalAssociationResult(
    val prefix: String = "",
    val candidates: List<String> = emptyList(),
)

/**
 * 纯本地联想索引：按上屏文本末尾的后缀（优先更长前缀，回退到末字），
 * 从本地词典与用户词库中挑出以该后缀开头的更长多字词。
 * 纯 Kotlin，无 Android/引擎依赖，便于单测。
 */
internal class LocalAssociationIndex(
    private val localByFirst: Map<Int, List<LocalAssocEntry>>,
    userByFirst: Map<Int, List<LocalAssocEntry>>,
) {
    private val lock = Any()
    private val userByFirst: MutableMap<Int, MutableList<LocalAssocEntry>> =
        userByFirst.mapValuesTo(HashMap()) { it.value.toMutableList() }
    private val userWords = HashSet<String>()

    init {
        userByFirst.values.forEach { list -> list.forEach { userWords.add(it.word) } }
    }

    /** 运行时新上屏的多字词增量加入用户词条（权重高于本地词典）。 */
    fun addUserWord(word: String, weight: Int = 1) {
        val cpCount = word.codePointCount(0, word.length)
        if (cpCount < 2 || cpCount > MAX_WORD_LENGTH) return
        if (!isAllLetters(word)) return
        synchronized(lock) {
            if (!userWords.add(word)) return
            val first = word.codePointAt(0)
            userByFirst.getOrPut(first) { mutableListOf() }
                .add(LocalAssocEntry(word, weight.coerceAtLeast(1), true))
        }
    }

    /**
     * 根据上屏上下文取联想词：从上屏末尾最长 8 个码点的后缀开始，取第一个能匹配到
     * 更长词条的后缀（最长前缀优先，找不到再回退到更短后缀），按用户词/权重排序，
     * 去重后最多返回 [limit] 条。已在上屏文本末尾的词不重复推荐。
     */
    fun predictResult(contextText: String, limit: Int): LocalAssociationResult {
        if (contextText.isEmpty() || limit <= 0) return LocalAssociationResult()
        val suffixes = suffixesOf(contextText)
        val hasUserWords = synchronized(lock) { userByFirst.isNotEmpty() }
        if (localByFirst.isEmpty() && !hasUserWords) return LocalAssociationResult()

        for (suffix in suffixes) {
            val firstCp = suffix.codePointAt(0)
            val user = synchronized(lock) { userByFirst[firstCp]?.toList() }.orEmpty()
            val local = localByFirst[firstCp].orEmpty()
            if (user.isEmpty() && local.isEmpty()) continue
            val bestScore = LinkedHashMap<String, Long>()
            for (entry in user) {
                offer(entry, contextText, suffix, bestScore)
            }
            for (entry in local) {
                offer(entry, contextText, suffix, bestScore)
            }
            if (bestScore.isNotEmpty()) {
                return LocalAssociationResult(
                    prefix = suffix,
                    candidates = bestScore.entries
                        .sortedByDescending { it.value }
                        .take(limit)
                        .map { it.key },
                )
            }
        }
        return LocalAssociationResult()
    }

    fun predict(contextText: String, limit: Int): List<String> =
        predictResult(contextText, limit).candidates

    private fun suffixesOf(contextText: String): List<String> {
        val asc = ArrayList<String>(MAX_SUFFIX_CODE_POINTS)
        var start = contextText.length
        repeat(MAX_SUFFIX_CODE_POINTS) {
            if (start <= 0) return@repeat
            val cp = contextText.codePointBefore(start)
            start -= Character.charCount(cp)
            asc.add(contextText.substring(start))
        }
        // 最长后缀在前，保证长前缀匹配优先
        return asc.asReversed()
    }

    private fun offer(
        entry: LocalAssocEntry,
        contextText: String,
        suffix: String,
        bestScore: MutableMap<String, Long>,
    ) {
        val word = entry.word
        if (word.length <= suffix.length) return
        if (contextText.endsWith(word) || !word.startsWith(suffix)) return
        val base = if (entry.isUser) {
            USER_BASE_SCORE + entry.weight.coerceAtMost(999) * 1000L
        } else {
            entry.weight.coerceAtLeast(1).coerceAtMost(999) * 1000L
        }
        // 固定使用当前后缀长度评分，保证同前缀候选按权重排序
        val score = base + suffix.codePointCount(0, suffix.length) * 2000L - word.length
        val old = bestScore[word]
        if (old == null || score > old) bestScore[word] = score
    }

    companion object {
        const val MAX_WORD_LENGTH = 16
        private const val MAX_SUFFIX_CODE_POINTS = 8
        private const val DEFAULT_WEIGHT = 10
        private const val USER_BASE_SCORE = 100_000_000L

        fun build(localEntries: List<DictEntry>, userEntries: List<DictEntry>): LocalAssociationIndex {
            return LocalAssociationIndex(
                localByFirst = group(localEntries, isUser = false),
                userByFirst = group(userEntries, isUser = true),
            )
        }

        private fun isAllLetters(word: String): Boolean {
            var i = 0
            while (i < word.length) {
                val cp = word.codePointAt(i)
                if (!Character.isLetter(cp)) return false
                i += Character.charCount(cp)
            }
            return true
        }

        private fun group(entries: List<DictEntry>, isUser: Boolean): Map<Int, List<LocalAssocEntry>> {
            // 同一词可能在码表里出现多次（不同编码/权重），按词去重并保留最高权重
            val weights = LinkedHashMap<String, Int>()
            for (entry in entries) {
                val word = entry.word.trim()
                val cpCount = word.codePointCount(0, word.length)
                if (cpCount < 2 || cpCount > MAX_WORD_LENGTH) continue
                if (!isAllLetters(word)) continue
                val weight = (entry.weight ?: DEFAULT_WEIGHT).coerceAtLeast(1)
                val old = weights[word]
                if (old == null || weight > old) weights[word] = weight
            }
            val out = HashMap<Int, MutableList<LocalAssocEntry>>()
            for ((word, weight) in weights) {
                val first = word.codePointAt(0)
                out.getOrPut(first) { mutableListOf() }.add(LocalAssocEntry(word, weight, isUser))
            }
            return out
        }
    }
}
