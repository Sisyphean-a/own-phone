package app.jizhi.lite.data

import org.json.JSONObject

data class Work(
    val id: String,
    val title: String,
    val dynasty: String,
    val writer: String,
    val content: String,
    val translation: String,
) {
    companion object {
        fun from(o: JSONObject) = Work(
            id = o.optString("id"),
            title = o.optString("title"),
            dynasty = o.optString("dynasty"),
            writer = o.optString("writer"),
            content = o.optString("content"),
            translation = o.optString("translation"),
        )
    }
}

data class Quote(
    val id: String,
    val text: String,
    val source: String,
    val workId: String,
) {
    /** 从 "作者《篇名》" 中拆出作者。 */
    fun author(): String = source.substringBefore('《').trim()

    /** 拆出篇名。 */
    fun title(): String {
        val i = source.indexOf('《')
        val j = source.lastIndexOf('》')
        return if (i >= 0 && j > i) source.substring(i + 1, j) else source
    }

    companion object {
        fun from(o: JSONObject) = Quote(
            id = o.optString("id"),
            text = o.optString("text"),
            source = o.optString("source"),
            workId = o.optString("workId"),
        )
    }
}

data class Writer(
    val id: String,
    val name: String,
    val intro: String,
) {
    companion object {
        fun from(o: JSONObject) = Writer(
            o.optString("id"), o.optString("name"), o.optString("intro"),
        )
    }
}
