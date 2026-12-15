package blbl.cat3399.feature.dynamic

import android.content.ClipData
import android.content.Context
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.graphics.Color
import android.os.Environment
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.provider.MediaStore
import android.widget.FrameLayout
import android.widget.ProgressBar
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.R
import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.core.api.LiveApi
import blbl.cat3399.feature.live.LivePlayerActivity
import blbl.cat3399.feature.live.LiveRoomAdapter
import blbl.cat3399.core.api.BiliApiException
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.model.Following
import blbl.cat3399.core.model.VideoCard
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.image.ImageUrl
import blbl.cat3399.core.ui.AppToast
import blbl.cat3399.core.ui.popup.AppPopup
import blbl.cat3399.core.ui.popup.PopupAction
import blbl.cat3399.core.ui.popup.PopupActionRole
import blbl.cat3399.core.ui.popup.PopupModalSizing
import blbl.cat3399.core.ui.DpadGridController
import blbl.cat3399.core.ui.FocusTreeUtils
import blbl.cat3399.core.ui.GridSpanPolicy
import blbl.cat3399.core.ui.UiScale
import blbl.cat3399.core.ui.enableDpadTabFocus
import blbl.cat3399.core.ui.parkFocusForDataSetReset
import blbl.cat3399.core.ui.requestFocusFirstItemOrSelfAfterRefresh
import blbl.cat3399.core.ui.uiScaler
import blbl.cat3399.core.ui.unparkFocusAfterDataSetReset
import blbl.cat3399.core.ui.postIfAlive
import blbl.cat3399.databinding.FragmentDynamicBinding
import blbl.cat3399.databinding.FragmentDynamicLoginBinding
import blbl.cat3399.feature.following.openUpDetailFromVideoCard
import blbl.cat3399.feature.login.QrLoginActivity
import blbl.cat3399.feature.player.VideoCardPlaylistPage
import blbl.cat3399.feature.video.VideoCardActionController
import blbl.cat3399.feature.video.VideoDetailActivity
import blbl.cat3399.feature.video.comment.VideoCommentImageView
import blbl.cat3399.feature.video.VideoCardAdapter
import blbl.cat3399.feature.video.VideoCardDismissBehavior
import blbl.cat3399.feature.video.VideoCardVisibilityFilter
import blbl.cat3399.feature.video.buildPagedVideoCardPlaybackHandle
import blbl.cat3399.feature.video.defaultVideoCardPlaylistItem
import blbl.cat3399.feature.video.openVideoDetailFromPlaybackHandle
import blbl.cat3399.feature.video.openVideoFromPlaybackHandle
import com.google.android.material.color.MaterialColors
import com.google.android.material.tabs.TabLayout
import blbl.cat3399.feature.video.removeVideoCardAndRestoreFocus
import blbl.cat3399.ui.BackPressHandler
import blbl.cat3399.ui.RefreshKeyHandler
import blbl.cat3399.ui.SidebarFocusHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import blbl.cat3399.core.util.runSuspendCatching

/**
 * 动态页面Fragment，展示关注UP主的最新视频动态
 *
 * 左侧显示关注列表，右侧显示选中UP主的视频动态。
 * 实现了 [RefreshKeyHandler] 接口支持刷新键处理，[BackPressHandler] 接口支持返回键处理。
 */
class DynamicFragment : Fragment(), RefreshKeyHandler, BackPressHandler {
    /** 动态流继续游标，用于分页加载 */
    private data class FeedContinuationCursor(
        /** 选中的UP主ID */
        val selectedMid: Long,
        /** 当前页码 */
        val page: Int,
        /** 偏移量 */
        val offset: String?,
    )

    private var _bindingLogin: FragmentDynamicLoginBinding? = null
    private var _binding: FragmentDynamicBinding? = null

    private lateinit var followAdapter: FollowingAdapter
    private lateinit var videoAdapter: VideoCardAdapter
    private lateinit var articleAdapter: DynamicArticleAdapter
    private lateinit var liveAdapter: LiveRoomAdapter
    private lateinit var sideLiveAdapter: LiveFollowRowAdapter
    private var livePage: Int = 1
    private var liveHasMore: Boolean = true
    private var liveLoading: Boolean = false
    private var liveRequestToken: Int = 0

    private val loggedIn: Boolean
        get() = BiliClient.cookies.hasSessData()

    private val loadedStableKeys = HashSet<String>()
    private var isLoadingMore: Boolean = false
    private var endReached: Boolean = false
    private var nextOffset: String? = null
    private var nextPage: Int = 1
    private var requestToken: Int = 0
    private var dynamicGridController: DpadGridController? = null

    private var userMid: Long = 0L
    private var followPage: Int = 1
    private var followIsLoadingMore: Boolean = false
    private var followEndReached: Boolean = false
    private var followRequestToken: Int = 0
    private var currentFollowingListOrder: String = BiliClient.prefs.followingListOrder
    private var currentRecentUpdatePriorityEnabled: Boolean = BiliClient.prefs.dynamicFollowingRecentUpdateDotEnabled
    private var recentUpdatePriorityMids: Set<Long> = emptySet()
    private var recentUpdateOrderMids: List<Long> = emptyList()
    private var hasLoadedFollowingsOnce: Boolean = false
    private var followOrderRefreshToken: Int = 0
    private val consumingRecentUpdateMids = HashSet<Long>()
    private val consumedRecentUpdateMids = HashSet<Long>()
    private val loadedFollowMids = HashSet<Long>()
    private var followingListController: DpadGridController? = null

    private var pendingFocusFirstFeedCardAfterRefresh: Boolean = false

    private var currentContentTab: Int = 0
    private var contentTabSwitchToken: Int = 0
    private var articleNextOffset: String? = null
    private var articleNextPage: Int = 1
    private var articleEndReached: Boolean = false
    private var articleIsLoading: Boolean = false
    private val articleLoadedIds = HashSet<Long>()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        if (!loggedIn) {
            _bindingLogin = FragmentDynamicLoginBinding.inflate(inflater, container, false)
            return _bindingLogin!!.root
        }
        _binding = FragmentDynamicBinding.inflate(inflater, container, false)
        return _binding!!.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (!loggedIn) {
            _bindingLogin?.btnLogin?.setOnClickListener {
                startActivity(Intent(requireContext(), QrLoginActivity::class.java))
            }
            return
        }

        val binding = _binding ?: return

