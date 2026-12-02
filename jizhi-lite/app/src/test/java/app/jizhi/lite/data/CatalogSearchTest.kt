package app.jizhi.lite.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogSearchTest {
    @Test
    fun workTitleHasPriorityAndEachWorkAppearsOnce() {
        val both = Row(0, "春", "唐 · 春")
        val author = Row(1, "夜", "唐 · 春")
        val unrelated = Row(2, "秋", "宋 · 李白")
        assertEquals(listOf(Row(-1, "篇名 1", "", true), both,
            Row(-1, "作者朝代 1", "", true), author),
            CatalogSearch.works(listOf(author, both, unrelated), " 春 "))
    }

    @Test
    fun writersKeepExactNameBeforePartialNameAndIntroMatches() {
        val partial = Row(-1, "小李白", "李白相关")
        val intro = Row(-1, "杜甫", "与李白齐名")
        val exact = Row(-1, "李白", "李白简介")
        assertEquals(listOf(Row(-1, "作者 2", "", true), exact, partial,
            Row(-1, "简介提及 1", "", true), intro),
            CatalogSearch.writers(listOf(partial, intro, exact), "李白"))
    }

    @Test
    fun emptyQueryKeepsOrderAndSearchIgnoresCase() {
        val rows = listOf(Row(2, "ABC", "唐"), Row(1, "def", "宋"))
        assertEquals(rows, CatalogSearch.works(rows, "  "))
        assertEquals(rows, CatalogSearch.writers(rows, ""))
        assertEquals(listOf(Row(-1, "篇名 1", "", true), rows[0]),
            CatalogSearch.works(rows, "abc"))
        assertEquals(emptyList<Row>(), CatalogSearch.writers(rows, "不存在"))
    }

    @Test(expected = InterruptedException::class)
    fun canceledScanStopsWithoutReturningStaleResults() {
        Thread.currentThread().interrupt()
        try {
            CatalogSearch.works(listOf(Row(0, "春", "唐")), "春")
        } finally {
            Thread.interrupted()
        }
    }
}
