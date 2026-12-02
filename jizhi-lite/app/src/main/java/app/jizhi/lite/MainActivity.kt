package app.jizhi.lite

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.jizhi.lite.data.Repository
import app.jizhi.lite.data.Row
import app.jizhi.lite.widget.DailyRefresh
import app.jizhi.lite.widget.PoemWidgetProvider
import app.jizhi.lite.widget.QuoteStore
import app.jizhi.lite.widget.WidgetTasks

class MainActivity : AppCompatActivity() {
    private lateinit var adapters: Array<WorkAdapter>
    private lateinit var list: RecyclerView
    private lateinit var empty: TextView
    private lateinit var search: EditText
    private val queries = arrayOfNulls<String>(2)
    private var tab = 0
    private val tasks = LatestTaskRunner { callback -> runOnUiThread { callback() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        DailyRefresh.schedule(this)
        empty = findViewById(R.id.empty)
        search = findViewById(R.id.search)
        adapters = Array(2) {
            WorkAdapter { index ->
                startActivity(Intent(this, DetailActivity::class.java)
                    .putExtra(DetailActivity.EXTRA_INDEX, index))
            }
        }
        list = findViewById(R.id.list)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapters[tab]
        empty.setOnClickListener { reload() }

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = reload(if (s.isNullOrEmpty()) 0 else 150)
        })
        findViewById<View>(R.id.btnWorks).setOnClickListener { switchTab(0) }
        findViewById<View>(R.id.btnWriters).setOnClickListener { switchTab(1) }
        val quoteButton = findViewById<View>(R.id.btnQuote)
        quoteButton.setOnClickListener {
            quoteButton.isEnabled = false
            WidgetTasks.execute(this, completed = { result ->
                runOnUiThread {
                    if (!isDestroyed) {
                        quoteButton.isEnabled = true
                        Toast.makeText(this, if (result.isSuccess) R.string.widget_refreshed
                            else R.string.load_failed, Toast.LENGTH_SHORT).show()
                    }
                }
            }) { app ->
                QuoteStore.next(app)
                PoemWidgetProvider.refreshAll(app)
            }
        }
        reload()
    }

    private fun switchTab(target: Int) {
        if (tab == target) return
        tab = target
        findViewById<TextView>(R.id.btnWorks).alpha = if (target == 0) 1f else 0.4f
        findViewById<TextView>(R.id.btnWriters).alpha = if (target == 1) 1f else 0.4f
        if (queries[target] != search.text.toString()) adapters[target].replaceRows(emptyList())
        list.swapAdapter(adapters[target], true)
        list.scrollToPosition(0)
        reload()
    }

    private fun reload(delayMillis: Long = 0) {
        val target = tab
        val query = search.text.toString()
        empty.setText(R.string.loading)
        empty.visibility = if (adapters[target].itemCount == 0) View.VISIBLE else View.GONE
        val app = applicationContext
        tasks.submit(delayMillis, task = {
            if (target == 1) Repository.searchWritersGrouped(app, query)
            else Repository.searchGrouped(app, query)
        }) { result ->
            result.onSuccess { rows ->
                queries[target] = query
                adapters[target].replaceRows(rows)
                empty.setText(R.string.empty)
                empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
            }.onFailure { error ->
                Log.e("Jizhi", "列表加载失败", error)
                empty.setText(R.string.load_failed_retry)
                empty.visibility = View.VISIBLE
            }
        }
    }

    override fun onDestroy() {
        tasks.close()
        super.onDestroy()
    }
}

class WorkAdapter(private val onClick: (Int) -> Unit) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private var rows: List<Row> = emptyList()

    fun replaceRows(value: List<Row>) {
        if (rows === value) return
        rows = value
        // Tab 和搜索结果整体替换，只重绑屏幕内条目，避免无公共项时的二次方差异计算。
        notifyDataSetChanged()
    }

    class ItemVH(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.rowTitle)
        val sub: TextView = view.findViewById(R.id.rowSub)
    }

    class HeaderVH(view: View) : RecyclerView.ViewHolder(view) {
        val text: TextView = view.findViewById(R.id.headerText)
    }

    override fun getItemCount(): Int = rows.size
    override fun getItemViewType(position: Int): Int = if (rows[position].isHeader) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 1) HeaderVH(inflater.inflate(R.layout.item_header, parent, false))
        else ItemVH(inflater.inflate(R.layout.item_work, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val row = rows[position]
        if (holder is HeaderVH) {
            holder.text.text = row.title
            return
        }
        (holder as ItemVH).apply {
            title.text = row.title
            sub.text = row.subtitle
            sub.visibility = if (row.subtitle.isBlank()) View.GONE else View.VISIBLE
            itemView.setOnClickListener { if (row.index >= 0) onClick(row.index) }
        }
    }
}
