package blbl.cat3399.feature.video

import android.text.Layout
import android.text.StaticLayout
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.TextureView
import android.view.View
import android.content.res.ColorStateList
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import androidx.media3.ui.PlayerView
import com.google.android.material.imageview.ShapeableImageView
import androidx.core.view.isVisible
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.model.VideoTag
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.image.ImageUrl
import blbl.cat3399.core.model.VideoCard
import blbl.cat3399.core.ui.cloneInUserScale
import blbl.cat3399.core.util.Format
import blbl.cat3399.databinding.ItemVideoDetailHeaderBinding
import blbl.cat3399.feature.player.HoldToTriggerController
import blbl.cat3399.feature.player.danmaku.DanmakuView
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import java.lang.ref.WeakReference

private const val DESC_COLLAPSED_TEXT_LINES = 4

internal data class InlinePlayerViews(
    val playerView: PlayerView,
    val ijkSurface: TextureView,
    val danmakuView: DanmakuView,
    val controls: View,
    val quickActions: View,
    val btnPlay: ImageButton,
    val seekBar: SeekBar,
    val time: TextView,
    val loading: ProgressBar,
    val coverPlay: ImageButton,
    val btnQuality: TextView,
    val btnFullscreen: TextView,
    val btnVolume: TextView,
    val btnSpeed: TextView,
    val btnDanmaku: TextView,
    val btnSettings: TextView,
    val btnPlaylist: TextView,
    val btnStats: TextView,
    val coverImage: ShapeableImageView,
)

