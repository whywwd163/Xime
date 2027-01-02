package com.kingzcheung.xime.settings

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlScalar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/** 原版兼容布局包（docs/layout_packages/xime-zh-en.xly）的结构与配置守护。 */
class LayoutPackageTest {

    private val packageFile: File by lazy {
        repoFile("docs/layout_packages/xime-zh-en.xly")
    }

    private val customText: String by lazy {
        ZipFile(packageFile).use { zip ->
            val entry = zip.getEntry("xime.custom.yaml") ?: error("布局包缺少 xime.custom.yaml")
            zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).readText()
        }
    }

    @Test
    fun `布局包只含白名单文件且配置是合法 YAML 映射`() {
        val names = ZipFile(packageFile).use { zip ->
            zip.entries().asSequence().filterNot { it.isDirectory }.map { it.name }.sorted().toList()
        }
        assertEquals(listOf("themes/xime_enter.svg", "xime.custom.yaml"), names)
        assertTrue(XimeIndexParser.isValidCustomConfigYaml(customText))
    }

    @Test
    fun `只覆盖中英文 26 键与 qwerty 间距`() {
        val root = Yaml(configuration = YamlConfiguration(strictMode = false))
            .parseToYamlNode(customText) as YamlMap
        assertEquals(setOf("metadata", "keyboard"), root.keys().toSet())

        val keyboard = root.value("keyboard") as YamlMap
        assertEquals(
            setOf("key", "qwerty", "qwerty_en"),
            keyboard.keys().toSet(),
        )

        val key = keyboard.value("key") as YamlMap
        assertEquals(setOf("qwerty"), key.keys().toSet())

        val spacing = KeysConfigHelper.parseKeyboardKeyYamlText(customText)
            ?: error("缺少 keyboard.key 配置")
        assertNull("不写全局间距，避免影响其他键盘", spacing.spacingX)
        assertNull("不写全局间距，避免影响其他键盘", spacing.spacingY)
        assertEquals(setOf("qwerty"), spacing.spacingOverrides.keys)
        assertEquals(2.6f, spacing.spacingOverrides["qwerty"]!!.spacingX!!, 0.001f)
        assertEquals(2.6f, spacing.spacingOverrides["qwerty"]!!.spacingY!!, 0.001f)
        assertEquals(4, spacing.spacingOverrides["qwerty"]!!.cornerRadius)

        // 原版兼容：不使用 font_scale / keyboard_return 图标名（排除注释行）
        val body = customText.lineSequence()
            .filterNot { it.trimStart().startsWith("#") }
            .joinToString("\n")
        assertFalse(body.contains("font_scale"))
        assertFalse(body.contains("keyboard_return"))
        assertFalse(body.contains("color_schemes"))
    }

    @Test
    fun `上滑小字形改用形似大字符且输出原值`() {
        val zh = KeysConfigHelper.parseKeyboardYamlSection(customText, "qwerty")!!
        val zhJ = zh["j"]!!.swipeUp!!
        assertEquals("✻", zhJ.label)
        assertEquals("*", zhJ.value)
        assertEquals(1f, zhJ.fontScale, 0.001f)
        assertEquals("、", zh["m"]!!.swipeUp!!.value)

        val en = KeysConfigHelper.parseKeyboardYamlSection(customText, "qwerty_en")!!
        val enJ = en["j"]!!.swipeUp!!
        assertEquals("✻", enJ.label)
        assertEquals("*", enJ.value)
        assertEquals(1f, enJ.fontScale, 0.001f)

        // 底行与默认布局一致：英文 6 键、空格 3.6；回车改用包内 SVG 资源
        val enRows = KeysConfigHelper.parseKeyboardLayoutYamlText(customText, "qwerty_en")!!
        assertEquals(
            listOf("mode_change", "earth", "space", "period", "fu", "enter"),
            enRows.last(),
        )
        assertEquals(3.6f, en["space"]!!.width!!, 0.001f)
        assertEquals("themes/xime_enter.svg", en["enter"]!!.tap!!.icon)
        assertEquals("themes/xime_enter.svg", zh["enter"]!!.tap!!.icon)
        assertNotNull(zh["earth"]!!.tap)
    }

    @Test
    fun `包内 yaml 与源文件一致`() {
        assertEquals(
            repoFile("docs/layout_packages/xime-zh-en.yaml").readText(),
            customText,
        )
    }

    private fun YamlMap.keys(): List<String> =
        entries.keys.map { it.content }

    private fun YamlMap.value(name: String) =
        entries.entries.first { it.key.content == name }.value

    private fun repoFile(rel: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            File(dir, rel).takeIf { it.exists() }?.let { return it }
            File(dir, "app/$rel").takeIf { it.exists() }?.let { return it }
            dir = dir.parentFile
        }
        error("file not found: $rel")
    }
}
