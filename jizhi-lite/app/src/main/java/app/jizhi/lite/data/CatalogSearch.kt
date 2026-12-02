package app.jizhi.lite.data

/** 搜索只处理列表索引，不访问正文；中断用于终止已经过期的查询。 */
object CatalogSearch {
    fun works(rows: List<Row>, query: String): List<Row> {
        val key = query.trim()
        if (key.isEmpty()) return rows
        val titleHit = ArrayList<Row>()
        val metaHit = ArrayList<Row>()
        for (row in rows) {
            checkInterrupted()
            when {
                row.title.contains(key, true) -> titleHit.add(row)
                row.subtitle.contains(key, true) -> metaHit.add(row)
            }
        }
        return buildList {
            if (titleHit.isNotEmpty()) {
                add(Row(-1, "篇名 ${titleHit.size}", "", true))
                addAll(titleHit)
            }
            if (metaHit.isNotEmpty()) {
                add(Row(-1, "作者朝代 ${metaHit.size}", "", true))
                addAll(metaHit)
            }
        }
    }

    fun writers(rows: List<Row>, query: String): List<Row> {
        val key = query.trim()
        if (key.isEmpty()) return rows
        val exact = ArrayList<Row>()
        val nameHit = ArrayList<Row>()
        val introHit = ArrayList<Row>()
        for (row in rows) {
            checkInterrupted()
            when {
                row.title == key -> exact.add(row)
                row.title.contains(key, true) -> nameHit.add(row)
                row.subtitle.contains(key, true) -> introHit.add(row)
            }
        }
        return buildList {
            if (exact.isNotEmpty() || nameHit.isNotEmpty()) {
                add(Row(-1, "作者 ${exact.size + nameHit.size}", "", true))
                addAll(exact)
                addAll(nameHit)
            }
            if (introHit.isNotEmpty()) {
                add(Row(-1, "简介提及 ${introHit.size}", "", true))
                addAll(introHit)
            }
        }
    }

    private fun checkInterrupted() {
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
    }
}
