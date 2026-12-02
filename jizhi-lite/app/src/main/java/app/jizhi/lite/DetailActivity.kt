package app.jizhi.lite

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import app.jizhi.lite.data.Repository

class DetailActivity : AppCompatActivity() {

    private var index = 0
    private var notFound = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_detail)
        Repository.ensure(applicationContext)

        val workId = intent.getStringExtra(EXTRA_WORK_ID)
        index = if (!workId.isNullOrBlank()) {
            Repository.indexOfWork(workId).also { if (it < 0) notFound = true }
        } else {
            intent.getIntExtra(EXTRA_INDEX, 0)
        }

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        bind()
    }

    private fun bind() {
        val w = Repository.works.getOrNull(index)
        if (w == null || notFound) {
            findViewById<TextView>(R.id.tvTitle).text = getString(R.string.no_work)
            findViewById<TextView>(R.id.tvMeta).text = ""
            findViewById<TextView>(R.id.tvContent).text = ""
            findViewById<View>(R.id.tvTranslation).visibility = View.GONE
            findViewById<View>(R.id.divider).visibility = View.GONE
            return
        }
        findViewById<TextView>(R.id.tvTitle).text = w.title
        findViewById<TextView>(R.id.tvMeta).text =
            listOf(w.dynasty, w.writer).filter { it.isNotBlank() }.joinToString(" · ")
        findViewById<TextView>(R.id.tvContent).text = w.content.trim()

        val tvTrans = findViewById<TextView>(R.id.tvTranslation)
        if (w.translation.isBlank()) {
            tvTrans.visibility = View.GONE
            findViewById<View>(R.id.divider).visibility = View.GONE
        } else {
            tvTrans.visibility = View.VISIBLE
            findViewById<View>(R.id.divider).visibility = View.VISIBLE
            tvTrans.text = w.translation.trim()
        }
    }

    companion object {
        const val EXTRA_INDEX = "index"
        const val EXTRA_WORK_ID = "workId"
    }
}
