package com.kingzcheung.xime.association

import com.kingzcheung.xime.settings.DictEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAssociationIndexTest {

    private fun local(vararg words: String, weight: Int = 10) =
        words.map { DictEntry(it, "code", weight) }

    @Test
    fun `predicts longer multi-char words starting with last committed char`() {
        val index = LocalAssociationIndex.build(
            localEntries = local("中国", "中间", "中心", "国家") + DictEntry("中", "k", 30),
            userEntries = emptyList(),
        )
        val result = index.predict("中", 10)
        assertTrue(result.containsAll(listOf("中国", "中间", "中心")))
        assertFalse("单字不应进入联想", result.contains("中"))
        assertFalse("不同首字的词不应出现", result.contains("国家"))
    }

    @Test
    fun `user words rank before local words`() {
        val index = LocalAssociationIndex.build(
            localEntries = local("中国", "中间", weight = 30),
            userEntries = listOf(DictEntry("中关村", "k", 1)),
        )
        val result = index.predict("中", 10)
        assertEquals("中关村", result.first())
    }

    @Test
    fun `prefers longest matching prefix and reports it for suffix-only commit`() {
        val index = LocalAssociationIndex.build(
            localEntries = local("中国", "中国人民", "中国人", "国家"),
            userEntries = emptyList(),
        )
        val result = index.predictResult("我爱中国", 10)
        assertEquals("中国", result.prefix)
        assertEquals(setOf("中国人民", "中国人"), result.candidates.toSet())
        assertFalse("更长前缀命中时不应混入只匹配末字的候选", result.candidates.contains("国家"))
        assertEquals("人民", "中国人民".removePrefix(result.prefix))

        // 单字上文“中”：选中“中国”时只补缺失的“国”
        val single = index.predictResult("中", 10)
        assertEquals("中", single.prefix)
        assertEquals("国", "中国".removePrefix(single.prefix))
    }

    @Test
    fun `falls back to last char when longer prefix has no words`() {
        val index = LocalAssociationIndex.build(
            localEntries = local("国家", "国人"),
            userEntries = emptyList(),
        )
        val result = index.predictResult("中国", 10)
        assertEquals("国", result.prefix)
        assertEquals(setOf("国家", "国人"), result.candidates.toSet())
    }

    @Test
    fun `deduplicates same word from multiple entries and respects limit`() {
        val index = LocalAssociationIndex.build(
            localEntries = listOf(
                DictEntry("中国", "k", 10),
                DictEntry("中国", "kh", 30),
                DictEntry("中间", "k", 10),
                DictEntry("中心", "k", 10),
            ),
            userEntries = listOf(DictEntry("中国", "k", 5)),
        )
        val result = index.predict("中", 2)
        assertEquals(2, result.size)
        assertEquals(result.distinct(), result)
        assertEquals("中国", result.first())
    }

    @Test
    fun `newly committed multi-char word can be associated immediately`() {
        val index = LocalAssociationIndex.build(
            localEntries = local("中国"),
            userEntries = emptyList(),
        )
        index.addUserWord("新词")
        index.addUserWord("新")
        assertTrue(index.predict("新", 10).contains("新词"))
        assertFalse(index.predict("新", 10).contains("新"))
    }
}
