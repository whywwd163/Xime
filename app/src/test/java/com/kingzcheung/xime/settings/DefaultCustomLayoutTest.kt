package com.kingzcheung.xime.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 内置默认键盘布局（assets/xime.custom.yaml）的关键配置守护。 */
class DefaultCustomLayoutTest {

    private val customText: String by lazy {
        repoFile("src/main/assets/xime.custom.yaml").readText()
    }

    @Test
    fun `英文底行去掉 abc 且空格加宽补位`() {
        val rows = KeysConfigHelper.parseKeyboardLayoutYamlText(customText, "qwerty_en")
            ?: error("xime.custom.yaml 缺少 qwerty_en rows")
        assertEquals(
            listOf("mode_change", "earth", "space", "period", "fu", "enter"),
            rows.last(),
        )
        assertFalse("英文布局不应再有 abc 键", rows.flatten().contains("abc"))

        val keys = KeysConfigHelper.parseKeyboardYamlSection(customText, "qwerty_en")
            ?: error("xime.custom.yaml 缺少 qwerty_en keys")
        assertFalse("keys 不应再定义 abc", keys.containsKey("abc"))
        assertEquals(3.6f, keys["space"]!!.width!!, 0.001f)
    }

    @Test
    fun `中英文横竖间距一致且横屏紧凑档同值`() {
        val key = KeysConfigHelper.parseKeyboardKeyYamlText(customText)
            ?: error("xime.custom.yaml 缺少 keyboard.key")
        assertEquals(2.6f, key.spacingX!!, 0.001f)
        assertEquals(2.6f, key.spacingY!!, 0.001f)
        val qwerty = key.spacingOverrides["qwerty"]
            ?: error("应配置 qwerty 间距覆盖（横屏紧凑档读取）")
        assertEquals(2.6f, qwerty.spacingX!!, 0.001f)
        assertEquals(2.6f, qwerty.spacingY!!, 0.001f)
        assertTrue(qwerty.spacingX == qwerty.spacingY)
    }

    @Test
    fun `J 的星号与 M 的顿号保留放大倍率`() {
        val zh = KeysConfigHelper.parseKeyboardYamlSection(customText, "qwerty")!!
        assertEquals("*", zh["j"]!!.swipeUp!!.label)
        assertEquals(1.6f, zh["j"]!!.swipeUp!!.fontScale, 0.001f)
        assertEquals("、", zh["m"]!!.swipeUp!!.label)
        assertEquals(1.6f, zh["m"]!!.swipeUp!!.fontScale, 0.001f)

        val en = KeysConfigHelper.parseKeyboardYamlSection(customText, "qwerty_en")!!
        assertEquals("*", en["j"]!!.swipeUp!!.label)
        assertEquals(1.6f, en["j"]!!.swipeUp!!.fontScale, 0.001f)
        assertEquals("?", en["m"]!!.swipeUp!!.value)
        assertEquals(1.6f, en["m"]!!.swipeUp!!.fontScale, 0.001f)
    }

    private fun repoFile(rel: String): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            File(dir, rel).takeIf { it.exists() }?.let { return it }
            File(dir, "app/$rel").takeIf { it.exists() }?.let { return it }
            dir = dir.parentFile
        }
        error("file not found: $rel")
    }
}
