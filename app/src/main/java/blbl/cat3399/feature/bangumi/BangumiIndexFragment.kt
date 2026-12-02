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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 找番：按排序 / 地区 / 年份筛选番剧
 *
 * 服务端实测：`order` 与 `area`（仅 2=日本、3=美国）生效；
 * `style_id` / `copyright` / `season_version` 传任意值都返回全量，因此暂不提供对应筛选项，
 * 避免出现"点了没反应"的无效控件。
 */
class BangumiIndexFragment : Fragment() {
    private var _binding: FragmentBangumiIndexBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: IndexAdapter
    private var order: Int = 0
    private var area: Int = -1
    private var year: Int = -1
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
        binding.btnOrder.setOnClickListener { pickOrder() }
        binding.btnArea.setOnClickListener { pickArea() }
        binding.btnYear.setOnClickListener { pickYear() }
        reload()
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
                            year = year,
                            isFinish = -1,
                            area = area,
                            page = page,
                        )
                    if (page == 1) adapter.submit(result.items) else adapter.append(result.items)
                    page += 1
                    hasNext = result.hasNext
                    showHint(if (result.items.isEmpty() && page == 2) "没有符合条件的结果" else null)
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    AppLog.w("BangumiIndex", "load failed order=$order area=$area year=$year page=$page", t)
                    showHint("加载失败：${t.message ?: "未知错误"}")
                } finally {
                    loading = false
                }
            }
    }

    private fun showHint(text: String?) {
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
            context = requireContext(),
            title = "排序",
            items = options.map { it.second },
            checkedIndex = options.indexOfFirst { it.first == order },
        ) { index, _ ->
            order = options.getOrNull(index)?.first ?: return@singleChoice
            binding.btnOrder.text = "排序：${options[index].second}"
            reload()
        }
    }

    private fun pickArea() {
        val options = AREA_OPTIONS
        AppPopup.singleChoice(
            context = requireContext(),
            title = "地区",
            items = options.map { it.second },
            checkedIndex = options.indexOfFirst { it.first == area },
        ) { index, _ ->
            area = options.getOrNull(index)?.first ?: return@singleChoice
            binding.btnArea.text = "地区：${options[index].second}"
            reload()
        }
    }

    private fun pickYear() {
        val options = YEAR_OPTIONS
        AppPopup.singleChoice(
            context = requireContext(),
            title = "年份",
            items = options.map { it.second },
            checkedIndex = options.indexOfFirst { it.first == year },
        ) { index, _ ->
            year = options.getOrNull(index)?.first ?: return@singleChoice
            binding.btnYear.text = "年份：${options[index].second}"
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

        val YEAR_OPTIONS: List<Pair<Int, String>> =
            buildList {
                add(-1 to "不限")
                for (y in 2026 downTo 2015) add(y to "${y}年")
            }
    }
}
