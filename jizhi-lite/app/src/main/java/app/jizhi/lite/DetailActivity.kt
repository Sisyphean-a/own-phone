package app.jizhi.lite

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import app.jizhi.lite.data.Repository
import app.jizhi.lite.data.Work

class DetailActivity : AppCompatActivity() {
    private val tasks = LatestTaskRunner { callback -> runOnUiThread { callback() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_detail)
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        load()
    }

    private fun load() {
        findViewById<TextView>(R.id.tvTitle).apply {
            setText(R.string.loading)
            setOnClickListener(null)
        }
        findViewById<View>(R.id.tvTranslation).visibility = View.GONE
        findViewById<View>(R.id.divider).visibility = View.GONE
        val app = applicationContext
        val workId = intent.getStringExtra(EXTRA_WORK_ID)
        val index = intent.getIntExtra(EXTRA_INDEX, 0)
        tasks.submit(task = { Repository.work(app, index, workId) }) { result ->
            result.onSuccess { bind(it) }.onFailure { error ->
                Log.e("Jizhi", "篇目加载失败", error)
                findViewById<TextView>(R.id.tvTitle).apply {
                    setText(R.string.load_failed_retry)
                    setOnClickListener { load() }
                }
            }
        }
    }

    private fun bind(work: Work?) {
        if (work == null) {
            findViewById<TextView>(R.id.tvTitle).setText(R.string.no_work)
            return
        }
        findViewById<TextView>(R.id.tvTitle).text = work.title
        findViewById<TextView>(R.id.tvMeta).text =
            listOf(work.dynasty, work.writer).filter { it.isNotBlank() }.joinToString(" · ")
        findViewById<TextView>(R.id.tvContent).text = work.content.trim()
        if (work.translation.isNotBlank()) {
            findViewById<TextView>(R.id.tvTranslation).apply {
                text = work.translation.trim()
                visibility = View.VISIBLE
            }
            findViewById<View>(R.id.divider).visibility = View.VISIBLE
        }
    }

    override fun onDestroy() {
        tasks.close()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_INDEX = "index"
        const val EXTRA_WORK_ID = "workId"
    }
}
