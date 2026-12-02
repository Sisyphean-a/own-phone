package app.jizhi.lite

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import app.jizhi.lite.data.Repository
import app.jizhi.lite.widget.DailyRefresh
import app.jizhi.lite.widget.PoemWidgetProvider
import app.jizhi.lite.widget.QuoteStore
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var adapter: WorkAdapter
    private lateinit var empty: TextView
    private var tab = 0 // 0 = 篇目, 1 = 作者

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        DailyRefresh.schedule(this)

        empty = findViewById(R.id.empty)
        adapter = WorkAdapter { idx ->
            startActivity(Intent(this, DetailActivity::class.java)
                .putExtra(DetailActivity.EXTRA_INDEX, idx))
        }
        val list = findViewById<RecyclerView>(R.id.list)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter

        val search = findViewById<EditText>(R.id.search)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = reload(s?.toString() ?: "")
        })

        findViewById<View>(R.id.btnWorks).setOnClickListener { switchTab(0) }
        findViewById<View>(R.id.btnWriters).setOnClickListener { switchTab(1) }
        findViewById<View>(R.id.btnQuote).setOnClickListener {
            QuoteStore.next(this)
            PoemWidgetProvider.refreshAll(this)
            android.widget.Toast.makeText(this, R.string.widget_refreshed, android.widget.Toast.LENGTH_SHORT).show()
        }

        thread {
            Repository.ensure(applicationContext)
            runOnUiThread { reload("") }
        }
    }

    private fun switchTab(t: Int) {
        if (tab == t) return
        tab = t
        findViewById<TextView>(R.id.btnWorks).alpha = if (t == 0) 1f else 0.4f
        findViewById<TextView>(R.id.btnWriters).alpha = if (t == 1) 1f else 0.4f
        reload((findViewById<EditText>(R.id.search).text ?: "").toString())
    }

    private fun reload(q: String) {
        if (tab == 1) {
            val rows = Repository.searchWritersGrouped(q)
            adapter.submitList(rows)
            empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
            return
        }
        thread {
            val rows = Repository.searchGrouped(q)
            runOnUiThread {
                adapter.submitList(rows)
                empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
            }
        }
    }
}

class WorkAdapter(private val onClick: (Int) -> Unit) :
    ListAdapter<Repository.Row, RecyclerView.ViewHolder>(DIFF) {

    companion object {
        private const val T_ITEM = 0
        private const val T_HEADER = 1

        val DIFF = object : DiffUtil.ItemCallback<Repository.Row>() {
            override fun areItemsTheSame(a: Repository.Row, b: Repository.Row): Boolean =
                if (a.isHeader || b.isHeader) a.isHeader && b.isHeader && a.title == b.title
                else a.index == b.index && a.title == b.title
            override fun areContentsTheSame(a: Repository.Row, b: Repository.Row) = a == b
        }
    }

    class ItemVH(v: View) : RecyclerView.ViewHolder(v) {
        val title: TextView = v.findViewById(R.id.rowTitle)
        val sub: TextView = v.findViewById(R.id.rowSub)
    }

    class HeaderVH(v: View) : RecyclerView.ViewHolder(v) {
        val text: TextView = v.findViewById(R.id.headerText)
    }

    override fun getItemViewType(position: Int): Int =
        if (getItem(position).isHeader) T_HEADER else T_ITEM

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return if (viewType == T_HEADER) HeaderVH(inf.inflate(R.layout.item_header, parent, false))
        else ItemVH(inf.inflate(R.layout.item_work, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val r = getItem(position)
        if (holder is HeaderVH) {
            holder.text.text = r.title
            return
        }
        (holder as ItemVH).apply {
            title.text = r.title
            sub.text = r.subtitle
            sub.visibility = if (r.subtitle.isBlank()) View.GONE else View.VISIBLE
            itemView.setOnClickListener { if (r.index >= 0) onClick(r.index) }
        }
    }
}
