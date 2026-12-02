package app.jizhi.lite.data

import android.content.Context
import org.json.JSONArray
import java.util.zip.Inflater
import kotlin.concurrent.Volatile

object Repository {

    @Volatile private var loaded = false

    lateinit var works: List<Work> private set
    lateinit var quotes: List<Quote> private set
    lateinit var writers: List<Writer> private set
    lateinit var rows: List<Row> private set

    data class Row(val index: Int, val title: String, val subtitle: String, val isHeader: Boolean = false)

    private val idToIndex = HashMap<String, Int>()

    /** 名句关联到的篇目下标，找不到返回 -1。 */
    fun indexOfWork(workId: String): Int {
        if (workId.isBlank()) return -1
        return idToIndex[workId] ?: -1
    }

    @Synchronized
    fun ensure(ctx: Context) {
        if (loaded) return
        val app = ctx.applicationContext
        works = readArray(app, "works.json.z") { Work.from(it) }
        quotes = readArray(app, "quotes.json.z") { Quote.from(it) }
        writers = readArray(app, "writers.json.z") { Writer.from(it) }
        rows = works.mapIndexed { i, w ->
            idToIndex[w.id] = i
            Row(i, w.title, listOf(w.dynasty, w.writer).filter { it.isNotBlank() }.joinToString(" · "))
        }
        loaded = true
    }

    private fun <T> readArray(ctx: Context, name: String, map: (org.json.JSONObject) -> T): List<T> {
        val raw = ctx.assets.open(name).use { it.readBytes() }
        val arr = JSONArray(String(inflate(raw), Charsets.UTF_8))
        val out = ArrayList<T>(arr.length())
        for (i in 0 until arr.length()) out.add(map(arr.getJSONObject(i)))
        return out
    }

    private fun inflate(src: ByteArray): ByteArray {
        val inf = Inflater()
        inf.setInput(src)
        val buf = ByteArray(1 shl 16)
        val out = java.io.ByteArrayOutputStream(src.size * 3)
        while (!inf.finished()) {
            val n = inf.inflate(buf)
            if (n == 0) {
                if (inf.needsInput() || inf.needsDictionary()) break
            } else out.write(buf, 0, n)
        }
        inf.end()
        return out.toByteArray()
    }

    /** 作品搜索，带分组标题：篇名命中 / 作者朝代命中。 */
    fun searchGrouped(q: String): List<Row> {
        val k = q.trim()
        if (k.isEmpty()) return rows
        val titleHit = ArrayList<Row>()
        val metaHit = ArrayList<Row>()
        for (r in rows) {
            when {
                r.title.contains(k, true) -> titleHit.add(r)
                r.subtitle.contains(k, true) -> metaHit.add(r)
            }
        }
        val out = ArrayList<Row>(titleHit.size + metaHit.size + 2)
        if (titleHit.isNotEmpty()) {
            out.add(Row(-1, "篇名 " + titleHit.size, "", true))
            out.addAll(titleHit)
        }
        if (metaHit.isNotEmpty()) {
            out.add(Row(-1, "作者朝代 " + metaHit.size, "", true))
            out.addAll(metaHit)
        }
        return out
    }

    /** 作者搜索，带分组标题：姓名命中 / 简介提及。 */
    fun searchWritersGrouped(q: String): List<Row> {
        val k = q.trim()
        if (k.isEmpty()) return writers.map { Row(-1, it.name, it.intro.trim()) }
        val exact = ArrayList<Writer>()
        val nameHit = ArrayList<Writer>()
        val introHit = ArrayList<Writer>()
        for (w in writers) {
            when {
                w.name == k -> exact.add(w)
                w.name.contains(k, true) -> nameHit.add(w)
                w.intro.contains(k, true) -> introHit.add(w)
            }
        }
        val out = ArrayList<Row>()
        val nameGroup = exact + nameHit
        if (nameGroup.isNotEmpty()) {
            out.add(Row(-1, "作者 " + nameGroup.size, "", true))
            nameGroup.forEach { out.add(Row(-1, it.name, it.intro.trim())) }
        }
        if (introHit.isNotEmpty()) {
            out.add(Row(-1, "简介提及 " + introHit.size, "", true))
            introHit.forEach { out.add(Row(-1, it.name, it.intro.trim())) }
        }
        return out
    }
}
