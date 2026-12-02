package blbl.cat3399.feature.bangumi

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.image.ImageUrl
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.model.TimelineDay
import blbl.cat3399.databinding.FragmentBangumiTimelineBinding
import blbl.cat3399.databinding.ItemTimelineDayBinding
import blbl.cat3399.databinding.ItemTimelineEpisodeBinding
import blbl.cat3399.feature.my.BangumiDetailActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 新番时间表（Fragment 版，供番剧 Tab 内嵌）。 */
class BangumiTimelineFragment : Fragment() {
    private var _binding: FragmentBangumiTimelineBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: TimelineAdapter
    private var types: Int = 1
    private var loadJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentBangumiTimelineBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = TimelineAdapter { seasonId -> openSeason(seasonId) }
        binding.recyclerTimeline.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerTimeline.adapter = adapter
        binding.btnTypeBangumi.setOnClickListener { switchType(1) }
        binding.btnTypeGuochuang.setOnClickListener { switchType(4) }
        binding.btnTypeMovie.setOnClickListener { switchType(3) }
        updateButtons()
        reload()
    }

    override fun onDestroyView() {
        loadJob?.cancel()
        loadJob = null
        _binding = null
        super.onDestroyView()
    }

    private fun switchType(next: Int) {
        if (types == next) return
        types = next
        updateButtons()
        reload()
    }

    private fun updateButtons() {
        listOf(
            binding.btnTypeBangumi to 1,
            binding.btnTypeGuochuang to 4,
            binding.btnTypeMovie to 3,
        ).forEach { (view, type) ->
            view.alpha = if (type == types) 1f else 0.55f
            view.isSelected = type == types
        }
    }

    private fun reload() {
        loadJob?.cancel()
        adapter.submit(emptyList())
        showHint("加载中…")
        loadJob =
            lifecycleScope.launch {
                try {
                    val days = BiliApi.bangumiTimeline(types = types, before = 0, after = 6)
                    adapter.submit(days)
                    showHint(if (days.isEmpty()) "没有查到更新时间" else null)
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    AppLog.w("BangumiTimeline", "load failed types=$types", t)
                    showHint("加载失败：${t.message ?: "未知错误"}")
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

    private fun openSeason(seasonId: Long) {
        if (seasonId <= 0L) return
        startActivity(
            Intent(requireContext(), BangumiDetailActivity::class.java)
                .putExtra(BangumiDetailActivity.EXTRA_SEASON_ID, seasonId),
        )
    }

    private class TimelineAdapter(
        private val onEpisodeClick: (Long) -> Unit,
    ) : RecyclerView.Adapter<TimelineAdapter.Vh>() {
        private val items = ArrayList<TimelineDay>()

        fun submit(next: List<TimelineDay>) {
            items.clear()
            items.addAll(next)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Vh =
            Vh(ItemTimelineDayBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Vh, position: Int) {
            holder.bind(items[position], onEpisodeClick)
        }

        class Vh(
            private val b: ItemTimelineDayBinding,
        ) : RecyclerView.ViewHolder(b.root) {
            fun bind(day: TimelineDay, onEpisodeClick: (Long) -> Unit) {
                val prefix = day.weekdayLabel.ifBlank { day.date }
                val suffix = if (day.isToday) " · 今天" else ""
                b.tvDay.text =
                    if (day.episodes.isEmpty()) {
                        "$prefix · ${day.date}$suffix · 无更新"
                    } else {
                        "$prefix · ${day.date}$suffix"
                    }
                b.llEpisodes.removeAllViews()
                val inflater = LayoutInflater.from(b.root.context)
                day.episodes.forEach { ep ->
                    val item = ItemTimelineEpisodeBinding.inflate(inflater, b.llEpisodes, false)
                    item.tvEpTitle.text = ep.title
                    item.tvEpTime.text =
                        buildList {
                            ep.pubIndex?.let { add(it) }
                            ep.pubTime?.let { add(it) }
                            if (ep.delay) add("延期")
                        }.joinToString(" · ").ifBlank { "待更新" }
                    ImageLoader.loadInto(item.ivCover, ImageUrl.cover(ep.coverUrl))
                    item.root.setOnClickListener { onEpisodeClick(ep.seasonId) }
                    b.llEpisodes.addView(item.root)
                }
            }
        }
    }
}
