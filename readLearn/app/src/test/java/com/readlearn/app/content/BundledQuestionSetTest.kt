package com.readlearn.app.content

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledQuestionSetTest {
    @Test
    fun bundledDocumentsKeepTheirQuestionCountsAndReadableCoverage() {
        val parser = MarkdownQuestionParser()
        val upper = parser.parse(LearningDocument.UPPER, asset("upper.md").readText(Charsets.UTF_8))
        val lower = parser.parse(LearningDocument.LOWER, asset("lower.md").readText(Charsets.UTF_8))
        val all = upper + lower

        assertEquals(444, upper.size)
        assertEquals(640, lower.size)
        assertEquals(1084, all.size)
        assertTrue(all.count { it.options.isNotEmpty() } > 800)
        all.forEach { question ->
            val optionKeys = question.options.map(AnswerOption::key)
            assertEquals(
                "duplicate option keys in ${question.documentId}: ${question.title}",
                optionKeys.size,
                optionKeys.distinct().size,
            )
        }
        assertTrue(all.count { it.answerKey != null } > 850)
        assertTrue(lower.count { it.chapter.startsWith("第一章 文字材料 · ") } == 45)
        // Flow: only figure/chart questions lack text options and fall back to reading mode.
        assertEquals(52, all.count { it.options.isEmpty() })
        all.filter { it.options.isNotEmpty() }.forEach { question ->
            assertNotNull(
                "missing answer for ${question.documentId}: ${question.title}",
                question.answerKey,
            )
            assertTrue(
                "answer ${question.answerKey} not in options for ${question.documentId}: ${question.title}",
                question.options.any { it.key == question.answerKey },
            )
        }
    }

    /**
     * Flow: 导入源里同一段落的单个换行已在源文件中合并；解析后只有下表列出的结构性断行可以保留。
     * Rule: 名单外的题目一旦出现单换行，说明新导入内容又带入了 PDF 排版软换行。
     */
    @Test
    fun bundledTextKeepsParagraphFlowAndOnlyKnownStructuralBreaks() {
        val parser = MarkdownQuestionParser()
        val loneNewline = Regex("(?<!\n)\n(?!\n)")
        val actual = mutableSetOf<Triple<String, String, String>>()

        listOf(LearningDocument.UPPER, LearningDocument.LOWER).forEach { document ->
            val questions = parser.parse(document, asset(document.sourcePath).readText(Charsets.UTF_8))
            questions.forEach { question ->
                val fields = listOf(question.prompt, question.explanation, question.hint)
                if (fields.any { loneNewline.containsMatchIn(it) }) {
                    actual += Triple(question.documentId, question.chapter, question.title)
                }
            }
        }

        assertEquals(
            "未预期的单换行：${actual - EXPECTED_MULTILINE_QUESTIONS}；已消失的预期题目：${EXPECTED_MULTILINE_QUESTIONS - actual}",
            EXPECTED_MULTILINE_QUESTIONS,
            actual,
        )
    }

    private companion object {
        /**
         * Rule: 表格、竖排公式、图内文字和拆分展示的材料保留原始分行；其余内容必须先合并软换行再入库。
         * 新增条目必须先核对源文件中是结构性断行，而不是 PDF 排版软换行。
         */
        val EXPECTED_MULTILINE_QUESTIONS = setOf(
            Triple("upper", "第三章 文史", "1.（2019年山东省考）"),
            Triple("upper", "第五章 地理", "8.（2019年北京市考）"),
            Triple("upper", "第五章 地理", "12.（2018年联考）"),
            Triple("upper", "第三章 语句表达", "14.（2018年江苏省考）"),
            Triple("lower", "第三章 行程问题", "11.（2016年国考）"),
            Triple("lower", "第四章 经济利润问题", "32.（2018年上海市考）"),
            Triple("lower", "第七章 概率问题", "3.（2020年江苏省考）"),
            Triple("lower", "第九章 几何问题", "4.（2020年国考）"),
            Triple("lower", "第十章 趣味杂题", "1.（2018年深圳市考）"),
            Triple("lower", "第十章 趣味杂题", "23.（2018年联考）"),
            Triple("lower", "第二章 定义判断", "2.（2019年山东省考）"),
            Triple("lower", "第四章 逻辑判断", "19.（2019年国考）"),
            // 表格材料三：材料说明、表格文本和注释分行展示，两题共享同一材料。
            Triple("lower", "第三章 表格材料 · 三、（2016年国考）", "1."),
            Triple("lower", "第三章 表格材料 · 三、（2016年国考）", "2."),
            Triple("lower", "第一章 文字材料 · 二、（2018年国考）", "1."),
            Triple("lower", "第一章 文字材料 · 三、（2020年江苏省考）", "1."),
            Triple("lower", "第一章 文字材料 · 六、（2020年北京市考）", "5."),
            Triple("lower", "第一章 文字材料 · 九、（2019年北京市考）", "4."),
            Triple("lower", "第二章 图形材料 · 二、（2020年安徽选调）", "2."),
            Triple("lower", "第二章 图形材料 · 三、（2017年北京市考）", "4."),
            Triple("lower", "第二章 图形材料 · 四、（2020年国考）", "1."),
            Triple("lower", "第四章 综合性材料 · 八、（2018年山东省考）", "5."),
            Triple("lower", "第四章 综合性材料 · 十、（2018年国考）", "1."),
            Triple("lower", "第四章 综合性材料 · 十二、（2018年国考）", "1."),
            Triple("lower", "第四章 综合性材料 · 十二、（2018年国考）", "2."),
            Triple("lower", "第四章 综合性材料 · 十六、（2017年浙江省考）", "1."),
            Triple("lower", "第四章 综合性材料 · 十六、（2017年浙江省考）", "3."),
            Triple("lower", "第四章 综合性材料 · 十七、（2020年北京）", "1."),
        )
    }

    private fun asset(name: String): File = sequenceOf(
        File("app/src/main/assets/$name"),
        File("src/main/assets/$name"),
    ).firstOrNull(File::exists) ?: error("Missing bundled asset: $name")
}
