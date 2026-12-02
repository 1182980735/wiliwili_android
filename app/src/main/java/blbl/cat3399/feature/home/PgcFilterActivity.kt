package blbl.cat3399.feature.home

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.image.ImageUrl
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.model.BangumiSeason
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.ui.AppToast
import blbl.cat3399.core.ui.BaseActivity
import blbl.cat3399.core.ui.Immersive
import blbl.cat3399.core.ui.popup.AppPopup
import blbl.cat3399.databinding.ActivityPgcFilterBinding
import blbl.cat3399.databinding.ItemPgcFilterCardBinding
import blbl.cat3399.feature.my.BangumiDetailActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * PGC 索引页（番剧 / 影视筛选）
 *
 * 三个筛选维度：排序、年份、完结状态；结果按网格分页加载。
 * 数据来自 [BiliApi.pgcSeasonIndex]，解析异常时保持空列表并提示。
 */
class PgcFilterActivity : BaseActivity() {
    private lateinit var binding: ActivityPgcFilterBinding
    private lateinit var adapter: IndexAdapter
    private var seasonType: Int = 1
    private var order: Int = 0
    private var area: Int = -1
    private var seasonVersion: Int = -1
    private var seasonStatus: Int = -1
    private var page: Int = 1
    private var loading: Boolean = false
    private var hasNext: Boolean = true
    private var loadJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPgcFilterBinding.inflate(layoutInflater)
        setContentView(binding.root)
        Immersive.apply(this, BiliClient.prefs.fullscreenEnabled)

        seasonType = intent.getIntExtra(EXTRA_SEASON_TYPE, 1)
        binding.tvTitle.text = intent.getStringExtra(EXTRA_TITLE) ?: "番剧索引"

        binding.btnBack.setOnClickListener { finish() }
        binding.btnOrder.setOnClickListener { pickOrder() }
        binding.btnYear.setOnClickListener { pickVersion() }
        binding.btnFinish.setOnClickListener { pickStatus() }

