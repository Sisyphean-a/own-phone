package app.jizhi.lite.data

data class Work(
    val id: String,
    val title: String,
    val dynasty: String,
    val writer: String,
    val content: String,
    val translation: String,
)

data class Quote(
    val id: String,
    val text: String,
    val source: String,
    val workId: String,
) {
    /** 从「作者《篇名》」中拆出作者。 */
    fun author(): String = source.substringBefore('《').trim()

    fun title(): String {
        val i = source.indexOf('《')
        val j = source.lastIndexOf('》')
        return if (i >= 0 && j > i) source.substring(i + 1, j) else source
    }
}

data class Row(val index: Int, val title: String, val subtitle: String, val isHeader: Boolean = false)
