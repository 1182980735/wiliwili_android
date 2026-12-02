package blbl.cat3399.feature.bangumi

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
import blbl.cat3399.core.ui.AppToast
import blbl.cat3399.databinding.FragmentVideoGridBinding
import blbl.cat3399.databinding.ItemPgcFilterCardBinding
import blbl.cat3399.feature.my.BangumiDetailActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 番剧排行榜（热门榜）
 *
 * 数据来自 /pgc/season/rank/list，条目自带名次，卡片副标题展示「#名次 · 数据」。
 */
class BangumiRankFragment : Fragment() {
    private var _binding: FragmentVideoGridBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: RankAdapter
    private var loadJob: Job? = null
    private var dayType: Int = 3

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentVideoGridBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = RankAdapter { seasonId -> openSeason(seasonId) }
        binding.recycler.layoutManager = GridLayoutManager(requireContext(), spanCount())
        binding.recycler.adapter = adapter
        binding.recycler.setHasFixedSize(true)
        binding.swipeRefresh.setOnRefreshListener { load() }
        binding.btnFilter.visibility = View.GONE
        binding.btnTimeline.visibility = View.GONE
        load()
    }

    override fun onDestroyView() {
        loadJob?.cancel()
        loadJob = null
        _binding = null
        super.onDestroyView()
    }

    private fun spanCount(): Int = runCatching { BiliClient.prefs.pgcGridSpanCount }.getOrDefault(5).coerceIn(2, 6)

    private fun load() {
        loadJob?.cancel()
        binding.swipeRefresh.isRefreshing = true
        loadJob =
            lifecycleScope.launch {
                try {
                    val list = BiliApi.bangumiRank(seasonType = 1, dayType = dayType)
                    adapter.submit(list)
                    AppLog.d("BangumiRank", "loaded count=${list.size}")
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    AppLog.w("BangumiRank", "load failed", t)
                    AppToast.showLong(requireContext(), "排行榜加载失败：${t.message ?: "未知错误"}")
                } finally {
                    binding.swipeRefresh.isRefreshing = false
                }
            }
    }

    private fun openSeason(seasonId: Long) {
        if (seasonId <= 0L) return
        startActivity(
            android.content.Intent(requireContext(), BangumiDetailActivity::class.java)
                .putExtra(BangumiDetailActivity.EXTRA_SEASON_ID, seasonId),
        )
    }

    private class RankAdapter(
        private val onClick: (Long) -> Unit,
    ) : RecyclerView.Adapter<RankAdapter.Vh>() {
        private val items = ArrayList<BangumiSeason>()

        fun submit(next: List<BangumiSeason>) {
            items.clear()
            items.addAll(next)
            notifyDataSetChanged()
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
                val badge = buildList {
                    season.rank?.let { add("#$it") }
                    season.progressText?.takeIf { it.isNotBlank() }?.let { add(it) }
                    season.statText?.takeIf { it.isNotBlank() }?.let { add(it) }
                }.joinToString(" · ")
                b.tvCardBadge.text = badge
                b.tvCardBadge.visibility = if (badge.isBlank()) View.GONE else View.VISIBLE
                ImageLoader.loadInto(b.ivCover, ImageUrl.cover(season.coverUrl))
                b.root.setOnClickListener { onClick(season.seasonId) }
            }
        }
    }
}