        adapter = IndexAdapter { season -> openSeason(season) }
        val layoutManager = GridLayoutManager(this, spanCount())
        binding.recyclerIndex.layoutManager = layoutManager
        binding.recyclerIndex.adapter = adapter
        binding.recyclerIndex.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    if (dy <= 0) return
                    val last = layoutManager.findLastVisibleItemPosition()
                    if (last >= adapter.itemCount - 4) loadMore()
                }
            },
        )
        binding.recyclerIndex.post { binding.recyclerIndex.requestFocus() }
        reload()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BACK,
                KeyEvent.KEYCODE_ESCAPE,
                KeyEvent.KEYCODE_BUTTON_B,
                -> {
                    finish()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        loadJob?.cancel()
        loadJob = null
        super.onDestroy()
    }

    private fun spanCount(): Int = runCatching { BiliClient.prefs.pgcGridSpanCount }.getOrDefault(5).coerceIn(2, 6)

    private fun reload() {
        page = 1
        hasNext = true
        adapter.submit(emptyList())
        loadMore(force = true)
    }

    private fun loadMore(force: Boolean = false) {
        if (loading) return
        if (!force && !hasNext) return
        loading = true
        updateHint("加载中…")
        loadJob =
            lifecycleScope.launch {
                try {
                    val result =
                        BiliApi.pgcSeasonIndex(
                            seasonType = seasonType,
                            order = order,
                            area = area.toString(),
                            seasonVersion = seasonVersion.toString(),
                            seasonStatus = seasonStatus.toString(),
                            page = page,
                        )
                    if (page == 1) adapter.submit(result.items) else adapter.append(result.items)
                    page += 1
                    hasNext = result.hasNext
                    updateHint(if (result.items.isEmpty() && page == 1) "没有符合条件的结果" else null)
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    AppLog.w(
                        "PgcFilter",
                        "load failed type=$seasonType order=$order area=$area version=$seasonVersion status=$seasonStatus page=$page",
                        t,
                    )
                    updateHint("加载失败：${t.message ?: "未知错误"}")
                } finally {
                    loading = false
                }
            }
    }

    private fun updateHint(text: String?) {
        if (text.isNullOrBlank()) {
            binding.tvHint.visibility = View.GONE
        } else {
            binding.tvHint.text = text
            binding.tvHint.visibility = View.VISIBLE
        }
    }

    private fun pickOrder() {
        val options = ORDER_OPTIONS
        AppPopup.singleChoice(
            context = this,
            title = "排序",
            items = options.map { it.second },
            checkedIndex = options.indexOfFirst { it.first == order },
        ) { index, _ ->
            order = options.getOrNull(index)?.first ?: return@singleChoice
            binding.btnOrder.text = "排序：${options[index].second}"
            reload()
        }
    }

    private fun pickVersion() {
        val options = VERSION_OPTIONS
        AppPopup.singleChoice(
            context = this,
            title = "版本类型",
            items = options.map { it.second },
            checkedIndex = options.indexOfFirst { it.first == seasonVersion },
        ) { index, _ ->
            seasonVersion = options.getOrNull(index)?.first ?: return@singleChoice
            binding.btnYear.text = "版本：${options[index].second}"
            reload()
        }
    }

    private fun pickStatus() {
        val options = STATUS_OPTIONS
        AppPopup.singleChoice(
            context = this,
            title = "状态",
            items = options.map { it.second },
            checkedIndex = options.indexOfFirst { it.first == seasonStatus },
        ) { index, _ ->
            seasonStatus = options.getOrNull(index)?.first ?: return@singleChoice
            binding.btnFinish.text = "状态：${options[index].second}"
            reload()
        }
    }

    private fun openSeason(season: BangumiSeason) {
        startActivity(
            Intent(this, BangumiDetailActivity::class.java)
                .putExtra(BangumiDetailActivity.EXTRA_SEASON_ID, season.seasonId),
        )
    }

    private class IndexAdapter(
        private val onClick: (BangumiSeason) -> Unit,
    ) : RecyclerView.Adapter<IndexAdapter.Vh>() {
        private val items = ArrayList<BangumiSeason>()

        fun submit(next: List<BangumiSeason>) {
            items.clear()
            items.addAll(next)
            notifyDataSetChanged()
        }

        fun append(next: List<BangumiSeason>) {
            if (next.isEmpty()) return
            val start = items.size
            items.addAll(next)
            notifyItemRangeInserted(start, next.size)
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Vh =
            Vh(ItemPgcFilterCardBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Vh, position: Int) {
            holder.bind(items[position], onClick)
        }

        class Vh(
            private val b: ItemPgcFilterCardBinding,
        ) : RecyclerView.ViewHolder(b.root) {
            fun bind(season: BangumiSeason, onClick: (BangumiSeason) -> Unit) {
                b.tvCardTitle.text = season.title
                b.tvCardBadge.text = season.progressText.orEmpty()
                b.tvCardBadge.visibility = if (season.progressText.isNullOrBlank()) View.GONE else View.VISIBLE
                ImageLoader.loadInto(b.ivCover, ImageUrl.cover(season.coverUrl))
                b.root.setOnClickListener { onClick(season) }
            }
        }
    }

    companion object {
        private const val EXTRA_SEASON_TYPE = "season_type"
        private const val EXTRA_TITLE = "title"

        fun intent(
            context: Context,
            seasonType: Int,
            title: String,
        ): Intent =
            Intent(context, PgcFilterActivity::class.java)
                .putExtra(EXTRA_SEASON_TYPE, seasonType)
                .putExtra(EXTRA_TITLE, title)

        private val ORDER_OPTIONS: List<Pair<Int, String>> =
            listOf(0 to "默认", 2 to "最近更新", 3 to "评分最高", 4 to "开播时间")

        private val VERSION_OPTIONS: List<Pair<Int, String>> =
            listOf(-1 to "全部", 1 to "正片", 2 to "剧场版", 3 to "OVA/其他")

        private val STATUS_OPTIONS: List<Pair<Int, String>> =
            listOf(-1 to "全部", 1 to "完结")
    }
}
