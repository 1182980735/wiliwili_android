package blbl.cat3399.feature.dynamic

import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.core.api.BiliApi.DynamicArticleCard
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.image.ImageUrl
import blbl.cat3399.core.util.Format
import blbl.cat3399.databinding.ItemDynamicArticleBinding
import blbl.cat3399.databinding.ItemDynamicVideoThumbBinding
import blbl.cat3399.feature.following.UpDetailActivity

/**
 * 图文动态卡片适配器。
 *
 * 按官方客户端样式渲染：头像 + 昵称 + 时间、正文（超长折叠为「展开全部」）、多图横排、
 * 底部转发 / 评论 / 点赞。视频与直播动态走各自的卡片适配器，不经过这里。
 */
internal class DynamicArticleAdapter(
    private val onClick: (DynamicArticleCard) -> Unit,
) : RecyclerView.Adapter<DynamicArticleAdapter.Vh>() {
    private val items = ArrayList<DynamicArticleCard>()

    /** 已展开正文的动态 id，列表复用时保持展开状态。 */
    private val expandedIds = HashSet<Long>()

    init {
        setHasStableIds(true)
    }

    fun invalidateSizing() {
        if (items.isEmpty()) return
        notifyDataSetChanged()
    }

    fun submit(list: List<DynamicArticleCard>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    fun append(list: List<DynamicArticleCard>) {
        if (list.isEmpty()) return
        val start = items.size
        items.addAll(list)
        notifyItemRangeInserted(start, list.size)
    }

    fun snapshot(): List<DynamicArticleCard> = items.toList()

    override fun getItemId(position: Int): Long = items[position].id

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Vh {
        val binding = ItemDynamicArticleBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Vh(binding)
    }

    override fun onBindViewHolder(holder: Vh, position: Int) {
        val item = items[position]
        holder.bind(
            item = item,
            expanded = expandedIds.contains(item.id),
            onClick = onClick,
            onToggleExpand = {
                if (expandedIds.contains(item.id)) expandedIds.remove(item.id) else expandedIds.add(item.id)
                notifyItemChanged(holder.bindingAdapterPosition.takeIf { it >= 0 } ?: position)
            },
        )
    }

    override fun getItemCount(): Int = items.size

    class Vh(
        private val binding: ItemDynamicArticleBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(
            item: DynamicArticleCard,
            expanded: Boolean,
            onClick: (DynamicArticleCard) -> Unit,
            onToggleExpand: () -> Unit,
        ) {
            binding.tvAuthorName.text = item.authorName.ifBlank { "未知用户" }
            binding.tvPublishTime.text =
                buildList {
                    item.publishTime?.let { Format.pubDateText(it) }?.takeIf { it.isNotBlank() }?.let { add(it) }
                    if (item.isForward) add("转发")
                }.joinToString(" · ")
            ImageLoader.loadInto(binding.ivAuthorFace, ImageUrl.avatar(item.authorFace))
            // 点头像进 UP 个人空间；头像单独可聚焦，避免被整卡点击吞掉。
            val authorMid = item.authorMid
            if (authorMid != null && authorMid > 0L) {
                binding.ivAuthorFace.isClickable = true
                binding.ivAuthorFace.isFocusable = true
                binding.ivAuthorFace.setOnClickListener {
                    blbl.cat3399.core.log.AppLog.d("DynFace", "avatar clicked mid=$authorMid")
                    it.context.startActivity(
                        Intent(it.context, UpDetailActivity::class.java)
                            .putExtra(UpDetailActivity.EXTRA_MID, authorMid)
                            .putExtra(UpDetailActivity.EXTRA_NAME, item.authorName),
                    )
                }
            } else {
                binding.ivAuthorFace.setOnClickListener(null)
                binding.ivAuthorFace.isClickable = false
                binding.ivAuthorFace.isFocusable = false
            }

            // 正文：标题与摘要合并展示，超过阈值时折叠并提供「展开全部」。
            val body =
                buildString {
                    val title = item.title.takeIf { it.isNotBlank() && it != "动态" && it != "转发动态" }
                    if (title != null) append(title)
                    val summary = item.summary.orEmpty()
                    if (summary.isNotBlank() && title?.contains(summary) != true) {
                        if (isNotEmpty()) append("\n\n")
                        append(summary)
                    }
                }
            // 正文为空（纯转发 / 无文字动态）时不展示占位符，避免出现孤零零的「动态」二字。
            binding.tvArticleText.isVisible = body.isNotBlank()
            binding.tvArticleText.text = body
            val collapsible = body.length > COLLAPSE_CHARS
            binding.tvArticleText.maxLines = if (expanded || !collapsible) Int.MAX_VALUE else COLLAPSE_LINES
            binding.btnExpandText.isVisible = collapsible
            binding.btnExpandText.text = if (expanded) "收起" else "展开全部"
            binding.btnExpandText.setOnClickListener { onToggleExpand() }

            val hasForward = !item.forwardText.isNullOrBlank() || !item.forwardAuthor.isNullOrBlank()
            binding.llForward.isVisible = hasForward
            if (hasForward) {
                binding.tvForwardAuthor.text = item.forwardAuthor?.let { "@$it" }.orEmpty()
                binding.tvForwardText.text = item.forwardText.orEmpty()
                binding.tvForwardText.isVisible = !item.forwardText.isNullOrBlank()
                // 转发原动态的配图（此前只解析未渲染）
                bindRowImages(binding.llForwardImages, item.forwardImages)
            }

            bindImages(item)

            // 底部操作栏只保留图标与数字，不再叠「转发 / 评论 / 点赞」文字。
            binding.btnDynamicForward.text =
                item.forwardCount?.takeIf { it > 0 }?.let { Format.count(it) }.orEmpty()
            binding.btnDynamicComment.text =
                item.commentCount?.takeIf { it > 0 }?.let { Format.count(it) }.orEmpty()
            binding.btnDynamicLike.text =
                item.likeCount?.takeIf { it > 0 }?.let { Format.count(it) }.orEmpty()

            val openDetail = View.OnClickListener { onClick(item) }
            binding.root.setOnClickListener(openDetail)
            binding.btnDynamicComment.setOnClickListener(openDetail)
            binding.btnExpandText.setOnFocusChangeListener(null)
        }

        /**
         * 通用横排缩略图：转发原动态配图用，固定高度、等宽平分，
         * 与主图区的视频封面逻辑区分开（原动态是图文，不需要 16:9 或角标）。
         */
        private fun bindRowImages(
            container: LinearLayout,
            urls: List<String>,
        ) {
            container.removeAllViews()
            val shown = urls.take(MAX_IMAGES)
            container.isVisible = shown.isNotEmpty()
            if (shown.isEmpty()) return
            val context = container.context
            val gap = (6 * context.resources.displayMetrics.density).toInt()
            val height = (100 * context.resources.displayMetrics.density).toInt()
            shown.forEachIndexed { index, url ->
                val iv =
                    ImageView(context).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        layoutParams =
                            LinearLayout.LayoutParams(0, height, 1f).apply {
                                if (index > 0) marginStart = gap
                            }
                    }
                ImageLoader.loadInto(iv, ImageUrl.cover(url))
                container.addView(iv)
            }
        }

        /** 多图横排：最多展示 3 张，超出部分忽略（点卡片进详情可看全部）。 */
        private fun bindImages(item: DynamicArticleCard) {
            val container = binding.llImages
            container.removeAllViews()
            // 转发视频动态优先用原视频封面；其余用自身多图，再回退单图 coverUrl。
            val forwardVideo = !item.forwardBvid.isNullOrBlank() && !item.forwardCoverUrl.isNullOrBlank()
            val urls =
                (
                    if (forwardVideo) {
                        listOfNotNull(item.forwardCoverUrl)
                    } else {
                        item.imageUrls.ifEmpty { listOfNotNull(item.coverUrl?.takeIf { it.isNotBlank() }) }
                    }
                ).take(MAX_IMAGES)
            container.isVisible = urls.isNotEmpty()
            if (urls.isEmpty()) return
            val context = container.context
            val gap = (6 * context.resources.displayMetrics.density).toInt()
            if (urls.size == 1) {
                // 单图（视频投稿类动态）：按封面 16:9 铺满卡片宽度，避免被压成扁条。
                val isVideo = !item.bvid.isNullOrBlank() || !item.forwardBvid.isNullOrBlank()
                if (isVideo) {
                    val thumb =
                        ItemDynamicVideoThumbBinding
                            .inflate(LayoutInflater.from(context), container, false)
                            .apply {
                                root.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0)
                                ivDynVideoCover.layoutParams =
                                    android.widget.FrameLayout.LayoutParams(
                                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                                    )
                                (item.viewCount ?: item.forwardViewCount)?.let {
                                    llDynVideoViews.isVisible = true
                                    tvDynVideoViews.text = Format.count(it)
                                } ?: run { llDynVideoViews.isVisible = false }
                                val dur = item.durationSec ?: item.forwardDurationSec ?: 0
                                if (dur > 0) {
                                    tvDynVideoDuration.isVisible = true
                                    tvDynVideoDuration.text = Format.duration(dur)
                                } else {
                                    tvDynVideoDuration.isVisible = false
                                }
                            }
                    ImageLoader.loadInto(thumb.ivDynVideoCover, ImageUrl.cover(urls.first()))
                    container.addView(thumb.root)
                    container.post {
                        val width = container.width
                        if (width > 0) {
                            thumb.root.layoutParams =
                                (thumb.root.layoutParams as LinearLayout.LayoutParams).apply {
                                    height = width * 9 / 16
                                }
                        }
                    }
                    return
                }
                val iv =
                    ImageView(context).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0)
                    }
                ImageLoader.loadInto(iv, ImageUrl.cover(urls.first()))
                container.addView(iv)
                container.post {
                    val width = container.width
                    if (width > 0) {
                        iv.layoutParams =
                            (iv.layoutParams as LinearLayout.LayoutParams).apply {
                                height = width * 9 / 16
                            }
                    }
                }
                return
            }
            val height = (108 * context.resources.displayMetrics.density).toInt()
            urls.forEachIndexed { index, url ->
                val iv =
                    ImageView(context).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        layoutParams =
                            LinearLayout.LayoutParams(0, height, 1f).apply {
                                if (index > 0) marginStart = gap
                            }
                    }
                ImageLoader.loadInto(iv, ImageUrl.cover(url))
                container.addView(iv)
            }
        }
    }

    private companion object {
        const val COLLAPSE_LINES = 6
        const val COLLAPSE_CHARS = 120
        const val MAX_IMAGES = 3
    }
}