        followAdapter = FollowingAdapter(::onFollowingClicked)
        binding.recyclerFollowing.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerFollowing.adapter = followAdapter
        binding.recyclerFollowing.clearOnScrollListeners()
        binding.recyclerFollowing.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    if (dy <= 0) return
                    if (followIsLoadingMore || followEndReached) return
                    val lm = recyclerView.layoutManager as? LinearLayoutManager ?: return
                    val lastVisible = lm.findLastVisibleItemPosition()
                    val totalCount = followAdapter.itemCount
                    if (totalCount <= 0) return
                    if (totalCount - lastVisible - 1 <= 6) loadMoreFollowings()
                }
            },
        )
        followingListController?.release()
        followingListController =
            DpadGridController(
                recyclerView = binding.recyclerFollowing,
                callbacks =
                    object : DpadGridController.Callbacks {
                        override fun onTopEdge(): Boolean {
                            // No header/tab in Dynamic. Keep focus inside the list.
                            return false
                        }

                        override fun onLeftEdge(): Boolean {
                            // Let MainActivity handle entering sidebar when appropriate.
                            return false
                        }

                        override fun onRightEdge() = Unit

                        override fun canLoadMore(): Boolean = !followEndReached

                        override fun loadMore() {
                            loadMoreFollowings()
                        }
                    },
                config =
                    DpadGridController.Config(
                        isEnabled = { _binding != null && isResumed },
                        consumeRightEdge = false,
                    ),
            ).also { it.install() }
        applyUiMode()
        setupContentTabs(binding)

        val actionController =
            VideoCardActionController(
                context = requireContext(),
                scope = viewLifecycleOwner.lifecycleScope,
                dismissBehavior = VideoCardDismissBehavior.LocalNotInterested,
                onOpenDetail = { _, pos -> openDetail(pos) },
                onOpenUp = { card -> openUpDetailFromVideoCard(card) },
                onCardRemoved = { stableKey ->
                    _binding?.recyclerDynamic?.removeVideoCardAndRestoreFocus(
                        adapter = videoAdapter,
                        stableKey = stableKey,
                        isAlive = { _binding != null && isResumed },
                    )
                },
            )
        videoAdapter =
            VideoCardAdapter(
                onClick = { _, pos ->
                    requireContext().openVideoFromPlaybackHandle(
                        playbackHandle = playbackHandle(),
                        position = pos,
                        openDetailBeforePlay = BiliClient.prefs.playerOpenDetailBeforePlay,
                    )
                },
                onLongClick = { card, _ ->
                    openUpDetailFromVideoCard(card)
                    true
                },
                actionDelegate = actionController,
            )
        articleAdapter =
            DynamicArticleAdapter { article ->
                // 转发类动态先开弹窗，弹窗里聚焦到视频再点才跳视频页；
                // 只有自身就是视频投稿的动态才直接进视频页。
                val bvid = article.bvid
                val isForward = article.isForward || !article.forwardBvid.isNullOrBlank()
                if (!bvid.isNullOrBlank() && !isForward) {
                    // 视频类动态直接进视频页，不再弹动态详情。
                    startActivity(
                        Intent(requireContext(), VideoDetailActivity::class.java)
                            .putExtra(VideoDetailActivity.EXTRA_BVID, bvid)
                            .putExtra(VideoDetailActivity.EXTRA_AID, article.aid ?: 0L)
                            .putExtra(VideoDetailActivity.EXTRA_TITLE, article.title)
                            .putExtra(VideoDetailActivity.EXTRA_COVER_URL, article.coverUrl.orEmpty()),
                    )
                } else {
                    showDynamicDetailPopup(requireContext(), article, lifecycleScope)
                }
            }
        liveAdapter =
            LiveRoomAdapter { _, room ->
                startActivity(
                    Intent(requireContext(), LivePlayerActivity::class.java)
                        .putExtra(LivePlayerActivity.EXTRA_ROOM_ID, room.roomId)
                        .putExtra(LivePlayerActivity.EXTRA_TITLE, room.title)
                        .putExtra(LivePlayerActivity.EXTRA_UNAME, room.uname),
                )
            }
        binding.recyclerDynamic.setHasFixedSize(true)
        // 图文卡片之间用细线分隔：同为白色背景时难以区分条目边界。
        binding.recyclerDynamic.addItemDecoration(
            object : RecyclerView.ItemDecoration() {
                private val paint =
                    android.graphics.Paint().apply {
                        isAntiAlias = true
                        color = android.graphics.Color.LTGRAY
                    }
                private val density = resources.displayMetrics.density

                // 用 onDrawOver：onDraw 的绘制会被 item 背景遮住。
                override fun onDrawOver(
                    c: android.graphics.Canvas,
                    parent: RecyclerView,
                    state: RecyclerView.State,
                ) {
                    // 视频 / 直播为卡片网格，不需要分隔线
                    if (currentContentTab == 1 || currentContentTab == 3) return
                    // blblFocusStrokeFocusOnlyColor 在部分主题下接近白色，分隔线会看不见，
                    // 改用次级文字色并压低不透明度。
                    paint.color =
                        com.google.android.material.color.MaterialColors.getColor(
                            parent,
                            R.attr.blblOnPageBackdropSecondary,
                        )
                    paint.alpha = 70
                    val thickness = (1 * density).toInt().coerceAtLeast(1)
                    val lm = parent.layoutManager as? androidx.recyclerview.widget.GridLayoutManager
                    for (i in 0 until parent.childCount) {
                        val child = parent.getChildAt(i) ?: continue
                        // 横向分隔线
                        c.drawRect(
                            child.left.toFloat() + 16 * density,
                            (child.bottom - thickness).toFloat(),
                            (child.right - 16 * density).toFloat(),
                            child.bottom.toFloat(),
                            paint,
                        )
                        // 列间竖线：最后一列不画
                        val position = parent.getChildAdapterPosition(child)
                        val isLastColumn = lm != null && position % lm.spanCount == lm.spanCount - 1
                        if (lm != null && lm.spanCount > 1 && !isLastColumn) {
                            c.drawRect(
                                (child.right - thickness).toFloat(),
                                child.top.toFloat() + 16 * density,
                                child.right.toFloat(),
                                child.bottom.toFloat() - 16 * density,
                                paint,
                            )
                        }
                    }
                }
            },
        )
        // 右侧「关注直播」栏：单列列表，与中间动态流并行展示
        binding.recyclerLiveSide.layoutManager =
            androidx.recyclerview.widget.LinearLayoutManager(requireContext())
        sideLiveAdapter =
            LiveFollowRowAdapter { room ->
                startActivity(
                    Intent(requireContext(), LivePlayerActivity::class.java)
                        .putExtra(LivePlayerActivity.EXTRA_ROOM_ID, room.roomId)
                        .putExtra(LivePlayerActivity.EXTRA_TITLE, room.title)
                        .putExtra(LivePlayerActivity.EXTRA_UNAME, room.uname),
                )
            }
        binding.recyclerLiveSide.adapter = sideLiveAdapter
        binding.recyclerLiveSide.itemAnimator = null
        binding.recyclerLiveSide.addOnScrollListener(
            object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) {
                    val lm = recyclerView.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager ?: return
                    if (lm.findLastVisibleItemPosition() >= liveAdapter.itemCount - 2) loadMoreLive()
                }
            },
        )

        binding.recyclerDynamic.layoutManager = GridLayoutManager(requireContext(), desiredSpanForTab())
        binding.recyclerDynamic.adapter = articleAdapter
        binding.recyclerDynamic.itemAnimator = null
        dynamicGridController?.release()
        dynamicGridController =
            DpadGridController(
                recyclerView = binding.recyclerDynamic,
                callbacks =
                    object : DpadGridController.Callbacks {
                        override fun onTopEdge(): Boolean {
                            return focusDynamicTab()
                        }

                        override fun onLeftEdge(): Boolean {
                            return focusSelectedFollowingIfAvailable()
                        }

                        override fun onRightEdge() = Unit

                        override fun canLoadMore(): Boolean =
                            when (currentContentTab) {
                                1 -> endReached.not()
                                3 -> liveHasMore
                                else -> articleEndReached.not()
                            }

                        override fun loadMore() {
                            when (currentContentTab) {
                                1 -> loadMoreFeed()
                                3 -> loadMoreLive()
                                else -> loadMoreArticles()
                            }
                        }
                    },
                config =
                    DpadGridController.Config(
                        isEnabled = { _binding != null && isResumed },
                        enableCenterLongPressToLongClick = true,
                    ),
            ).also { it.install() }
        binding.recyclerDynamic.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    if (dy <= 0) return
                    when (currentContentTab) {
                        1 -> if ((isLoadingMore).or(endReached)) return
                        3 -> if (liveLoading || !liveHasMore) return
                        else -> if ((articleIsLoading).or(articleEndReached)) return
                    }
                    if (binding.swipeRefresh.isRefreshing) return

                    val lm = recyclerView.layoutManager as? LinearLayoutManager ?: return
                    val lastVisible = lm.findLastVisibleItemPosition()
                    val total =
                        when (currentContentTab) {
                            1 -> videoAdapter.itemCount
                            else -> articleAdapter.itemCount
                        }
                    if (total <= 0) return

                    if (total - lastVisible - 1 <= 8) {
                        when (currentContentTab) {
                            1 -> loadMoreFeed()
                            else -> loadMoreArticles()
                        }
                    }
                }
            },
        )

        // 「更多 ›」跳到首页的直播栏
        binding.tvLiveMore.setOnClickListener {
            blbl.cat3399.feature.home.HomeFragment.pendingTabKey = blbl.cat3399.feature.home.HomeTabs.KEY_LIVE
            (requireActivity() as? blbl.cat3399.ui.MainActivity)
                ?.switchRoot(blbl.cat3399.ui.SidebarNavAdapter.ID_HOME, clearBackStack = false)
        }

        binding.swipeRefresh.setOnRefreshListener {
            pendingFocusFirstFeedCardAfterRefresh = true
            parkFocusForDataSetReset(followingListController, dynamicGridController)
            loadAll(resetFeed = true)
        }
        binding.swipeRefresh.isRefreshing = true
        loadAll(resetFeed = true)
        // 右侧直播栏独立加载，不随中间 Tab 切换
        resetAndLoadLive()
    }

    private var baseFollowings: List<Following> = emptyList()
    private var followItems: List<FollowingAdapter.FollowingUi> = emptyList()
    private var selectedMid: Long = FollowingAdapter.MID_ALL

    private fun onFollowingClicked(following: FollowingAdapter.FollowingUi) {
        selectedMid = following.mid
        followAdapter.submit(followItems, selected = selectedMid)
        resetAndLoadFeed()
        maybeConsumeRecentUpdate(following)
    }

    private fun renderFollowings() {
        followItems = buildFollowingUiList()
        if (selectedMid != FollowingAdapter.MID_ALL && followItems.none { it.mid == selectedMid }) {
            selectedMid = FollowingAdapter.MID_ALL
        }
        followAdapter.submit(followItems, selected = selectedMid)
    }

    private fun buildFollowingUiList(): List<FollowingAdapter.FollowingUi> {
        val items = ArrayList<FollowingAdapter.FollowingUi>(baseFollowings.size + 1)
        items += FollowingAdapter.FollowingUi(FollowingAdapter.MID_ALL, "全部动态", null, isAll = true)
        val orderedFollowings = orderedFollowings()
        for (following in orderedFollowings) {
            val mid = following.mid
            val hasRecentUpdate = recentUpdatePriorityMids.contains(mid)
            items +=
                FollowingAdapter.FollowingUi(
                    mid = mid,
                    name = following.name,
                    avatarUrl = following.avatarUrl,
                    showRecentUpdateDot =
                        currentRecentUpdatePriorityEnabled &&
                            hasRecentUpdate &&
                            !consumedRecentUpdateMids.contains(mid),
                )
        }
        return items
    }

    private fun orderedFollowings(): List<Following> {
        if (baseFollowings.isEmpty()) return baseFollowings
        if (recentUpdateOrderMids.isEmpty()) return baseFollowings
        val orderIndex = recentUpdateOrderMids.withIndex().associate { it.value to it.index }
        val updated = baseFollowings.filter { orderIndex.containsKey(it.mid) }.sortedBy { orderIndex[it.mid] ?: Int.MAX_VALUE }
        val normal = baseFollowings.filter { orderIndex.containsKey(it.mid).not() }
        return updated + normal
    }

    private fun refreshFollowingOrder() {
        if (loggedIn.not()) return
        if (userMid <= 0L) return
        if (baseFollowings.isEmpty()) return
        if (_binding == null) return
        val token = ++followOrderRefreshToken
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val mids = BiliApi.dynamicRecentUpdateUpMids()
                if (token != followOrderRefreshToken) return@launch
                if (_binding == null) return@launch
                recentUpdateOrderMids = mids
                recentUpdatePriorityMids = mids.toSet()
                renderFollowings()
                AppLog.d("Dynamic", "following order refreshed updated=" + mids.size)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.w("Dynamic", "refresh following order failed", t)
            }
        }
    }

    private fun maybeConsumeRecentUpdate(following: FollowingAdapter.FollowingUi) {
        if (!currentRecentUpdatePriorityEnabled) return
        if (following.isAll || !following.showRecentUpdateDot) return
        val mid = following.mid.takeIf { it > 0L } ?: return
        if (!consumingRecentUpdateMids.add(mid)) return
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                BiliApi.consumeDynamicRecentUpdate(hostMid = mid)
                if (_binding == null) return@launch
                consumedRecentUpdateMids.add(mid)
                renderFollowings()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.w("Dynamic", "consume recent update failed mid=$mid", t)
            } finally {
                consumingRecentUpdateMids.remove(mid)
            }
        }
    }

    private fun loadAll(resetFeed: Boolean) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val nav = BiliApi.nav()
                val data = nav.optJSONObject("data")
                val mid = data?.optLong("mid") ?: 0L
                val isLogin = data?.optBoolean("isLogin") ?: false
                AppLog.i("Dynamic", "nav isLogin=$isLogin mid=$mid")
                if (!isLogin || mid <= 0) {
                    _binding?.swipeRefresh?.isRefreshing = false
                    context?.let { AppToast.show(it, "登录态失效，请重新登录") }
                    return@launch
                }

                userMid = mid
                resetAndLoadFollowings()
                when {
                    currentContentTab == 3 -> resetAndLoadLive()
                    resetFeed -> resetAndLoadFeed()
                    else -> loadMoreFeed()
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.e("Dynamic", "load failed", t)
                _binding?.swipeRefresh?.isRefreshing = false
                context?.let { AppToast.show(it, "加载失败，可查看 Logcat(标签 BLBL)") }
            } finally {
                if (!resetFeed) _binding?.swipeRefresh?.isRefreshing = false
            }
        }
    }

    private suspend fun resetAndLoadFollowings() {
        if (_binding == null) return
        if (!this::followAdapter.isInitialized) return
        if (userMid <= 0) return

        loadedFollowMids.clear()
        currentFollowingListOrder = BiliClient.prefs.followingListOrder
        currentRecentUpdatePriorityEnabled = BiliClient.prefs.dynamicFollowingRecentUpdateDotEnabled
        recentUpdatePriorityMids = emptySet()
        recentUpdateOrderMids = emptyList()
        consumedRecentUpdateMids.clear()
        hasLoadedFollowingsOnce = false
        followPage = 1
        followEndReached = false
        followIsLoadingMore = false
        followingListController?.clearPendingFocusAfterLoadMore()
        val token = ++followRequestToken
        if (selectedMid == 0L) selectedMid = FollowingAdapter.MID_ALL
        baseFollowings = emptyList()
        renderFollowings()

        followIsLoadingMore = true
        try {
            val res =
                coroutineScope {
                    val recentUpdateDeferred =
                        async {
                            runSuspendCatching { BiliApi.dynamicRecentUpdateUpMids() }
                                .onFailure { AppLog.w("Dynamic", "load recent update up list failed", it) }
                                .getOrElse { emptyList() }
                        }
                    val followingPage =
                        BiliApi.followingsPage(vmid = userMid, pn = followPage, ps = 50, order = currentFollowingListOrder)
                    val recentMids = recentUpdateDeferred.await()
                    recentUpdateOrderMids = recentMids
                    recentUpdatePriorityMids = recentMids.toSet()
                    followingPage
                }
            if (token != followRequestToken) return

            val filtered = res.items.filter { loadedFollowMids.add(it.mid) }
            if (filtered.isEmpty()) {
                followEndReached = true
                context?.let { AppToast.show(it, "暂无关注") }
                return
            }

            baseFollowings = filtered
            hasLoadedFollowingsOnce = true
            renderFollowings()
            followPage += 1
            followEndReached = !res.hasMore
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            AppLog.e("Dynamic", "load followings failed page=$followPage", t)
            context?.let { AppToast.show(it, "关注列表加载失败，可查看 Logcat(标签 BLBL)") }
        } finally {
            if (token == followRequestToken) {
                followIsLoadingMore = false
            }
        }
    }

    private fun loadMoreFollowings() {
        if (followIsLoadingMore || followEndReached) return
        if (userMid <= 0) return
        val token = followRequestToken
        val targetPage = followPage.coerceAtLeast(1)
        followIsLoadingMore = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = BiliApi.followingsPage(vmid = userMid, pn = targetPage, ps = 50, order = currentFollowingListOrder)
                if (token != followRequestToken) return@launch

                val filtered = res.items.filter { loadedFollowMids.add(it.mid) }
                if (filtered.isNotEmpty()) {
                    baseFollowings = baseFollowings + filtered
                    renderFollowings()
                }
                followPage = targetPage + 1
                followEndReached = !res.hasMore
                _binding?.let { b ->
                    b.recyclerFollowing.postIfAlive(isAlive = { _binding === b && isResumed }) {
                        followingListController?.consumePendingFocusAfterLoadMore()
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.e("Dynamic", "load followings failed page=$targetPage", t)
            } finally {
                if (token == followRequestToken) followIsLoadingMore = false
            }
        }
    }

    private fun resetAndLoadFeed() {
        dynamicGridController?.clearPendingFocusAfterLoadMore()
        loadedStableKeys.clear()
        nextOffset = null
        nextPage = 1
        endReached = false
        isLoadingMore = false
        articleLoadedIds.clear()
        articleNextOffset = null
        articleNextPage = 1
        articleEndReached = false
        articleIsLoading = false
        requestToken++
        if (this::videoAdapter.isInitialized) videoAdapter.submit(emptyList())
        if (this::articleAdapter.isInitialized) articleAdapter.submit(emptyList())
        _binding?.swipeRefresh?.isRefreshing = true
        if (currentContentTab == 1) loadMoreFeed() else loadMoreArticles()
    }

    /** 直播 Tab：关注的主播当前正在直播的直播间。 */
    private fun resetAndLoadLive() {
        livePage = 1
        liveHasMore = true
        liveLoading = false
        liveRequestToken++
        if (this::sideLiveAdapter.isInitialized) sideLiveAdapter.submit(emptyList())
        _binding?.swipeRefresh?.isRefreshing = true
        loadMoreLive()
    }

    private fun loadMoreLive() {
        if (liveLoading || !liveHasMore) return
        if (!BiliClient.cookies.hasSessData()) {
            liveHasMore = false
            _binding?.swipeRefresh?.isRefreshing = false
            context?.let { AppToast.show(it, "登录后可查看关注的主播直播") }
            return
        }
        val token = liveRequestToken
        liveLoading = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = LiveApi.liveFollowing(page = livePage, pageSize = 10)
                if (token != liveRequestToken) return@launch
                // 该接口会返回关注的全部直播 UP（含未开播），这里只保留正在直播的
                val liveOnly = result.items.filter { it.isLive }
                if (livePage == 1) sideLiveAdapter.submit(liveOnly) else sideLiveAdapter.append(liveOnly)
                _binding?.tvLiveCount?.text = if (sideLiveAdapter.itemCount > 0) "· ${sideLiveAdapter.itemCount}" else ""
                livePage += 1
                liveHasMore = result.hasMore
                _binding?.recyclerDynamic?.post { maybeFocusFirstLiveRoom() }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.e("Dynamic", "load live failed page=$livePage", t)
            } finally {
                if (token == liveRequestToken) _binding?.swipeRefresh?.isRefreshing = false
                liveLoading = false
            }
        }
    }

    private fun maybeFocusFirstLiveRoom() {
        val b = _binding ?: return
        if (!this::sideLiveAdapter.isInitialized || sideLiveAdapter.itemCount <= 0) return
        val lm = b.recyclerLiveSide.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager ?: return
        lm.findViewByPosition(0)?.let { if (!it.hasFocus()) it.requestFocus() }
    }

    private fun resetAndLoadArticles() {
        articleLoadedIds.clear()
        articleNextOffset = null
        articleNextPage = 1
        articleEndReached = false
        articleIsLoading = false
        requestToken++
        articleAdapter.submit(emptyList())
        _binding?.swipeRefresh?.isRefreshing = true
        loadMoreArticles()
    }

    private fun loadMoreArticles() {
        if (articleIsLoading or articleEndReached) return
        if (currentContentTab != 5 && selectedMid == 0L) {
            articleEndReached = true
            _binding?.swipeRefresh?.isRefreshing = false
            return
        }
        val token = requestToken
        articleIsLoading = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val hostMid =
                    if (currentContentTab == 5) {
                        userMid
                    } else if (selectedMid == FollowingAdapter.MID_ALL) {
                        0L
                    } else {
                        selectedMid
                    }
                if (currentContentTab == 5 && hostMid <= 0L) {
                    articleEndReached = true
                    _binding?.swipeRefresh?.isRefreshing = false
                    return@launch
                }
                var offset = articleNextOffset
                var pageNumber = articleNextPage
                while (true) {
                    val page =
                        BiliApi.dynamicArticles(
                            hostMid = hostMid,
                            offset = offset,
                            page = pageNumber,
                            mode = articleFeedMode(),
                        )
                    if (token != requestToken) return@launch
                    val fresh = page.items.filter { articleLoadedIds.add(it.id) }
                    val nextOffset = page.nextOffset
                    articleNextOffset = nextOffset
                    articleNextPage = pageNumber + 1
                    articleEndReached = nextOffset == null
                    if (fresh.isNotEmpty() || articleEndReached || nextOffset == offset || page.items.isEmpty()) {
                        articleAdapter.append(fresh)
                        break
                    }
                    offset = nextOffset
                    pageNumber += 1
                }
                _binding?.let { b ->
                    b.recyclerDynamic.postIfAlive(isAlive = { _binding === b && isResumed }) {
                        dynamicGridController?.consumePendingFocusAfterLoadMore()
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.e("Dynamic", "load articles failed mid=$selectedMid", t)
                context?.let { AppToast.show(it, "专栏加载失败，可查看 Logcat(标签 BLBL)") }
            } finally {
                if (token == requestToken) _binding?.swipeRefresh?.isRefreshing = false
                articleIsLoading = false
            }
        }
    }
    private fun loadMoreFeed() {
        if (currentContentTab != 1) {
            loadMoreArticles()
            return
        }
        if (isLoadingMore || endReached) return
        if (selectedMid == 0L) {
            endReached = true
            _binding?.swipeRefresh?.isRefreshing = false
            return
        }
        val token = requestToken
        isLoadingMore = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                if (selectedMid == FollowingAdapter.MID_ALL) {
                    var currentOffset = nextOffset
                    while (true) {
                        val page = BiliApi.dynamicAllVideo(offset = currentOffset)
                        if (token != requestToken) return@launch
                        val visibleItems = VideoCardVisibilityFilter.filterVisibleFresh(page.items, loadedStableKeys)
                        nextOffset = page.nextOffset
                        endReached = nextOffset == null
                        if (visibleItems.isNotEmpty() || endReached || nextOffset == currentOffset || page.items.isEmpty()) {
                            visibleItems.forEach { loadedStableKeys.add(it.stableKey()) }
                            videoAdapter.append(visibleItems)
                            break
                        }
                        currentOffset = nextOffset
                    }
                } else {
                    var targetPage = nextPage.coerceAtLeast(1)
                    while (true) {
                        val page =
                            BiliApi.spaceArcSearchPage(
                                mid = selectedMid,
                                pn = targetPage,
                                ps = 30,
                            )
                        if (token != requestToken) return@launch

                        val visibleItems = VideoCardVisibilityFilter.filterVisibleFresh(page.items, loadedStableKeys)
                        nextPage = targetPage + 1
                        endReached = !page.hasMore
                        if (visibleItems.isNotEmpty() || endReached || page.items.isEmpty()) {
                            visibleItems.forEach { loadedStableKeys.add(it.stableKey()) }
                            videoAdapter.append(visibleItems)
                            break
                        }
                        targetPage = nextPage
                    }
                }
                _binding?.let { b ->
                    b.recyclerDynamic.postIfAlive(isAlive = { _binding === b && isResumed }) {
                        if (pendingFocusFirstFeedCardAfterRefresh) {
                            pendingFocusFirstFeedCardAfterRefresh = false
                            val recycler = b.recyclerDynamic
                            val isUiAlive = { _binding === b && isResumed }
                            recycler.requestFocusFirstItemOrSelfAfterRefresh(
                                itemCount = videoAdapter.itemCount,
                                smoothScroll = false,
                                isAlive = isUiAlive,
                                onDone = { unparkFocusAfterDataSetReset(followingListController, dynamicGridController) },
                            )
                            return@postIfAlive
                        }
                        dynamicGridController?.consumePendingFocusAfterLoadMore()
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.e("Dynamic", "load feed failed mid=$selectedMid", t)
                context?.let { AppToast.show(it, "加载失败，可查看 Logcat(标签 BLBL)") }
            } finally {
                if (token == requestToken) _binding?.swipeRefresh?.isRefreshing = false
                isLoadingMore = false
            }
        }
    }

    private fun showPublishDynamicDialog() {
        if (!BiliClient.cookies.hasSessData()) {
            AppToast.show(requireContext(), "请先登录后再发布动态")
            return
        }
        AppPopup.input(
            context = requireContext(),
            title = "发布动态",
            initial = "",
            hint = "说点什么…",
            minLines = 3,
            positiveText = "发布",
            onPositive = { text ->
                val body = text.trim()
                if (body.isBlank()) return@input
                AppPopup.progress(
                    context = requireContext(),
                    title = "发布动态",
                    status = "正在发布…",
                    cancelable = false,
                )
                lifecycleScope.launch {
                    try {
                        BiliApi.publishTextDynamic(body)
                        AppToast.show(requireContext(), "动态已发布")
                        loadAll(resetFeed = true)
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        val msg = (t as? BiliApiException)?.apiMessage?.takeIf { it.isNotBlank() }
                            ?: t.message.orEmpty().ifBlank { "发布失败" }
                        AppToast.showLong(requireContext(), msg)
                    }
                }
            },
        )
    }

    private fun openArticlePopup(article: BiliApi.DynamicArticleCard) {
        var loadJob: Job? = null
        var detail: BiliApi.DynamicDetail? = null
        var fontScale = 1f
        var nightMode = false
        var rerender: (() -> Unit)? = null
        val height = (resources.displayMetrics.heightPixels * 0.72f).toInt().coerceAtLeast(280)
        AppPopup.custom(
            context = requireContext(),
            title = null,
            cancelable = true,
            actions = listOf(PopupAction(role = PopupActionRole.POSITIVE, text = "关闭")),
            preferredActionRole = PopupActionRole.POSITIVE,
            autoFocus = false,
            modalSizing =
                PopupModalSizing(
                    widthRatio = 0.94f,
                    maxWidthDp = 900f,
                    maxHeightRatio = 0.90f,
                ),
            onDismiss = { loadJob?.cancel() },
        ) { dialogContext ->
            val container = FrameLayout(dialogContext)
            container.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height)
            val column = LinearLayout(dialogContext).apply { orientation = LinearLayout.VERTICAL }
            val toolbar =
                LinearLayout(dialogContext).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(20), dp(8), dp(20), 0)
                }
            val content =
                LinearLayout(dialogContext).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(20), dp(16), dp(20), dp(16))
                }
            val scroll =
                ScrollView(dialogContext).apply {
                    isFillViewport = true
                    isVerticalScrollBarEnabled = true
                    overScrollMode = View.OVER_SCROLL_ALWAYS
                    addView(content)
                }
            val loading =
                ProgressBar(dialogContext).apply {
                    layoutParams = FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER)
                    isIndeterminate = true
                }
            fun actionButton(text: String, onClick: () -> Unit): TextView =
                TextView(dialogContext).apply {
                    this.text = text
                    textSize = 13f
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { onClick() }
                }
            val buttons = ArrayList<TextView>()
            buttons += actionButton("复制正文") {
                val d = detail ?: return@actionButton
                val copyText = listOfNotNull(d.title.takeIf { it.isNotBlank() }, d.text).joinToString("\n\n")
                val manager = dialogContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                manager?.setPrimaryClip(ClipData.newPlainText("wiliwili 动态", copyText))
                AppToast.show(dialogContext, "正文已复制")
            }
            buttons += actionButton("字号") {
                fontScale = when {
                    fontScale < 1.0f -> 1.0f
                    fontScale < 1.15f -> 1.15f
                    else -> 0.9f
                }
                rerender?.invoke()
                AppToast.show(dialogContext, "字号 ${(fontScale * 100).toInt()}%")
            }
            buttons += actionButton("夜间") {
                nightMode = nightMode.not()
                rerender?.invoke()
                AppToast.show(dialogContext, if (nightMode) "夜间模式已开启" else "夜间模式已关闭")
            }
            fun runDynamicAction(success: String, action: suspend () -> Unit) {
                lifecycleScope.launch {
                    try {
                        action()
                        AppToast.show(dialogContext, success)
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        val msg = (t as? blbl.cat3399.core.api.BiliApiException)?.apiMessage
                            ?.takeIf { it.isNotBlank() } ?: t.message.orEmpty().ifBlank { "操作失败" }
                        AppToast.showLong(dialogContext, msg)
                    }
                }
            }
            var liked = false
            buttons += actionButton("点赞") {
                runDynamicAction(if (liked) "已取消点赞" else "已点赞") {
                    BiliApi.dynamicLike(article.id, liked.not())
                    liked = liked.not()
                }
            }
            buttons += actionButton("评论") {
                AppPopup.input(
                    context = dialogContext,
                    title = "评论动态",
                    initial = "",
                    hint = "输入评论内容",
                    onPositive = { text ->
                        if (text.isNotBlank()) runDynamicAction("评论已发送") {
                            BiliApi.dynamicComment(article.id, text)
                        }
                    },
                )
            }
            buttons += actionButton("转发") {
                AppPopup.input(
                    context = dialogContext,
                    title = "转发动态",
                    initial = "",
                    hint = "转发理由（可留空）",
                    onPositive = { text ->
                        runDynamicAction("已转发") { BiliApi.dynamicRepost(article.id, text) }
                    },
                )
            }
            buttons += actionButton("删除") {
                runDynamicAction("动态已删除") { BiliApi.dynamicDelete(article.id) }
            }
            buttons.forEach { toolbar.addView(it) }
            column.addView(toolbar)
            column.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            container.addView(column)
            container.addView(loading)
            rerender = {
                val d = detail
                if (d != null) {
                    val primary = if (nightMode) Color.WHITE else MaterialColors.getColor(content, com.google.android.material.R.attr.colorOnSurface)
                    val secondary = if (nightMode) Color.LTGRAY else MaterialColors.getColor(content, R.attr.blblOnPageBackdropSecondary)
                    content.setBackgroundColor(if (nightMode) Color.rgb(24, 24, 24) else Color.TRANSPARENT)
                    column.setBackgroundColor(if (nightMode) Color.rgb(24, 24, 24) else Color.TRANSPARENT)
                    buttons.forEach { it.setTextColor(primary) }
                    renderDynamicDetail(
                        context = dialogContext,
                        content = content,
                        detail = d,
                        card = article,
                        fontScale = fontScale,
                        nightMode = nightMode,
                        onImageClick = { url -> showArticleImage(dialogContext, url) },
                    )
                }
            }
            loadJob =
                lifecycleScope.launch {
                    try {
                        val loaded = withContext(Dispatchers.IO) { BiliApi.dynamicDetail(article.id) }
                        if (isAdded.not()) return@launch
                        detail = loaded
                        loading.visibility = View.GONE
                        rerender?.invoke()
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        AppLog.w("Dynamic", "load detail failed id=${article.id}", t)
                        if (isAdded.not()) return@launch
                        loading.visibility = View.GONE
                        renderDynamicFallback(dialogContext, content, article, t.message)
                    }
                }
            container
        }
    }

    private fun renderDynamicDetail(
        context: android.content.Context,
        content: LinearLayout,
        detail: BiliApi.DynamicDetail,
        card: BiliApi.DynamicArticleCard,
        fontScale: Float = 1f,
        nightMode: Boolean = false,
        onImageClick: ((String) -> Unit)? = null,
    ) {
        content.removeAllViews()
        content.setBackgroundColor(if (nightMode) Color.rgb(24, 24, 24) else Color.TRANSPARENT)
        val primary = if (nightMode) Color.WHITE else MaterialColors.getColor(content, com.google.android.material.R.attr.colorOnSurface)
        val secondary = if (nightMode) Color.LTGRAY else MaterialColors.getColor(content, R.attr.blblOnPageBackdropSecondary)
        content.addView(
            TextView(context).apply {
                text = listOfNotNull(detail.authorName.takeIf { it.isNotBlank() }, detail.pubTime).joinToString(" · ")
                setTextColor(secondary)
                textSize = 13f * fontScale
            },
        )
        if (detail.title.isNotBlank() && detail.title != "动态") {
            content.addView(
                TextView(context).apply {
                    text = detail.title
                    setTextColor(primary)
                    textSize = 19f * fontScale
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setPadding(0, dp(10), 0, 0)
                },
            )
        }
        if (detail.text.isNullOrBlank().not() && detail.text != detail.title) {
            content.addView(
                TextView(context).apply {
                    text = detail.text
                    setTextColor(primary)
                    textSize = 15f * fontScale
                    setTextIsSelectable(true)
                    setPadding(0, dp(8), 0, 0)
                },
            )
        }
        detail.imageUrls.forEach { imageUrl ->
            val imageView =
                ImageView(context).apply {
                    layoutParams =
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        )
                    adjustViewBounds = true
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(0, dp(12), 0, 0)
                    isClickable = true
                    setOnClickListener { onImageClick?.invoke(imageUrl) }
                    ImageLoader.loadInto(this, ImageUrl.original(imageUrl))
                }
            content.addView(imageView)
            resizeFullImageAfterLoad(content, imageView)
        }
        val videoMeta =
            listOfNotNull(
                detail.videoDuration?.let { "时长 $it" },
                detail.videoPlay?.let { "播放 $it" },
                detail.videoDanmaku?.let { "弹幕 $it" },
            ).joinToString(" · ")
        if (videoMeta.isNotBlank()) {
            content.addView(
                TextView(context).apply {
                    text = videoMeta
                    setTextColor(secondary)
                    textSize = 12f * fontScale
                    setPadding(0, dp(8), 0, 0)
                },
            )
        }
        val stats =
            listOfNotNull(
                detail.likeCount?.let { "点赞 $it" },
                detail.commentCount?.let { "评论 $it" },
            ).joinToString(" · ")
        if (stats.isNotBlank()) {
            content.addView(
                TextView(context).apply {
                    text = stats
                    setTextColor(secondary)
                    textSize = 12f * fontScale
                    setPadding(0, dp(12), 0, 0)
                },
            )
        }
        if (detail.text.isNullOrBlank() && detail.imageUrls.isEmpty() && detail.title == "动态") {
            content.addView(
                TextView(context).apply {
                    text = card.summary ?: "该动态没有可显示的正文"
                    setTextColor(primary)
                    textSize = 15f * fontScale
                },
            )
        }
    }

    private fun showArticleImage(context: Context, url: String) {
        AppPopup.custom(
            context = context,
            title = "图片",
            cancelable = true,
            actions =
                listOf(
                    PopupAction(role = PopupActionRole.NEUTRAL, text = "保存图片") { saveArticleImage(context, url) },
                    PopupAction(role = PopupActionRole.POSITIVE, text = "关闭"),
                ),
            preferredActionRole = PopupActionRole.POSITIVE,
            autoFocus = false,
            modalSizing = PopupModalSizing(widthRatio = 0.94f, maxWidthDp = 900f, maxHeightRatio = 0.90f),
        ) { dialogContext ->
            val container = FrameLayout(dialogContext)
            container.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (resources.displayMetrics.heightPixels * 0.72f).toInt().coerceAtLeast(280),
            )
            val viewer =
                VideoCommentImageView(dialogContext).apply {
                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setBackgroundColor(Color.BLACK)
                    ImageLoader.loadInto(this, ImageUrl.original(url))
                }
            container.addView(viewer)
            container
        }
    }

    private fun saveArticleImage(context: Context, url: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { BiliClient.getBytes(ImageUrl.original(url).orEmpty()) }
                withContext(Dispatchers.IO) { saveImageBytes(context, bytes) }
                AppToast.show(context, "图片已保存到相册")
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                AppLog.w("Dynamic", "save image failed url=$url", t)
                AppToast.show(context, "图片保存失败：${t.message ?: "未知错误"}")
            }
        }
    }

    private fun saveImageBytes(context: Context, bytes: ByteArray) {
        val name = "wiliwili_${System.currentTimeMillis()}.jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values =
                ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/wiliwili")
                }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("无法创建图片文件")
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("无法写入图片文件")
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "wiliwili").apply { mkdirs() }
            FileOutputStream(File(dir, name)).use { it.write(bytes) }
        }
    }

    private fun resizeFullImageAfterLoad(content: LinearLayout, imageView: ImageView, attempt: Int = 0) {
        imageView.postDelayed(
            {
                val drawable = imageView.drawable
                if (drawable != null && drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                    val targetWidth = content.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
                    val targetHeight = (targetWidth.toLong() * drawable.intrinsicHeight / drawable.intrinsicWidth).toInt()
                    if (targetHeight > 0 && imageView.layoutParams.height != targetHeight) {
                        imageView.layoutParams =
                            imageView.layoutParams.apply {
                                height = targetHeight
                            }
                        imageView.requestLayout()
                    }
                } else if (attempt < 20) {
                    resizeFullImageAfterLoad(content, imageView, attempt + 1)
                }
            },
            250L,
        )
    }

    private fun renderDynamicFallback(
        context: android.content.Context,
        content: LinearLayout,
        card: BiliApi.DynamicArticleCard,
        message: String?,
    ) {
        content.removeAllViews()
        val primary = MaterialColors.getColor(content, com.google.android.material.R.attr.colorOnSurface)
        val secondary = MaterialColors.getColor(content, R.attr.blblOnPageBackdropSecondary)
        content.addView(
            TextView(context).apply {
                text = card.title.ifBlank { "动态" }
                setTextColor(primary)
                textSize = 19f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            },
        )
        content.addView(
            TextView(context).apply {
                text = listOfNotNull(card.authorName.takeIf { it.isNotBlank() }, card.summary).joinToString("\n\n")
                setTextColor(if (card.summary.isNullOrBlank()) secondary else primary)
                textSize = 15f
                setTextIsSelectable(true)
                setPadding(0, dp(10), 0, 0)
            },
        )
        content.addView(
            TextView(context).apply {
                text = "详情加载失败：${message ?: "未知错误"}"
                setTextColor(secondary)
                textSize = 12f
                setPadding(0, dp(12), 0, 0)
            },
        )
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    /** 各 Tab 的列数：图文动态双列、视频按宽度分列、直播固定 3 列。 */
    private fun desiredSpanForTab(): Int =
        when (currentContentTab) {
            1 -> spanCountForWidth()
            // 其他：图文卡片两列
            2 -> 2
            // 全部：官方样式为单列瀑布流
            else -> 1
        }

    private fun spanCountForWidth(): Int {
        val prefs = BiliClient.prefs
        val dm = resources.displayMetrics
        val widthDp = dm.widthPixels / dm.density
        return GridSpanPolicy.dynamicSpanCountForWidthDp(
            widthDp = widthDp,
            dynamicOverrideSpanCount = prefs.dynamicGridSpanCount,
            globalOverrideSpanCount = prefs.gridSpanCount,
        )
    }

    private fun focusSelectedFollowingIfAvailable(): Boolean {
        val b = _binding ?: return false
        val recyclerFollowing = b.recyclerFollowing
        val isUiAlive = { _binding === b && isResumed }
        recyclerFollowing.postIfAlive(isAlive = isUiAlive) {
            val recycler = recyclerFollowing
            val selectedChild =
                (0 until recycler.childCount)
                    .map { recycler.getChildAt(it) }
                    .firstOrNull { it?.isSelected == true }
            if (selectedChild != null) {
                selectedChild.requestFocus()
                return@postIfAlive
            }

            val vh = recycler.findViewHolderForAdapterPosition(0)
            if (vh != null) {
                vh.itemView.requestFocus()
                return@postIfAlive
            }

            if ((recycler.adapter?.itemCount ?: 0) <= 0) {
                recycler.requestFocus()
                return@postIfAlive
            }

            recycler.scrollToPosition(0)
            recycler.postIfAlive(isAlive = isUiAlive) {
                recycler.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() ?: recycler.requestFocus()
            }
        }
        return true
    }

    override fun onDestroyView() {
        _bindingLogin = null
        dynamicGridController?.release()
        dynamicGridController = null
        followingListController?.release()
        followingListController = null
        followRequestToken++
        followOrderRefreshToken++
        hasLoadedFollowingsOnce = false
        _binding = null
        super.onDestroyView()
    }

    override fun onResume() {
        super.onResume()
        (_binding?.recyclerDynamic?.layoutManager as? GridLayoutManager)?.let { lm ->
            val desired = desiredSpanForTab()
            if (lm.spanCount != desired) lm.spanCount = desired
        }
        if (loggedIn && hasLoadedFollowingsOnce) refreshFollowingOrder()
    }

    override fun handleBackPressed(): Boolean {
        // Dynamic page has no tabs: Back in content should go to sidebar (focus-based navigation).
        val root = _binding?.root ?: _bindingLogin?.root ?: return false
        val focused = activity?.currentFocus ?: return false
        if (!FocusTreeUtils.isDescendantOf(focused, root)) return false
        return (activity as? SidebarFocusHost)?.requestFocusSidebarSelectedNav() == true
    }

    override fun handleRefreshKey(): Boolean {
        if (!isResumed) return false
        if (!loggedIn) {
            AppToast.show(requireContext(), "请先登录")
            _bindingLogin?.btnLogin?.requestFocus()
            return true
        }

        val b = _binding ?: return false
        if (b.swipeRefresh.isRefreshing) return true
        pendingFocusFirstFeedCardAfterRefresh = true
        parkFocusForDataSetReset(followingListController, dynamicGridController)
        b.swipeRefresh.isRefreshing = true
        loadAll(resetFeed = true)
        return true
    }

    private fun setupContentTabs(binding: FragmentDynamicBinding) {
        val tabLayout = binding.dynamicTabLayout
        tabLayout.removeAllTabs()
        tabLayout.addTab(tabLayout.newTab().setText("全部"))
        tabLayout.addTab(tabLayout.newTab().setText("视频"))
        tabLayout.addTab(tabLayout.newTab().setText("其他"))
        tabLayout.addOnTabSelectedListener(
            object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab) {
                    switchContentTab(tab.position)
                }

                override fun onTabUnselected(tab: TabLayout.Tab) = Unit

                override fun onTabReselected(tab: TabLayout.Tab) {
                    tabLayout.postIfAlive(isAlive = { _binding === binding && isResumed }) {
                        pendingFocusFirstFeedCardAfterRefresh = true
                        loadAll(resetFeed = true)
                    }
                }
            },
        )
        tabLayout.postIfAlive(isAlive = { _binding === binding && isResumed }) {
            tabLayout.enableDpadTabFocus(selectOnFocus = BiliClient.prefs.tabSwitchFollowsFocus)
            val tabStrip = tabLayout.getChildAt(0) as? ViewGroup ?: return@postIfAlive
            for (i in 0 until tabStrip.childCount) {
                tabStrip.getChildAt(i).setOnKeyListener { _, keyCode, event ->
                    if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                        return@setOnKeyListener focusFirstDynamicCard()
                    }
                    false
                }
            }
        }
    }

    private fun switchContentTab(index: Int) {
        val safeIndex = index.coerceIn(0, 2)
        if (currentContentTab == safeIndex) return
        currentContentTab = safeIndex
        val b = _binding ?: return
        val token = ++contentTabSwitchToken
        // TabLayout 可能在焦点变化/RecyclerView 布局过程中触发选中。
        // 延迟一帧再替换 adapter/layoutManager，避免 ItemAnimator 回收 detached view 时崩溃。
        b.recyclerDynamic.postIfAlive(isAlive = { _binding === b && isResumed }) {
            if (token != contentTabSwitchToken) return@postIfAlive
            parkFocusForDataSetReset(followingListController, dynamicGridController)
            val desiredSpan = desiredSpanForTab()
            val lm = b.recyclerDynamic.layoutManager as? GridLayoutManager
            if (lm == null) {
                b.recyclerDynamic.layoutManager = GridLayoutManager(requireContext(), desiredSpan)
            } else if (lm.spanCount != desiredSpan) {
                lm.spanCount = desiredSpan
            }
            // 关注直播栏只在「全部」Tab 展示，其余 Tab 让中间区域占满整宽
            updateLivePanelVisibility(show = safeIndex == 0)
            when (safeIndex) {
                1 -> {
                    b.recyclerDynamic.adapter = videoAdapter
                    if (videoAdapter.itemCount <= 0) resetAndLoadFeed()
                }

                else -> {
                    b.recyclerDynamic.adapter = articleAdapter
                    resetAndLoadArticles()
                }
            }
            b.recyclerDynamic.postIfAlive(isAlive = { _binding === b && isResumed }) {
                unparkFocusAfterDataSetReset(followingListController, dynamicGridController)
                focusDynamicTab()
            }
        }
    }

    /**
     * 右侧「关注直播」栏只在「全部」Tab 显示。
     * 隐藏时把 card_feed 的 end 约束从 card_live 改回父容器，避免留出空白。
     */
    private fun updateLivePanelVisibility(show: Boolean) {
        val b = _binding ?: return
        b.cardLive.isVisible = show
        val lp = b.cardFeed.layoutParams as? androidx.constraintlayout.widget.ConstraintLayout.LayoutParams ?: return
        if (show) {
            lp.endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET
            lp.endToStart = R.id.card_live
        } else {
            lp.endToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET
            lp.endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
        }
        b.cardFeed.layoutParams = lp
    }

    private fun articleFeedMode(): BiliApi.DynamicArticleFeedMode =
        when (currentContentTab) {
            2 -> BiliApi.DynamicArticleFeedMode.NON_VIDEO
            else -> BiliApi.DynamicArticleFeedMode.ALL
        }

    private fun focusDynamicTab(): Boolean {
        val b = _binding ?: return false
        val tabLayout = b.dynamicTabLayout
        val position = tabLayout.selectedTabPosition.takeIf { it >= 0 } ?: 0
        tabLayout.postIfAlive(isAlive = { _binding === b && isResumed }) {
            val tabStrip = tabLayout.getChildAt(0) as? ViewGroup
            tabStrip?.getChildAt(position)?.requestFocus() ?: tabLayout.requestFocus()
        }
        return true
    }

    private fun focusFirstDynamicCard(): Boolean {
        val b = _binding ?: return false
        val recycler = b.recyclerDynamic
        recycler.postIfAlive(isAlive = { _binding === b && isResumed }) {
            recycler.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus()
                ?: recycler.requestFocus()
        }
        return true
    }

    private fun applyUiMode() {
        val binding = _binding ?: return
        val uiScale = UiScale.factor(requireContext())
        val scaler = requireContext().uiScaler(uiScale)
        fun scaledPx(id: Int): Int = scaler.scaledDimenPx(id)

        val width = scaledPx(R.dimen.wiliwili_dynamic_panel_width)
        val margin = scaledPx(R.dimen.wiliwili_dynamic_panel_margin)
        val padding = scaledPx(R.dimen.wiliwili_dynamic_panel_padding)
        val gridPadding = scaledPx(R.dimen.wiliwili_dynamic_grid_padding)

        val cardLp = binding.cardFollowing.layoutParams
        var changed = false
        if (cardLp.width != width.coerceAtLeast(1)) {
            cardLp.width = width.coerceAtLeast(1)
            changed = true
        }
        val mlp = cardLp as? ViewGroup.MarginLayoutParams
        if (mlp != null && (mlp.leftMargin != margin || mlp.topMargin != margin || mlp.bottomMargin != margin)) {
            mlp.setMargins(margin, margin, mlp.rightMargin, margin)
            changed = true
        }
        if (changed) binding.cardFollowing.layoutParams = cardLp

        val feedLp = binding.cardFeed.layoutParams as? ViewGroup.MarginLayoutParams
        if (feedLp != null && (feedLp.topMargin != margin || feedLp.rightMargin != margin || feedLp.bottomMargin != margin)) {
            feedLp.setMargins(feedLp.leftMargin, margin, margin, margin)
            binding.cardFeed.layoutParams = feedLp
        }

        if (binding.recyclerFollowing.paddingLeft != padding || binding.recyclerFollowing.paddingTop != padding || binding.recyclerFollowing.paddingRight != padding || binding.recyclerFollowing.paddingBottom != padding) {
            binding.recyclerFollowing.setPadding(padding, padding, padding, padding)
        }
        if (binding.recyclerDynamic.paddingLeft != gridPadding || binding.recyclerDynamic.paddingTop != gridPadding || binding.recyclerDynamic.paddingRight != gridPadding || binding.recyclerDynamic.paddingBottom != gridPadding) {
            binding.recyclerDynamic.setPadding(gridPadding, gridPadding, gridPadding, gridPadding)
        }
    }

    companion object {
        fun newInstance() = DynamicFragment()
    }

    private fun openDetail(position: Int) {
        requireContext().openVideoDetailFromPlaybackHandle(playbackHandle(), position)
    }

    private fun playbackHandle() =
        buildPagedVideoCardPlaybackHandle(
            source = "Dynamic",
            cardsProvider = videoAdapter::snapshot,
            nextCursorProvider = {
                FeedContinuationCursor(selectedMid = selectedMid, page = nextPage, offset = nextOffset)
            },
            hasMoreProvider = { selectedMid != 0L && !endReached },
        ) { cursor ->
            if (cursor.selectedMid == FollowingAdapter.MID_ALL) {
                val page = BiliApi.dynamicAllVideo(offset = cursor.offset)
                val nextOffset = page.nextOffset
                VideoCardPlaylistPage(
                    cards = page.items,
                    nextCursor =
                        FeedContinuationCursor(
                            selectedMid = cursor.selectedMid,
                            page = 1,
                            offset = nextOffset,
                        ),
                    hasMore = nextOffset != null,
                    canAdvance = nextOffset != null && nextOffset != cursor.offset && page.items.isNotEmpty(),
                )
            } else {
                val pageNum = cursor.page.coerceAtLeast(1)
                val page = BiliApi.spaceArcSearchPage(mid = cursor.selectedMid, pn = pageNum, ps = 30)
                VideoCardPlaylistPage(
                    cards = page.items,
                    nextCursor =
                        FeedContinuationCursor(
                            selectedMid = cursor.selectedMid,
                            page = pageNum + 1,
                            offset = null,
                        ),
                    hasMore = page.hasMore,
                    canAdvance = page.hasMore && page.items.isNotEmpty(),
                )
            }
        }
}
