package com.readlearn.app.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundParserTest {
    @Test
    fun parsesTopicMetadataBodyAndStableId() {
        val markdown = """
            ### 同比与环比

            来源: 国家统计局统计知识库
            链接: https://www.stats.gov.cn/a.html
            关键词: 同比,环比、环比增长
            范围: 资料分析

            同比是与上年同期相比。
            环比是与上一个相邻统计周期相比。
        """.trimIndent()

        val parsed = BackgroundParser().parse(markdown)

        assertEquals(1, parsed.size)
        val background = parsed.single()
        assertEquals("同比与环比", background.background.topic)
        assertEquals("国家统计局统计知识库", background.background.sourceLabel)
        assertEquals("https://www.stats.gov.cn/a.html", background.background.sourceUrl)
        assertEquals(listOf("同比", "环比", "环比增长"), background.keywords)
        assertEquals("资料分析", background.scope)
        assertEquals("同比是与上年同期相比。\n环比是与上一个相邻统计周期相比。", background.background.body)
        assertEquals(BackgroundParser.backgroundId("同比与环比"), background.background.id)
        assertTrue(background.background.id.startsWith("bg-"))
    }

    @Test
    fun topicIdIsStableAcrossWhitespaceAndUniqueAcrossTopics() {
        assertEquals(BackgroundParser.backgroundId("基期与报告期"), BackgroundParser.backgroundId("基期与报告期"))
        assertTrue(BackgroundParser.backgroundId("基期与报告期") != BackgroundParser.backgroundId("比重、比例与百分比"))
    }

    @Test
    fun laterTopicsResetMetadataAndBody() {
        val markdown = """
            ### 第一条

            来源: 来源甲
            关键词: 甲

            第一条正文。

            ### 第二条

            链接: https://example.com/b

            第二条正文。
        """.trimIndent()

        val parsed = BackgroundParser().parse(markdown)

        assertEquals(2, parsed.size)
        assertEquals("来源甲", parsed[0].background.sourceLabel)
        assertEquals("", parsed[1].background.sourceLabel)
        assertEquals("https://example.com/b", parsed[1].background.sourceUrl)
        assertEquals("第二条正文。", parsed[1].background.body)
    }
}
