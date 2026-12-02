package blbl.cat3399.feature.bangumi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.image.ImageUrl
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.model.TimelineDay
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.ui.BaseActivity
import blbl.cat3399.core.ui.Immersive
import blbl.cat3399.databinding.ActivityBangumiTimelineBinding
import blbl.cat3399.databinding.ItemTimelineDayBinding
import blbl.cat3399.databinding.ItemTimelineEpisodeBinding
import blbl.cat3399.feature.my.BangumiDetailActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 番剧时间表
 *
 * 展示今天起 7 天内各番剧 / 国创 / 电影的更新时间，点击卡片进入番剧详情。
 */
class BangumiTimelineActivity : BaseActivity() {
    private lateinit var binding: ActivityBangumiTimelineBinding
    private lateinit var adapter: TimelineAdapter
    private var types: Int = 1
    private var loadJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBangumiTimelineBinding.inflate(layoutInflater)
        setContentView(binding.root)
        Immersive.apply(this, BiliClient.prefs.fullscreenEnabled)

        binding.btnBack.setOnClickListener { finish() }
        adapter = TimelineAdapter { seasonId -> openSeason(seasonId) }
        binding.recyclerTimeline.layoutManager = LinearLayoutManager(this)
        binding.recyclerTimeline.adapter = adapter

        binding.btnTypeBangumi.setOnClickListener { switchType(1) }
        binding.btnTypeGuochuang.setOnClickListener { switchType(4) }
        binding.btnTypeMovie.setOnClickListener { switchType(3) }

        switchType(intent.getIntExtra(EXTRA_TYPES, 1))
        binding.recyclerTimeline.post { binding.recyclerTimeline.requestFocus() }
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

    private fun switchType(next: Int) {
        if (types == next && adapter.itemCount > 0) return
        types = next
        updateTypeButtons()
        reload()
    }

    private fun updateTypeButtons() {
        val buttons =
            listOf(
                binding.btnTypeBangumi to 1,
                binding.btnTypeGuochuang to 4,
                binding.btnTypeMovie to 3,
            )
        buttons.forEach { (view, type) ->
            view.alpha = if (type == types) 1f else 0.55f
            view.isSelected = type == types
        }
        binding.tvTitle.text =
            when (types) {
                3 -> "电影时间表"
                4 -> "国创时间表"
                else -> "番剧时间表"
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
                    AppLog.w("Timeline", "load failed types=$types", t)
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
            Intent(this, BangumiDetailActivity::class.java)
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

    companion object {
        private const val EXTRA_TYPES = "types"

        fun intent(
            context: Context,
            types: Int = 1,
        ): Intent = Intent(context, BangumiTimelineActivity::class.java).putExtra(EXTRA_TYPES, types)
    }
}