class VideoDetailHeaderAdapter(
    private val onPlayClick: () -> Unit,
    private val onUpClick: () -> Unit,
    private val onTabClick: (tabName: String) -> Unit,
    private val onTagClick: (tag: VideoTag) -> Unit,
    private val onLikeClick: () -> Unit,
    private val onLikeLongPress: () -> Unit,
    private val onCoinClick: () -> Unit,
    private val onFavClick: () -> Unit,
    private val onSecondaryClick: () -> Unit,
    private val onShareClick: (() -> Unit)? = null,
    private val onDownloadClick: (() -> Unit)? = null,
    private val onSendDanmakuClick: (() -> Unit)? = null,
    private val onCommentsClick: (() -> Unit)? = null,
    private val onUpCardFocused: (() -> Unit)? = null,
    private val onPrimaryActionFocused: (() -> Unit)? = null,
    private val onSecondaryActionFocused: (() -> Unit)? = null,
    private val onPartsOrderClick: () -> Unit,
    private val onSeasonOrderClick: () -> Unit,
    private val onPartCardClick: (card: VideoCard, index: Int) -> Unit,
    private val onSeasonCardClick: (card: VideoCard, index: Int) -> Unit,
    /** 非空时 meta 行可点击，用于番剧详情的评分入口。 */
    private val onMetaClick: (() -> Unit)? = null,
    /** 非空时封面支持长按查看大图。 */
    private val onCoverLongClick: (() -> Unit)? = null,
) : RecyclerView.Adapter<VideoDetailHeaderAdapter.Vh>() {
    private var holderRef: WeakReference<Vh>? = null
    private var forcedCoverHeightPx: Int = 0
    // 记录创建过的弹幕视图：宿主页销毁时统一释放其渲染线程与缓存。
    // 列表滚动导致的临时 detach 只 stop，不影响滚回后继续显示弹幕。
    private val createdDanmakuViews = ArrayList<DanmakuView>()

    private var title: String? = null
    private var metaText: String? = null
    private var desc: String? = null
    private var descKey: String? = null
    private var descExpanded: Boolean = false
    private var coverUrl: String? = null
    private var accessBadgeText: String? = null
    private var usePosterCover: Boolean = false
    private var upName: String? = null
    private var upAvatar: String? = null
    private var upOfficial: String? = null
    private var aiSummary: String? = null
    private var tabName: String? = null
    private var tags: List<VideoTag> = emptyList()

    private var primaryButtonText: String? = null
    private var secondaryButtonText: String? = null
    private var showActions: Boolean = true
    private var actionLiked: Boolean = false
    private var actionCoinCount: Int = 0
    private var actionFavored: Boolean = false
    private var actionLikeTotal: Long? = null
    private var actionCoinTotal: Long? = null
    private var actionFavTotal: Long? = null
    private var actionReplyTotal: Long? = null
    private var actionShareTotal: Long? = null
    private var showCommentsAction: Boolean = false

    private var partsHeaderText: String? = null
    private var partsCards: List<VideoCard> = emptyList()
    private var partsSelectedKey: String? = null
    private var partsOrderReversed: Boolean = false
    private var partsAutoScrollToSelected: Boolean = true
    private var partsScrollToStart: Boolean = false

    private var seasonHeaderText: String? = null
    private var seasonCards: List<VideoCard> = emptyList()
    private var seasonSelectedKey: String? = null
    private var seasonOrderReversed: Boolean = false
    private var seasonAutoScrollToSelected: Boolean = true
    private var seasonScrollToStart: Boolean = false

    private var recommendHeaderText: String? = null
    private var ratingScore: Double? = null

    init {
        setHasStableIds(true)
    }

    override fun getItemId(position: Int): Long = 1L

    override fun getItemCount(): Int = 1

    fun requestFocusPlay(): Boolean {
        val holder = holderRef?.get()
        if (holder == null) {
            AppLog.d("VideoDetail", "requestFocusPlay holder=null")
            return false
        }
        val button = holder.binding.btnPlay
        button.isFocusableInTouchMode = true
        if (button.requestFocus()) return true
        return button.requestFocusFromTouch()
    }

    fun requestFocusLike(): Boolean = holderRef?.get()?.binding?.btnLike?.requestFocus() == true

    internal fun inlinePlayerViews(): InlinePlayerViews? {
        val b = holderRef?.get()?.binding ?: return null
        return InlinePlayerViews(
            playerView = b.inlinePlayerView,
            ijkSurface = b.inlineIjkSurface,
            danmakuView = b.inlineDanmakuView,
            controls = b.inlineControls,
            quickActions = b.inlineQuickActions,
            btnPlay = b.inlineBtnPlay,
            seekBar = b.inlineSeek,
            time = b.inlineTime,
            loading = b.inlineLoading,
            coverPlay = b.btnCoverPlay,
            btnQuality = b.inlineBtnQuality,
            btnFullscreen = b.inlineBtnFullscreen,
            btnVolume = b.inlineBtnVolume,
            btnSpeed = b.inlineBtnSpeed,
            btnDanmaku = b.inlineBtnDanmaku,
            btnSettings = b.inlineBtnSettings,
            btnPlaylist = b.inlineBtnPlaylist,
            btnStats = b.inlineBtnStats,
            coverImage = b.ivCover,
        )
    }

    fun requestFocusCoin(): Boolean = holderRef?.get()?.binding?.btnCoin?.requestFocus() == true

    fun requestFocusFav(): Boolean = holderRef?.get()?.binding?.btnFav?.requestFocus() == true

    fun requestFocusPartsOrder(): Boolean = holderRef?.get()?.binding?.btnPartsOrder?.requestFocus() == true

    fun requestFocusSeasonOrder(): Boolean = holderRef?.get()?.binding?.btnSeasonOrder?.requestFocus() == true

    fun invalidateSizing() {
        notifyItemChanged(0)
    }

    fun setCoverHeightPx(heightPx: Int) {
        val safeHeight = heightPx.coerceAtLeast(1)
        if (safeHeight == forcedCoverHeightPx) return
        forcedCoverHeightPx = safeHeight
        val holder = holderRef?.get()
        if (holder == null) {
            notifyItemChanged(0)
        } else {
            holder.applyCoverHeight(safeHeight)
        }
    }

    fun update(
        title: String?,
        metaText: String?,
        desc: String?,
        coverUrl: String?,
        accessBadgeText: String? = null,
        usePosterCover: Boolean,
        upName: String?,
        upAvatar: String?,
        tabName: String?,
        tags: List<VideoTag>,
        primaryButtonText: String?,
        secondaryButtonText: String?,
        showActions: Boolean,
        actionLiked: Boolean = false,
        actionCoinCount: Int = 0,
        actionFavored: Boolean = false,
        actionLikeTotal: Long? = null,
        actionCoinTotal: Long? = null,
        actionFavTotal: Long? = null,
        actionReplyTotal: Long? = null,
        actionShareTotal: Long? = null,
        showCommentsAction: Boolean = showActions,
        partsHeaderText: String?,
        partsCards: List<VideoCard>,
        partsSelectedKey: String?,
        partsOrderReversed: Boolean,
        partsAutoScrollToSelected: Boolean = true,
        partsScrollToStart: Boolean = false,
        seasonHeaderText: String?,
        seasonCards: List<VideoCard>,
        seasonSelectedKey: String?,
        seasonOrderReversed: Boolean,
        seasonAutoScrollToSelected: Boolean = true,
        seasonScrollToStart: Boolean = false,
        recommendHeaderText: String?,
        /** UP 主认证说明，非空时替换角色行文案。 */
        upOfficial: String? = null,
        /** AI 摘要，null 表示无摘要（整块隐藏）。 */
        aiSummary: String? = null,
            /** 番剧评分（10 分制），null 表示不展示评分块。 */
        ratingScore: Double? = null,
    ) {
        val nextDescKey = desc?.trim()?.takeIf { it.isNotBlank() }
        if (nextDescKey != descKey) {
            descKey = nextDescKey
            descExpanded = false
        }

        this.upOfficial = upOfficial
        this.aiSummary = aiSummary
        this.title = title
        this.metaText = metaText
        this.desc = desc
        this.coverUrl = coverUrl
        this.accessBadgeText = accessBadgeText
        this.usePosterCover = usePosterCover
        this.upName = upName
        this.upAvatar = upAvatar
        this.tabName = tabName
        this.tags = tags

        this.primaryButtonText = primaryButtonText
        this.secondaryButtonText = secondaryButtonText
        this.showActions = showActions
        this.actionLiked = actionLiked
        this.actionCoinCount = actionCoinCount
        this.actionFavored = actionFavored
        this.actionLikeTotal = actionLikeTotal
        this.actionCoinTotal = actionCoinTotal
        this.actionFavTotal = actionFavTotal
        this.actionReplyTotal = actionReplyTotal
        this.actionShareTotal = actionShareTotal
        this.showCommentsAction = showCommentsAction

        this.partsHeaderText = partsHeaderText
        this.partsCards = partsCards
        this.partsSelectedKey = partsSelectedKey
        this.partsOrderReversed = partsOrderReversed
        this.partsAutoScrollToSelected = partsAutoScrollToSelected
        this.partsScrollToStart = partsScrollToStart

        this.seasonHeaderText = seasonHeaderText
        this.seasonCards = seasonCards
        this.seasonSelectedKey = seasonSelectedKey
        this.seasonOrderReversed = seasonOrderReversed
        this.seasonAutoScrollToSelected = seasonAutoScrollToSelected
        this.seasonScrollToStart = seasonScrollToStart

        this.recommendHeaderText = recommendHeaderText
        this.ratingScore = ratingScore
        notifyItemChanged(0)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Vh {
        val binding =
            ItemVideoDetailHeaderBinding.inflate(
                LayoutInflater.from(parent.context).cloneInUserScale(parent.context),
                parent,
                false,
            )
        createdDanmakuViews.add(binding.inlineDanmakuView)
        return Vh(
            binding = binding,
            onPlayClick = onPlayClick,
            onUpClick = onUpClick,
            onTabClick = onTabClick,
            onTagClick = onTagClick,
            onLikeClick = onLikeClick,
            onLikeLongPress = onLikeLongPress,
            onCoinClick = onCoinClick,
            onFavClick = onFavClick,
            onCommentsClick = onCommentsClick,
            onSecondaryClick = onSecondaryClick,
            onShareClick = onShareClick,
            onDownloadClick = onDownloadClick,
            onSendDanmakuClick = onSendDanmakuClick,
            onUpCardFocused = onUpCardFocused,
            onPrimaryActionFocused = onPrimaryActionFocused,
            onSecondaryActionFocused = onSecondaryActionFocused,
            onPartsOrderClick = onPartsOrderClick,
            onSeasonOrderClick = onSeasonOrderClick,
            onPartCardClick = onPartCardClick,
            onSeasonCardClick = onSeasonCardClick,
            onMetaClick = onMetaClick,
            onDescExpandClick = {
                if (descExpanded) {
                    false
                } else {
                    descExpanded = true
                    true
                }
            },
        )
    }

    override fun onBindViewHolder(holder: Vh, position: Int) {
        holder.applyCoverHeight(forcedCoverHeightPx)
        val coverHandler = onCoverLongClick
        holder.binding.ivCover.setOnLongClickListener {
            if (coverHandler == null) {
                false
            } else {
                coverHandler()
                true
            }
        }
        holder.bind(
            ratingScore = ratingScore,
            title = title,
            metaText = metaText,
            desc = desc,
            descExpanded = descExpanded,
            coverUrl = coverUrl,
            accessBadgeText = accessBadgeText,
            usePosterCover = usePosterCover,
            upName = upName,
            upAvatar = upAvatar,
            upOfficial = upOfficial,
            aiSummary = aiSummary,
            tabName = tabName,
            tags = tags,
            primaryButtonText = primaryButtonText,
            secondaryButtonText = secondaryButtonText,
            showActions = showActions,
            actionLiked = actionLiked,
            actionCoinCount = actionCoinCount,
            actionFavored = actionFavored,
            actionLikeTotal = actionLikeTotal,
            actionCoinTotal = actionCoinTotal,
            actionFavTotal = actionFavTotal,
            actionReplyTotal = actionReplyTotal,
            actionShareTotal = actionShareTotal,
            showCommentsAction = showCommentsAction,
            partsHeaderText = partsHeaderText,
            partsCards = partsCards,
            partsSelectedKey = partsSelectedKey,
            partsOrderReversed = partsOrderReversed,
            partsAutoScrollToSelected = partsAutoScrollToSelected,
            partsScrollToStart = partsScrollToStart,
            seasonHeaderText = seasonHeaderText,
            seasonCards = seasonCards,
            seasonSelectedKey = seasonSelectedKey,
            seasonOrderReversed = seasonOrderReversed,
            seasonAutoScrollToSelected = seasonAutoScrollToSelected,
            seasonScrollToStart = seasonScrollToStart,
            recommendHeaderText = recommendHeaderText,
        )
    }

    /** 详情页销毁时调用：释放内嵌弹幕的渲染线程、引擎与位图缓存。 */
    fun releaseDanmaku() {
        createdDanmakuViews.forEach { it.release() }
        createdDanmakuViews.clear()
    }

    override fun onViewAttachedToWindow(holder: Vh) {
        super.onViewAttachedToWindow(holder)
        holderRef = WeakReference(holder)
    }

    override fun onViewDetachedFromWindow(holder: Vh) {
        val current = holderRef?.get()
        if (current === holder) holderRef = null
        holder.cancelTransientUi()
        super.onViewDetachedFromWindow(holder)
    }

    class Vh(
        val binding: ItemVideoDetailHeaderBinding,
        private val onPlayClick: () -> Unit,
        private val onUpClick: () -> Unit,
        private val onTabClick: (tabName: String) -> Unit,
        private val onTagClick: (tag: VideoTag) -> Unit,
        private val onLikeClick: () -> Unit,
        private val onLikeLongPress: () -> Unit,
        private val onCoinClick: () -> Unit,
        private val onFavClick: () -> Unit,
        private val onCommentsClick: (() -> Unit)?,
        private val onSecondaryClick: () -> Unit,
        private val onShareClick: (() -> Unit)?,
        private val onDownloadClick: (() -> Unit)?,
        private val onSendDanmakuClick: (() -> Unit)?,
        private val onUpCardFocused: (() -> Unit)?,
        private val onPrimaryActionFocused: (() -> Unit)?,
        private val onSecondaryActionFocused: (() -> Unit)?,
        private val onPartsOrderClick: () -> Unit,
        private val onSeasonOrderClick: () -> Unit,
        private val onPartCardClick: (card: VideoCard, index: Int) -> Unit,
        private val onSeasonCardClick: (card: VideoCard, index: Int) -> Unit,
        private val onDescExpandClick: () -> Boolean,
        private val onMetaClick: (() -> Unit)?,
    ) : RecyclerView.ViewHolder(binding.root) {
        private var partsSelectedKey: String? = null
        private var seasonSelectedKey: String? = null
        private var lastTagsKey: String? = null
        private var lastDescLayoutKey: String? = null

        private val partsAdapter =
            VideoCardAdapter(
                onClick = { card, index -> onPartCardClick(card, index) },
                onLongClick = null,
                fixedItemWidthDimenRes = blbl.cat3399.R.dimen.video_detail_section_card_width,
                fixedItemMarginDimenRes = null,
                stableIdKey = ::cardStableKey,
                isSelected = { card, _ -> cardStableKey(card) == partsSelectedKey },
            )

        private val seasonAdapter =
            VideoCardAdapter(
                onClick = { card, index -> onSeasonCardClick(card, index) },
                onLongClick = null,
                fixedItemWidthDimenRes = blbl.cat3399.R.dimen.video_detail_section_card_width,
                fixedItemMarginDimenRes = null,
                stableIdKey = ::cardStableKey,
                isSelected = { card, _ -> cardStableKey(card) == seasonSelectedKey },
            )

        private var lastPartsAutoScrollKey: String? = null
        private var lastSeasonAutoScrollKey: String? = null
        private val likeHoldController =
            HoldToTriggerController(
                view = binding.btnLike,
                progressHost = binding.btnLike,
                durationMs = 2_000L,
                onLongTrigger = onLikeLongPress,
            )

        init {
            binding.btnPlay.isFocusableInTouchMode = true
            binding.btnPlay.setOnClickListener { onPlayClick() }
            binding.btnShare.setOnClickListener { onShareClick?.invoke() }
            binding.btnDownload.visibility = if (onDownloadClick == null) View.GONE else View.VISIBLE
            binding.btnDownload.setOnClickListener { onDownloadClick?.invoke() }
            binding.btnSendDanmaku.visibility = if (onSendDanmakuClick == null) View.GONE else View.VISIBLE
            binding.btnSendDanmaku.setOnClickListener { onSendDanmakuClick?.invoke() }
            binding.btnCoverPlay.setOnClickListener { onPlayClick() }
            binding.cardUp.setOnClickListener { onUpClick() }
            binding.cardTab.setOnClickListener {
                val tab = (binding.cardTab.tag as? String)?.trim().orEmpty()
                if (tab.isNotBlank()) onTabClick(tab)
            }
            binding.layoutDesc.setOnClickListener {
                if (onDescExpandClick()) {
                    applyDescExpanded(expanded = true)
                    binding.layoutDesc.requestFocus()
                    binding.root.requestLayout()
                }
            }

            binding.cardUp.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) onUpCardFocused?.invoke()
            }
            binding.btnPlay.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) onPrimaryActionFocused?.invoke()
            }
            binding.btnSecondary.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) onSecondaryActionFocused?.invoke()
            }

            likeHoldController.install()
            binding.btnLike.setOnClickListener { onLikeClick() }
            binding.btnCoin.setOnClickListener { onCoinClick() }
            binding.btnFav.setOnClickListener { onFavClick() }
            binding.btnComments.setOnClickListener { onCommentsClick?.invoke() }
            binding.btnSecondary.setOnClickListener { onSecondaryClick() }

            binding.btnPartsOrder.setOnClickListener { onPartsOrderClick() }
            binding.btnSeasonOrder.setOnClickListener { onSeasonOrderClick() }

            binding.recyclerParts.layoutManager =
                LinearLayoutManager(binding.root.context, LinearLayoutManager.HORIZONTAL, false)
            binding.recyclerParts.itemAnimator = null
            binding.recyclerParts.adapter = partsAdapter

            binding.recyclerSeason.layoutManager =
                LinearLayoutManager(binding.root.context, LinearLayoutManager.HORIZONTAL, false)
            binding.recyclerSeason.itemAnimator = null
            binding.recyclerSeason.adapter = seasonAdapter
        }

        fun applyCoverHeight(heightPx: Int) {
            if (heightPx <= 0) return
            val params = binding.clCoverContainer.layoutParams
            if (params.height == heightPx) return
            params.height = heightPx
            binding.clCoverContainer.layoutParams = params
        }

        fun bind(
            title: String?,
            metaText: String?,
            desc: String?,
            descExpanded: Boolean,
            coverUrl: String?,
            accessBadgeText: String?,
            usePosterCover: Boolean,
            upName: String?,
            upAvatar: String?,
            upOfficial: String? = null,
            aiSummary: String? = null,
            tabName: String?,
            tags: List<VideoTag>,
            primaryButtonText: String?,
            secondaryButtonText: String?,
            showActions: Boolean,
            actionLiked: Boolean,
            actionCoinCount: Int,
            actionFavored: Boolean,
            actionLikeTotal: Long?,
            actionCoinTotal: Long?,
            actionFavTotal: Long?,
            actionReplyTotal: Long?,
            actionShareTotal: Long?,
            showCommentsAction: Boolean,
            partsHeaderText: String?,
            partsCards: List<VideoCard>,
            partsSelectedKey: String?,
            partsOrderReversed: Boolean,
            partsAutoScrollToSelected: Boolean,
            partsScrollToStart: Boolean,
            seasonHeaderText: String?,
            seasonCards: List<VideoCard>,
            seasonSelectedKey: String?,
            seasonOrderReversed: Boolean,
            seasonAutoScrollToSelected: Boolean,
            seasonScrollToStart: Boolean,
            recommendHeaderText: String?,
            ratingScore: Double? = null,
        ) {
            binding.tvTitle.text = title?.trim().takeIf { !it.isNullOrBlank() } ?: "-"

            // 番剧评分：分数在上、五星在下，靠右显示
            val safeRating = ratingScore?.takeIf { it.isFinite() && it > 0.0 }
            binding.llRating.isVisible = safeRating != null
            if (safeRating != null) {
                binding.tvRatingScore.text = String.format(java.util.Locale.US, "%.1f", safeRating)
                val filled = kotlin.math.round(safeRating / 2.0).toInt().coerceIn(0, 5)
                val stars =
                    listOf(
                        binding.ivStar1,
                        binding.ivStar2,
                        binding.ivStar3,
                        binding.ivStar4,
                        binding.ivStar5,
                    )
                stars.forEachIndexed { index, star ->
                    star.setImageResource(
                        if (index < filled) {
                            blbl.cat3399.R.drawable.ic_star_filled
                        } else {
                            blbl.cat3399.R.drawable.ic_star_empty
                        },
                    )
                }
            }

            val safeMeta = metaText?.trim().takeIf { !it.isNullOrBlank() }
            binding.tvMeta.isVisible = safeMeta != null
            binding.tvMeta.text = safeMeta.orEmpty()
            binding.tvMeta.isClickable = onMetaClick != null
            binding.tvMeta.isFocusable = onMetaClick != null
            binding.tvMeta.setOnClickListener { onMetaClick?.invoke() }

            applyCoverContainerRatio(usePosterCover)

            val safeCover = coverUrl?.trim().takeIf { !it.isNullOrBlank() }
            binding.ivCoverPoster.isVisible = false
            binding.ivCover.alpha = 1f
            if (safeCover != null) {
                val loadUrl =
                    if (usePosterCover) {
                        ImageUrl.poster(safeCover)
                    } else {
                        ImageUrl.cover(safeCover)
                    }
                if (usePosterCover) {
                    // 番剧：容器铺满，海报居中，同图横版变体铺底压暗填掉两侧。
                    // ivCover 铺满容器且带黑底，必须隐藏，否则会盖住铺底层。
                    binding.ivCover.isVisible = false
                    binding.ivCover.setImageDrawable(null)
                    binding.ivCoverPoster.isVisible = true
                    binding.ivCoverBackdrop.isVisible = true
                    ImageLoader.loadInto(binding.ivCoverPoster, loadUrl)
                    ImageLoader.loadInto(binding.ivCoverBackdrop, ImageUrl.cover(safeCover))
                } else {
                    binding.ivCover.isVisible = true
                    ImageLoader.loadInto(binding.ivCover, loadUrl)
                    binding.ivCoverPoster.setImageDrawable(null)
                    binding.ivCoverBackdrop.isVisible = false
                }
            } else {
                binding.ivCover.setImageDrawable(null)
                binding.ivCoverPoster.setImageDrawable(null)
                binding.ivCoverBackdrop.setImageDrawable(null)
                binding.ivCoverBackdrop.isVisible = false
            }

            val safeAccessBadgeText = accessBadgeText?.trim().takeIf { !it.isNullOrBlank() }
            binding.tvAccessBadgeText.isVisible = safeAccessBadgeText != null
            binding.tvAccessBadgeText.text = safeAccessBadgeText.orEmpty()

            val safeUpName = upName?.trim().takeIf { !it.isNullOrBlank() }
            binding.cardUp.isVisible = safeUpName != null
            if (safeUpName != null) {
                binding.tvUpName.text = safeUpName
                val official = upOfficial?.trim()?.takeIf { it.isNotBlank() }
                binding.tvUpRole.text =
                    if (official != null) "$official · UP 主" else "UP 主 · 点击查看主页"
                ImageLoader.loadInto(binding.ivUpAvatar, ImageUrl.avatar(upAvatar))
            }

            val safeSummary = aiSummary?.trim()?.takeIf { it.isNotBlank() }
            binding.tvAiSummary.isVisible = safeSummary != null
            binding.tvAiSummary.text = safeSummary?.let { "AI 摘要：$it" }.orEmpty()

            bindDesc(desc = desc, expanded = descExpanded)

            bindTags(tags)

            val safeTab = tabName?.trim().takeIf { !it.isNullOrBlank() }
            binding.cardTab.isVisible = safeTab != null
            binding.cardTab.tag = safeTab
            binding.tvTab.text = safeTab?.let { "分区：$it" }.orEmpty()

            binding.btnPlay.text = primaryButtonText?.trim().takeIf { !it.isNullOrBlank() } ?: "播放"

            val safeSecondary = secondaryButtonText?.trim().takeIf { !it.isNullOrBlank() }
            binding.btnSecondary.isVisible = safeSecondary != null
            binding.btnSecondary.text = safeSecondary.orEmpty()

            binding.btnLike.isVisible = showActions
            binding.btnCoin.isVisible = showActions
            binding.btnFav.isVisible = showActions
            binding.btnComments.isVisible = showCommentsAction && onCommentsClick != null
            binding.btnShare.isVisible = showActions && onShareClick != null
            if (showActions) {
                val activeColor =
                    ColorStateList.valueOf(
                        MaterialColors.getColor(binding.root, blbl.cat3399.R.attr.blblAccent),
                    )
                val inactiveColor =
                    ColorStateList.valueOf(
                        MaterialColors.getColor(binding.root, blbl.cat3399.R.attr.blblOnPageBackdropSecondary),
                    )
                binding.ivLike.imageTintList = if (actionLiked) activeColor else inactiveColor
                binding.ivCoin.imageTintList = if (actionCoinCount > 0) activeColor else inactiveColor
                binding.ivFav.imageTintList = if (actionFavored) activeColor else inactiveColor
                binding.ivComments.imageTintList = inactiveColor
                binding.tvLikeLabel.setTextColor(if (actionLiked) activeColor else inactiveColor)
                binding.tvCoinLabel.setTextColor(if (actionCoinCount > 0) activeColor else inactiveColor)
                binding.tvFavLabel.setTextColor(if (actionFavored) activeColor else inactiveColor)
                binding.tvCommentsLabel.setTextColor(inactiveColor)
                binding.tvShareLabel.setTextColor(inactiveColor)
                binding.tvLikeLabel.text = actionLikeTotal?.let { Format.count(it) } ?: "点赞"
                binding.tvCoinLabel.text = actionCoinTotal?.let { Format.count(it) } ?: "投币"
                binding.tvFavLabel.text = actionFavTotal?.let { Format.count(it) } ?: "收藏"
                binding.tvCommentsLabel.text = actionReplyTotal?.let { Format.count(it) } ?: "评论"
                binding.tvShareLabel.text = actionShareTotal?.let { Format.count(it) } ?: "0"
            } else {
                likeHoldController.cancel(resetTriggered = true)
            }

            val safePartsHeader = partsHeaderText?.trim()?.takeIf { it.isNotBlank() }
            val showParts = safePartsHeader != null && partsCards.isNotEmpty()
            binding.tvPartsHeader.isVisible = showParts
            binding.btnPartsOrder.isVisible = showParts && partsCards.size > 1
            binding.recyclerParts.isVisible = showParts
            if (showParts) {
                binding.tvPartsHeader.text = safePartsHeader
                binding.tvPartsOrder.text =
                    if (partsCards.size > 1) {
                        binding.root.context.getString(
                            if (partsOrderReversed) {
                                blbl.cat3399.R.string.my_episode_order_desc
                            } else {
                                blbl.cat3399.R.string.my_episode_order_asc
                            },
                        )
                    } else {
                        ""
                    }
                this.partsSelectedKey = partsSelectedKey
                partsAdapter.submit(partsCards)
                when {
                    partsScrollToStart -> {
                        lastPartsAutoScrollKey = null
                        scrollPartsToStart()
                    }
                    partsAutoScrollToSelected -> maybeAutoScrollParts(partsCards, partsSelectedKey)
                    else -> lastPartsAutoScrollKey = null
                }
            } else {
                binding.tvPartsOrder.text = ""
                this.partsSelectedKey = null
                partsAdapter.submit(emptyList())
                lastPartsAutoScrollKey = null
            }

            val safeSeasonHeader = seasonHeaderText?.trim()?.takeIf { it.isNotBlank() }
            val showSeason = safeSeasonHeader != null && seasonCards.isNotEmpty()
            binding.tvSeasonHeader.isVisible = showSeason
            binding.btnSeasonOrder.isVisible = showSeason && seasonCards.size > 1
            binding.recyclerSeason.isVisible = showSeason
            if (showSeason) {
                binding.tvSeasonHeader.text = safeSeasonHeader
                binding.tvSeasonOrder.text =
                    if (seasonCards.size > 1) {
                        binding.root.context.getString(
                            if (seasonOrderReversed) {
                                blbl.cat3399.R.string.my_episode_order_desc
                            } else {
                                blbl.cat3399.R.string.my_episode_order_asc
                            },
                        )
                    } else {
                        ""
                    }
                this.seasonSelectedKey = seasonSelectedKey
                seasonAdapter.submit(seasonCards)
                when {
                    seasonScrollToStart -> {
                        lastSeasonAutoScrollKey = null
                        scrollSeasonToStart()
                    }
                    seasonAutoScrollToSelected -> maybeAutoScrollSeason(seasonCards, seasonSelectedKey)
                    else -> lastSeasonAutoScrollKey = null
                }
            } else {
                binding.tvSeasonOrder.text = ""
                this.seasonSelectedKey = null
                seasonAdapter.submit(emptyList())
                lastSeasonAutoScrollKey = null
            }

            val safeRecommend = recommendHeaderText?.trim()?.takeIf { it.isNotBlank() }
            binding.tvRecommendHeader.isVisible = safeRecommend != null
            binding.tvRecommendHeader.text = safeRecommend.orEmpty()

            // Nested horizontal lists can change their measured height after adapter updates;
            // ensure the header item gets re-measured to avoid overlap with following items.
            binding.root.requestLayout()
        }

        fun cancelTransientUi() {
            likeHoldController.cancel(resetTriggered = true)
        }

        private fun bindDesc(desc: String?, expanded: Boolean) {
            val safeDesc = desc?.trim().takeIf { !it.isNullOrBlank() }
            binding.tvDesc.text = safeDesc ?: "暂无简介"
            lastDescLayoutKey = safeDesc
            applyDescFocusable(expandable = false)
            applyDescExpanded(expanded = false, expandable = false)
            if (safeDesc == null) return

            binding.layoutDesc.post {
                if (lastDescLayoutKey != safeDesc) return@post
                val expandable = descLineCount(safeDesc) > DESC_COLLAPSED_TEXT_LINES
                applyDescFocusable(expandable = expandable)
                applyDescExpanded(expanded = expanded && expandable, expandable = expandable)
            }
        }

        private fun applyDescFocusable(expandable: Boolean) {
            binding.layoutDesc.isFocusable = expandable
            binding.layoutDesc.isClickable = expandable
        }

        private fun applyDescExpanded(expanded: Boolean, expandable: Boolean = true) {
            if (expanded) {
                binding.tvDesc.maxLines = Int.MAX_VALUE
                binding.tvDescMoreIndicator.isVisible = false
            } else {
                binding.tvDesc.maxLines = DESC_COLLAPSED_TEXT_LINES
                binding.tvDescMoreIndicator.isVisible = expandable
            }
        }

        private fun descLineCount(text: CharSequence): Int {
            val textWidth =
                (binding.tvDesc.width - binding.tvDesc.compoundPaddingLeft - binding.tvDesc.compoundPaddingRight)
                    .takeIf { it > 0 }
                    ?: (binding.layoutDesc.width - binding.layoutDesc.paddingLeft - binding.layoutDesc.paddingRight)
            if (textWidth <= 0) return 0
            @Suppress("DEPRECATION")
            return StaticLayout(
                text,
                binding.tvDesc.paint,
                textWidth,
                Layout.Alignment.ALIGN_NORMAL,
                binding.tvDesc.lineSpacingMultiplier,
                binding.tvDesc.lineSpacingExtra,
                binding.tvDesc.includeFontPadding,
            ).lineCount
        }

        private fun bindTags(tags: List<VideoTag>) {
            val safeTags = tags.filter { it.tagId > 0L && it.tagName.isNotBlank() }
            binding.chipGroupTags.isVisible = safeTags.isNotEmpty()
            if (safeTags.isEmpty()) {
                binding.chipGroupTags.removeAllViews()
                lastTagsKey = null
                return
            }

            val key = safeTags.joinToString("|") { it.stableKey() }
            if (key == lastTagsKey && binding.chipGroupTags.childCount == safeTags.size) return
            lastTagsKey = key

            binding.chipGroupTags.removeAllViews()
            val inflater = LayoutInflater.from(binding.root.context)
            for (tag in safeTags) {
                val chip =
                    inflater.inflate(blbl.cat3399.R.layout.item_video_detail_tag, binding.chipGroupTags, false) as Chip
                chip.text = tag.tagName
                chip.isCheckable = false
                chip.setOnClickListener { onTagClick(tag) }
                binding.chipGroupTags.addView(chip)
            }
        }

        private fun applyCoverContainerRatio(usePosterCover: Boolean) {
            val params = binding.clCoverContainer.layoutParams as? ConstraintLayout.LayoutParams ?: return
            if (usePosterCover.not()) {
                if (params.width == ConstraintLayout.LayoutParams.MATCH_PARENT && params.dimensionRatio == null) return
                params.width = ConstraintLayout.LayoutParams.MATCH_PARENT
                params.dimensionRatio = null
                binding.clCoverContainer.layoutParams = params
                return
            }
            // 竖版海报：容器铺满整行（用于铺底背景），海报本身由 iv_cover_poster 的 9:16 约束居中。
            if (params.width == ConstraintLayout.LayoutParams.MATCH_PARENT && params.dimensionRatio == null) return
            params.dimensionRatio = null
            params.width = ConstraintLayout.LayoutParams.MATCH_PARENT
            binding.clCoverContainer.layoutParams = params
        }

        private fun maybeAutoScrollParts(partsCards: List<VideoCard>, selectedKey: String?) {
            val safeSelected = selectedKey?.trim()?.takeIf { it.isNotBlank() } ?: return
            val idx = partsCards.indexOfFirst { cardStableKey(it) == safeSelected }.takeIf { it >= 0 } ?: return

            val firstKey = partsCards.firstOrNull()?.let(::cardStableKey).orEmpty()
            val lastKey = partsCards.lastOrNull()?.let(::cardStableKey).orEmpty()
            val autoScrollKey = "$safeSelected|$idx|${partsCards.size}|$firstKey|$lastKey"
            if (autoScrollKey == lastPartsAutoScrollKey) return
            lastPartsAutoScrollKey = autoScrollKey

            binding.recyclerParts.post {
                val lm = binding.recyclerParts.layoutManager as? LinearLayoutManager ?: return@post
                lm.scrollToPositionWithOffset(idx, binding.recyclerParts.paddingLeft)
            }
        }

        private fun maybeAutoScrollSeason(seasonCards: List<VideoCard>, selectedKey: String?) {
            val safeSelected = selectedKey?.trim()?.takeIf { it.isNotBlank() } ?: return
            val idx = seasonCards.indexOfFirst { cardStableKey(it) == safeSelected }.takeIf { it >= 0 } ?: return

            val firstKey = seasonCards.firstOrNull()?.let(::cardStableKey).orEmpty()
            val lastKey = seasonCards.lastOrNull()?.let(::cardStableKey).orEmpty()
            val autoScrollKey = "$safeSelected|$idx|${seasonCards.size}|$firstKey|$lastKey"
            if (autoScrollKey == lastSeasonAutoScrollKey) return
            lastSeasonAutoScrollKey = autoScrollKey

            binding.recyclerSeason.post {
                val lm = binding.recyclerSeason.layoutManager as? LinearLayoutManager ?: return@post
                lm.scrollToPositionWithOffset(idx, binding.recyclerSeason.paddingLeft)
            }
        }

        private fun scrollPartsToStart() {
            binding.recyclerParts.post {
                val lm = binding.recyclerParts.layoutManager as? LinearLayoutManager ?: return@post
                lm.scrollToPositionWithOffset(0, binding.recyclerParts.paddingLeft)
            }
        }

        private fun scrollSeasonToStart() {
            binding.recyclerSeason.post {
                val lm = binding.recyclerSeason.layoutManager as? LinearLayoutManager ?: return@post
                lm.scrollToPositionWithOffset(0, binding.recyclerSeason.paddingLeft)
            }
        }

        private fun cardStableKey(card: VideoCard): String =
            buildString {
                append(card.bvid)
                append('|')
                append(card.cid ?: -1L)
                append('|')
                append(card.aid ?: -1L)
                append('|')
                append(card.epId ?: -1L)
                append('|')
                append(card.title)
            }
    }
}
