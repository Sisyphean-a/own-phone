package app.jizhi.lite.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.IOException

/** 内置库只读打开；仅缓存列表索引，正文和名句按行查询。调用方须在后台执行。 */
object Repository {
    private var db: SQLiteDatabase? = null
    private var workRows: List<Row>? = null
    private var writerRows: List<Row>? = null

    @Synchronized
    private fun database(ctx: Context): SQLiteDatabase {
        db?.let { return it }
        val app = ctx.applicationContext
        val update = app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime
        val directory = File(app.cacheDir, "poetry-library")
        check(directory.isDirectory || directory.mkdirs()) { "无法创建诗文缓存目录" }
        val destination = File(directory, "library-$update.db")
        if (!destination.exists()) {
            val temporary = File(directory, "library.tmp")
            try {
                app.assets.open("library.db").use { input ->
                    temporary.outputStream().use { output -> input.copyTo(output) }
                }
                if (!temporary.renameTo(destination)) throw IOException("无法安装内置诗文库")
            } finally {
                temporary.delete()
            }
        }
        val opened = SQLiteDatabase.openDatabase(
            destination.path, null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        )
        db = opened
        // 缓存可重建；升级后仅保留本安装版本的副本，不修改用户的名句状态。
        directory.listFiles()?.filter { it != destination }?.forEach { it.delete() }
        return opened
    }

    @Synchronized
    private fun works(ctx: Context): List<Row> {
        workRows?.let { return it }
        val rows = database(ctx).rawQuery(
            "SELECT position, title, dynasty, writer FROM works ORDER BY position", null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(Row(cursor.getInt(0), cursor.getString(1),
                        listOf(cursor.getString(2), cursor.getString(3))
                            .filter { it.isNotBlank() }.joinToString(" · ")))
                }
            }
        }
        workRows = rows
        return rows
    }

    @Synchronized
    private fun writers(ctx: Context): List<Row> {
        writerRows?.let { return it }
        val rows = database(ctx).rawQuery(
            "SELECT name, intro FROM writers ORDER BY position", null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(Row(-1, cursor.getString(0), cursor.getString(1).trim()))
            }
        }
        writerRows = rows
        return rows
    }

    fun searchGrouped(ctx: Context, query: String): List<Row> = CatalogSearch.works(works(ctx), query)

    fun searchWritersGrouped(ctx: Context, query: String): List<Row> = CatalogSearch.writers(writers(ctx), query)

    fun work(ctx: Context, index: Int = -1, workId: String? = null): Work? {
        val byId = !workId.isNullOrBlank()
        val condition = if (byId) "id = ? ORDER BY position DESC LIMIT 1" else "position = ?"
        val argument = if (byId) workId!! else index.toString()
        return database(ctx).rawQuery(
            "SELECT id, title, dynasty, writer, content, translation FROM works WHERE $condition",
            arrayOf(argument),
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else Work(
                cursor.getString(0), cursor.getString(1), cursor.getString(2),
                cursor.getString(3), cursor.getString(4), cursor.getString(5),
            )
        }
    }

    fun quoteCount(ctx: Context): Int = database(ctx).rawQuery("SELECT COUNT(*) FROM quotes", null).use {
        it.moveToFirst()
        it.getInt(0)
    }

    fun quote(ctx: Context, index: Int): Quote = database(ctx).rawQuery(
        "SELECT id, text, source, workId FROM quotes WHERE position = ?", arrayOf(index.toString()),
    ).use {
        check(it.moveToFirst()) { "名句下标不存在：$index" }
        Quote(it.getString(0), it.getString(1), it.getString(2), it.getString(3))
    }
}
