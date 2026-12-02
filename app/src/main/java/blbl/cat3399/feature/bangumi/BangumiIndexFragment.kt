package blbl.cat3399.feature.bangumi

import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.R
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
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 找番：筛选项全部来自 /pgc/season/index/condition。
 *
 * 官方索引页的 9 组筛选（类型 / 配音 / 地区 / 状态 / 版权 / 付费 / 季度 / 年份 / 风格）
 * 由服务端下发，包含 year 的区间格式（[2024,2025)）与 area/copyright 的逗号串，
 * 因此这里统一按字符串透传，不做数值假设；排序不在其中，固定 5 档。
 */
class BangumiIndexFragment : Fragment(), RefreshKeyHandler {
    private var _binding: FragmentBangumiIndexBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: IndexAdapter
    private val selections = linkedMapOf<String, String>()
    private val filterDefs = mutableListOf<FilterEntry>()
    private var order: Int = 0
    private var page: Int = 1
    private var hasNext: Boolean = true
    private var loading: Boolean = false
    private var loadJob: Job? = null
    private var filtersLoaded: Boolean = false

    private data class FilterEntry(
        val field: String,
        val name: String,
        val values: List<Pair<String, String>>,
        var selected: String,
        val isOrder: Boolean = false,
    )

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
        if (filtersLoaded) {
            renderFilters()
            reload()
        } else {
            loadFilterDefs()
        }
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

    private fun loadFilterDefs() {
        loadJob?.cancel()
        showHint("加载筛选项…")
        loadJob =
            lifecycleScope.launch {
                try {
                    val defs = BiliApi.pgcSeasonIndexCondition(seasonType = 1)
                    filterDefs.clear()
                    filterDefs.add(FilterEntry("order", "排序", ORDER_OPTIONS, order.toString(), isOrder = true))
                    defs.forEach { f ->
                        selections.putIfAbsent(f.field, "-1")
                        filterDefs.add(
                            FilterEntry(
                                field = f.field,
                                name = f.name,
                                values = f.values,
                                selected = selections[f.field] ?: "-1",
                            ),
                        )
                    }
                    filtersLoaded = true
                    renderFilters()
                    reload()
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    AppLog.w("BangumiIndex", "load filters failed", t)
                    showHint("筛选项加载失败：${t.message ?: "未知错误"}")
                    // 退回固定维度，至少保证能浏览
                    filterDefs.clear()
                    filterDefs.add(FilterEntry("order", "排序", ORDER_OPTIONS, order.toString(), isOrder = true))
                    renderFilters()
                    reload()
                }
            }
    }

    private fun renderFilters() {
        val b = _binding ?: return
        b.rowFilter1.removeAllViews()
        b.rowFilter2.removeAllViews()
        filterDefs.forEachIndexed { index, entry ->
            addChip(if (index < 5) b.rowFilter1 else b.rowFilter2, entry)
        }
    }

    private fun addChip(
        parent: LinearLayout,
        entry: FilterEntry,
    ) {
        val ctx = requireContext()
        val label =
            entry.values.firstOrNull { it.first == entry.selected }?.second
                ?: "全部"
        val view =
            TextView(ctx).apply {
                text = "${entry.name}：$label"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(MaterialColors.getColor(this, R.attr.blblOnPageBackdrop))
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(6), dp(12), dp(6))
                isFocusable = true
                setBackgroundResource(resolveAttrDrawable(R.attr.blblFocusBgRound))
                setOnClickListener { showPicker(entry) }
            }
        val lp =
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { if (parent.childCount > 0) marginStart = dp(8) }
        parent.addView(view, lp)
    }

    private fun showPicker(entry: FilterEntry) {
        AppPopup.singleChoice(
            context = requireContext(),
            title = entry.name,
            items = entry.values.map { it.second },
            checkedIndex = entry.values.indexOfFirst { it.first == entry.selected },
        ) { index, _ ->
            val picked = entry.values.getOrNull(index) ?: return@singleChoice
            entry.selected = picked.first
            if (entry.isOrder) order = picked.first.toIntOrNull() ?: 0 else selections[entry.field] = picked.first
            renderFilters()
            reload()
        }
    }

    private fun resolveAttrDrawable(attr: Int): Int {
        val value = TypedValue()
        requireContext().theme.resolveAttribute(attr, value, true)
        return value.resourceId
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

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
                            area = selections["area"] ?: "-1",
                            seasonVersion = selections["season_version"] ?: "-1",
                            isFinish = selections["is_finish"] ?: "-1",
                            copyright = selections["copyright"] ?: "-1",
                            seasonStatus = selections["season_status"] ?: "-1",
                            spokenLanguageType = selections["spoken_language_type"] ?: "-1",
                            seasonMonth = selections["season_month"] ?: "-1",
                            styleId = selections["style_id"] ?: "-1",
                            year = selections["year"] ?: "-1",
                            page = page,
                        )
                    if (page == 1) adapter.submit(result.items) else adapter.append(result.items)
                    page += 1
                    hasNext = result.hasNext
                    showHint(if (result.items.isEmpty() && page == 2) "没有符合条件的结果" else null)
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    AppLog.w("BangumiIndex", "load failed selections=$selections order=$order page=$page", t)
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
        val ORDER_OPTIONS: List<Pair<String, String>> =
            listOf("0" to "综合", "1" to "最多追番", "3" to "最多播放", "4" to "最近更新", "5" to "最高评分")
    }
}
