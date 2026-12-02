package blbl.cat3399.feature.bangumi

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.image.ImageUrl
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.model.BangumiSeason
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.ui.popup.AppPopup
import blbl.cat3399.databinding.FragmentBangumiIndexBinding
import blbl.cat3399.databinding.ItemPgcFilterCardBinding
import blbl.cat3399.feature.my.BangumiDetailActivity
import blbl.cat3399.ui.RefreshKeyHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 找番：按 排序 / 地区 / 版本 / 状态 筛选番剧
 *
 * 维度均经服务端实测确认生效：
 * - order：0 综合、3 最多播放、4 最近更新、5 最高评分
 * - area：-1 全部、2 日本、3 美国（其余取值服务端忽略）
 * - season_version：-1 全部、1 正片、2 剧场版、3 OVA/其他
 * - season_status：-1 全部、1 完结（2 及以后无效）
 *
 * 时间维度（year / season_month / start_date）实测完全无效，因此不提供年份筛选。
 */
class BangumiIndexFragment : Fragment(), RefreshKeyHandler {
    private var _binding: FragmentBangumiIndexBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: IndexAdapter
    private var order: Int = 0
    private var area: Int = -1
    private var seasonVersion: Int = -1
    private var seasonStatus: Int = -1
    private var spokenLanguageType: Int = -1
    private var copyright: Int = -1
    private var seasonMonth: Int = -1
    private var page: Int = 1
    private var hasNext: Boolean = true
    private var loading: Boolean = false
    private var loadJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentBangumiIndexBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = IndexAdapter { seasonId -> openSeason(seasonId) }
        val layoutManager = GridLayoutManager(requireContext(), spanCount())
        binding.recyclerIndex.layoutManager = layoutManager
        binding.recyclerIndex.adapter = adapter
        binding.recyclerIndex.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    if (dy <= 0) return
                    if (layoutManager.findLastVisibleItemPosition() >= adapter.itemCount - 4) loadMore()
                }
            },
        )
        binding.swipeRefresh.setOnRefreshListener { reload() }
        binding.btnOrder.setOnClickListener { pickOrder() }
        binding.btnArea.setOnClickListener { pickArea() }
        binding.btnVersion.setOnClickListener { pickVersion() }
        binding.btnStatus.setOnClickListener { pickStatus() }
        binding.btnSpoken.setOnClickListener { pickSpoken() }
        binding.btnCopyright.setOnClickListener { pickCopyright() }
        binding.btnMonth.setOnClickListener { pickMonth() }
        reload()
    }

    override fun handleRefreshKey(): Boolean {
        val b = _binding ?: return false
        if (!isResumed) return false
        if (b.swipeRefresh.isRefreshing) return true
        b.swipeRefresh.isRefreshing = true
        reload()
        return true
    }

    override fun onDestroyView() {
        loadJob?.cancel()
        loadJob = null
        _binding = null
        super.onDestroyView()
    }

    private fun spanCount(): Int = runCatching { BiliClient.prefs.pgcGridSpanCount }.getOrDefault(5).coerceIn(2, 6)

    private fun reload() {
        loadJob?.cancel()
        page = 1
        hasNext = true
        adapter.submit(emptyList())
        showHint("加载中…")
        loadMore(force = true)
    }

    private fun loadMore(force: Boolean = false) {
        if (loading) return
        if (!force && !hasNext) return
        loading = true
        loadJob =
            lifecycleScope.launch {
                try {
                    val result =
                        BiliApi.pgcSeasonIndex(
                            seasonType = 1,
                            order = order,
                            area = area,
                            seasonVersion = seasonVersion,
                            seasonStatus = seasonStatus,
                            spokenLanguageType = spokenLanguageType,
                            copyright = copyright,
                            seasonMonth = seasonMonth,
                            page = page,
                        )
                    if (page == 1) adapter.submit(result.items) else adapter.append(result.items)
                    page += 1
                    hasNext = result.hasNext
                    showHint(if (result.items.isEmpty() && page == 2) "没有符合条件的结果" else null)
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    AppLog.w(
                        "BangumiIndex",
                        "load failed order=$order area=$area version=$seasonVersion status=$seasonStatus page=$page",
                        t,
                    )
                    showHint("加载失败：${t.message ?: "未知错误"}")
                } finally {
                    loading = false
                    _binding?.swipeRefresh?.isRefreshing = false
                }
            }
    }

    private fun showHint(text: String?) {
        val b = _binding ?: return
        if (text.isNullOrBlank()) {
            b.tvHint.visibility = View.GONE
        } else {
            b.tvHint.text = text
            b.tvHint.visibility = View.VISIBLE
        }
    }

    private fun pickOrder() =
        pickOption("排序", ORDER_OPTIONS, order) { value, label ->
            order = value
            binding.btnOrder.text = "排序：$label"
        }

    private fun pickArea() =
        pickOption("地区", AREA_OPTIONS, area) { value, label ->
            area = value
            binding.btnArea.text = "地区：$label"
        }

    private fun pickVersion() =
        pickOption("版本类型", VERSION_OPTIONS, seasonVersion) { value, label ->
            seasonVersion = value
            binding.btnVersion.text = "版本：$label"
        }

    private fun pickStatus() =
        pickOption("状态", STATUS_OPTIONS, seasonStatus) { value, label ->
            seasonStatus = value
            binding.btnStatus.text = "状态：$label"
        }

    private fun pickSpoken() =
        pickOption("配音类型", SPOKEN_OPTIONS, spokenLanguageType) { value, label ->
            spokenLanguageType = value
            binding.btnSpoken.text = "配音：$label"
        }

    private fun pickCopyright() =
        pickOption("版权类型", COPYRIGHT_OPTIONS, copyright) { value, label ->
            copyright = value
            binding.btnCopyright.text = "版权：$label"
        }

    private fun pickMonth() =
        pickOption("季度", MONTH_OPTIONS, seasonMonth) { value, label ->
            seasonMonth = value
            binding.btnMonth.text = "季度：$label"
        }

    private fun pickOption(
        title: String,
        options: List<Pair<Int, String>>,
        current: Int,
        onPicked: (Int, String) -> Unit,
    ) {
        AppPopup.singleChoice(
            context = requireContext(),
            title = title,
            items = options.map { it.second },
            checkedIndex = options.indexOfFirst { it.first == current },
        ) { index, _ ->
            val option = options.getOrNull(index) ?: return@singleChoice
            onPicked(option.first, option.second)
            reload()
        }
    }

    private fun openSeason(seasonId: Long) {
        if (seasonId <= 0L) return
        startActivity(
            Intent(requireContext(), BangumiDetailActivity::class.java)
                .putExtra(BangumiDetailActivity.EXTRA_SEASON_ID, seasonId),
        )
    }

    private class IndexAdapter(
        private val onClick: (Long) -> Unit,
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
            fun bind(season: BangumiSeason, onClick: (Long) -> Unit) {
                b.tvCardTitle.text = season.title
                b.tvCardBadge.text = season.progressText.orEmpty()
                b.tvCardBadge.visibility = if (season.progressText.isNullOrBlank()) View.GONE else View.VISIBLE
                ImageLoader.loadInto(b.ivCover, ImageUrl.cover(season.coverUrl))
                b.root.setOnClickListener { onClick(season.seasonId) }
            }
        }
    }

    private companion object {
        val ORDER_OPTIONS: List<Pair<Int, String>> =
            listOf(0 to "综合", 3 to "最多播放", 4 to "最近更新", 5 to "最高评分")

        val AREA_OPTIONS: List<Pair<Int, String>> =
            listOf(-1 to "全部", 2 to "日本", 3 to "美国")

        val VERSION_OPTIONS: List<Pair<Int, String>> =
            listOf(-1 to "全部", 1 to "正片", 2 to "剧场版", 3 to "OVA/其他")

        val STATUS_OPTIONS: List<Pair<Int, String>> =
            listOf(-1 to "全部", 1 to "完结")

        val SPOKEN_OPTIONS: List<Pair<Int, String>> =
            listOf(-1 to "全部", 1 to "原声", 2 to "中文配音")

        val COPYRIGHT_OPTIONS: List<Pair<Int, String>> =
            listOf(-1 to "全部", 3 to "独家")

        val MONTH_OPTIONS: List<Pair<Int, String>> =
            listOf(-1 to "全部", 1 to "1月", 4 to "4月", 7 to "7月", 10 to "10月")
    }
}
