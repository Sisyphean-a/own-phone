package com.readlearn.app.content

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledBackgroundSetTest {
    private val parser = BackgroundParser()

    @Test
    fun bundledStatisticsTermsCarrySourcesAndLinkTheDataAnalysisChapters() {
        val backgrounds = parser.parse(asset("backgrounds/statistics-terms.md").readText(Charsets.UTF_8))

        assertTrue("expected a first batch of backgrounds, got ${backgrounds.size}", backgrounds.size >= 10)
        backgrounds.forEach { background ->
            assertEquals("missing scope for ${background.background.topic}", "材料", background.scope)
            assertTrue("missing keywords for ${background.background.topic}", background.keywords.isNotEmpty())
            assertTrue("missing body for ${background.background.topic}", background.background.body.isNotBlank())
            assertTrue(
                "missing source for ${background.background.topic}",
                background.background.sourceLabel.contains("国家统计局") &&
                    background.background.sourceUrl.startsWith("https://www.stats.gov.cn/"),
            )
        }

        val questionParser = MarkdownQuestionParser()
        val lower = questionParser.parse(
            LearningDocument.LOWER,
            asset("lower.md").readText(Charsets.UTF_8),
        )
        val links = BackgroundLinker.buildLinks(
            questions = lower,
            documentLabels = mapOf(LearningDocument.LOWER.id to LearningDocument.LOWER.label),
            backgrounds = backgrounds,
        )
        val linked = links.keys.count { questionId ->
            lower.firstOrNull { it.id == questionId }?.chapter?.contains("材料") == true
        }
        assertTrue("expected data-analysis questions to be linked, got $linked", linked > 100)
        links.keys.forEach { questionId ->
            val question = lower.firstOrNull { it.id == questionId }
            assertTrue("linked question outside lower scope: $questionId", question != null)
        }
    }

    @Test
    fun bundledLawArticlesCarrySourcesAndLinkTheLawChapter() {
        val backgrounds = parser.parse(asset("backgrounds/law-articles.md").readText(Charsets.UTF_8))

        assertEquals(5, backgrounds.size)
        backgrounds.forEach { background ->
            assertEquals("missing scope for ${background.background.topic}", "第六章 法律", background.scope)
            assertTrue("missing keywords for ${background.background.topic}", background.keywords.isNotEmpty())
            assertTrue(
                "missing source for ${background.background.topic}",
                background.background.sourceLabel == "国家法律法规数据库" &&
                    background.background.sourceUrl == "https://flk.npc.gov.cn/",
            )
            assertTrue("body must quote articles for ${background.background.topic}", background.background.body.contains("第"))
        }

        val questionParser = MarkdownQuestionParser()
        val upper = questionParser.parse(
            LearningDocument.UPPER,
            asset("upper.md").readText(Charsets.UTF_8),
        )
        val links = BackgroundLinker.buildLinks(
            questions = upper,
            documentLabels = mapOf(LearningDocument.UPPER.id to LearningDocument.UPPER.label),
            backgrounds = backgrounds,
        )
        val lawQuestions = upper.count { it.chapter == "第六章 法律" }
        val linkedLawQuestions = links.keys.count { questionId ->
            upper.firstOrNull { it.id == questionId }?.chapter == "第六章 法律"
        }
        assertTrue("expected law questions to be linked, got $linkedLawQuestions of $lawQuestions", linkedLawQuestions > 0)
        links.keys.forEach { questionId ->
            val question = upper.firstOrNull { it.id == questionId }
            assertTrue("linked question outside upper law scope: $questionId", question?.chapter == "第六章 法律")
        }
    }

    private fun asset(name: String): File = sequenceOf(
        File("app/src/main/assets/$name"),
        File("src/main/assets/$name"),
    ).firstOrNull(File::exists) ?: error("Missing bundled asset: $name")
}
