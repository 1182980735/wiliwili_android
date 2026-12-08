package blbl.cat3399.feature.my

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.SimpleItemAnimator
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.ui.AppToast
import blbl.cat3399.core.ui.DpadGridController
import blbl.cat3399.core.ui.FocusTreeUtils
import blbl.cat3399.core.ui.postIfAlive
import blbl.cat3399.databinding.FragmentVideoGridBinding
import blbl.cat3399.ui.RefreshKeyHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MyFavFoldersFragment : Fragment(), MyTabSwitchFocusTarget, RefreshKeyHandler {
    companion object {
        private const val ARG_MODE = "mode"

        /** 默认收藏夹（官方 attr == 1 的那个）。 */
        const val MODE_DEFAULT = 0

        /** 我创建的收藏夹（除默认外的自建收藏夹）。 */
        const val MODE_CREATED = 1

        /** 我收藏 / 订阅的收藏夹。 */
        const val MODE_SUBSCRIBED = 2

        fun newInstance(mode: Int): MyFavFoldersFragment =
            MyFavFoldersFragment().apply {
                arguments = Bundle().apply { putInt(ARG_MODE, mode) }
            }
    }

    private val mode: Int
        get() = arguments?.getInt(ARG_MODE, MODE_CREATED) ?: MODE_CREATED

    private var _binding: FragmentVideoGridBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: FavFolderAdapter
    private var initialLoadTriggered: Boolean = false
    private var requestToken: Int = 0
    private var pendingRestorePosition: Int? = null
    private var pendingFocusFirstItemFromTabSwitch: Boolean = false

    // 「我的收藏与订阅」需要翻页；其余两种模式一次性返回全部
    private var page: Int = 1
    private var hasMore: Boolean = false
    private var isLoadingMore: Boolean = false
    private var dpadGridController: DpadGridController? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentVideoGridBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (!::adapter.isInitialized) {
            adapter = FavFolderAdapter { position, folder ->
                pendingRestorePosition = position
                val nav = findMyNavigator()
                nav?.openFavFolder(folder.mediaId, folder.title)
            }
        }

        binding.recycler.adapter = adapter
        binding.recycler.setHasFixedSize(true)
        binding.recycler.addOnScrollListener(
            object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
                override fun onScrolled(rv: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) {
                    // 触摸滑动不会走 DpadGridController.canLoadMore，这里补上触底加载
                    if (dy <= 0 || !hasMore || isLoadingMore) return
                    val lm = rv.layoutManager as? androidx.recyclerview.widget.StaggeredGridLayoutManager ?: return
                    val last = lm.findLastVisibleItemPositions(null).maxOrNull() ?: return
                    if (last >= adapter.itemCount - 4) loadNextPage()
                }
            },
        )
        binding.recycler.layoutManager = StaggeredGridLayoutManager(spanCountForWidth(resources), StaggeredGridLayoutManager.VERTICAL).apply {
            gapStrategy = StaggeredGridLayoutManager.GAP_HANDLING_NONE
        }
        (binding.recycler.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        dpadGridController?.release()
        dpadGridController =
            DpadGridController(
                recyclerView = binding.recycler,
                callbacks =
                    object : DpadGridController.Callbacks {
                        override fun onTopEdge(): Boolean {
                            return focusSelectedMyTabIfAvailable()
                        }

                        override fun onLeftEdge(): Boolean {
                            return switchToPrevMyTabFromContentEdge()
                        }

                        override fun onRightEdge() {
                            switchToNextMyTabFromContentEdge()
                        }

                        override fun canLoadMore(): Boolean = hasMore && !isLoadingMore

                        override fun loadMore() {
                            loadNextPage()
                        }
                    },
                config =
                    DpadGridController.Config(
                        isEnabled = { _binding != null && isResumed },
                    ),
            ).also { it.install() }
        binding.swipeRefresh.setOnRefreshListener { reload() }
        // ViewPager2 内的子页不一定走 onResume 时机，这里主动触发一次首屏加载
        maybeTriggerInitialLoad()
    }

    override fun onResume() {
        super.onResume()
        // 同上：列数没变就不要重复赋值，否则会重置滚动位置
        val sglm = binding.recycler.layoutManager as? StaggeredGridLayoutManager
        val desiredSpan = spanCountForWidth(resources)
        if (sglm != null && sglm.spanCount != desiredSpan) {
            sglm.spanCount = desiredSpan
        }
        maybeTriggerInitialLoad()
        restoreFocusIfNeeded()
        maybeConsumePendingFocusFirstItemFromTabSwitch()
    }

    override fun handleRefreshKey(): Boolean {
        val b = _binding ?: return false
        if (!isResumed) return false
        if (b.swipeRefresh.isRefreshing) return true
        b.swipeRefresh.isRefreshing = true
        reload()
        return true
    }

    override fun requestFocusFirstItemFromTabSwitch(): Boolean {
        pendingFocusFirstItemFromTabSwitch = true
        if (!isResumed) return true
        return maybeConsumePendingFocusFirstItemFromTabSwitch()
    }

    private fun maybeConsumePendingFocusFirstItemFromTabSwitch(): Boolean {
        if (!pendingFocusFirstItemFromTabSwitch) return false
        if (!isAdded || _binding == null) return false
        if (!isResumed) return false
        if (!this::adapter.isInitialized) return false

        val focused = activity?.currentFocus
        if (focused != null && focused != binding.recycler && FocusTreeUtils.isDescendantOf(focused, binding.recycler)) {
            pendingFocusFirstItemFromTabSwitch = false
            return false
        }

        if (adapter.itemCount <= 0) {
            binding.recycler.requestFocus()
            return true
        }

        val recycler = binding.recycler
        recycler.postIfAlive(isAlive = { _binding != null }) {
            val vh = recycler.findViewHolderForAdapterPosition(0)
            if (vh != null) {
                vh.itemView.requestFocus()
                pendingFocusFirstItemFromTabSwitch = false
                return@postIfAlive
            }
            recycler.scrollToPosition(0)
            recycler.postIfAlive(isAlive = { _binding != null }) {
                recycler.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() ?: recycler.requestFocus()
                pendingFocusFirstItemFromTabSwitch = false
            }
        }
        return true
    }

    private fun maybeTriggerInitialLoad() {
        if (initialLoadTriggered) return
        if (!this::adapter.isInitialized) return
        if (adapter.itemCount != 0) {
            initialLoadTriggered = true
            return
        }
        if (binding.swipeRefresh.isRefreshing) return
        binding.swipeRefresh.isRefreshing = true
        reload()
        initialLoadTriggered = true
    }

    private fun reload() {
        val token = ++requestToken
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val nav = BiliApi.nav()
                val mid = nav.optJSONObject("data")?.optLong("mid") ?: 0L
                if (mid <= 0) error("invalid mid")
                if (mode == MODE_SUBSCRIBED) {
                    val result = BiliApi.favFoldersCollected(upMid = mid, pn = 1)
                    if (token != requestToken) return@launch
                    page = 2
                    hasMore = result.hasMore
                    adapter.submit(result.items)
                } else {
                    val folders =
                        when (mode) {
                            MODE_DEFAULT -> BiliApi.favFolders(upMid = mid).filter { it.attr == 1 }
                            else -> BiliApi.favFolders(upMid = mid).filter { it.attr != 1 }
                        }
                    if (token != requestToken) return@launch
                    hasMore = false
                    adapter.submit(folders)
                }
                _binding?.recycler?.postIfAlive(isAlive = { _binding != null }) {
                    maybeConsumePendingFocusFirstItemFromTabSwitch()
                    dpadGridController?.consumePendingFocusAfterLoadMore()
                }
                restoreFocusIfNeeded()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.e("MyFav", "load failed", t)
                context?.let { AppToast.show(it, "加载失败，可查看 Logcat(标签 BLBL)") }
            } finally {
                if (token == requestToken) _binding?.swipeRefresh?.isRefreshing = false
            }
        }
    }

    /** 订阅列表翻页：只追加，不动焦点、不重置滚动。 */
    private fun loadNextPage() {
        if (mode != MODE_SUBSCRIBED) return
        if (isLoadingMore || !hasMore) return
        val token = requestToken
        isLoadingMore = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val nav = BiliApi.nav()
                val mid = nav.optJSONObject("data")?.optLong("mid") ?: 0L
                if (mid <= 0) return@launch
                val result = BiliApi.favFoldersCollected(upMid = mid, pn = page)
                if (token != requestToken) return@launch
                adapter.append(result.items)
                page++
                hasMore = result.hasMore
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.e("MyFav", "load more failed page=$page", t)
            } finally {
                isLoadingMore = false
            }
        }
    }

    private fun restoreFocusIfNeeded() {
        val pos = pendingRestorePosition ?: return
        if (_binding == null) return
        if (pos < 0 || pos >= adapter.itemCount) return
        val recycler = binding.recycler
        recycler.postIfAlive(isAlive = { _binding != null }) {
            recycler.scrollToPosition(pos)
            recycler.postIfAlive(isAlive = { _binding != null }) {
                recycler.findViewHolderForAdapterPosition(pos)?.itemView?.requestFocus()
                pendingRestorePosition = null
            }
        }
    }

    override fun onDestroyView() {
        initialLoadTriggered = false
        dpadGridController?.release()
        dpadGridController = null
        _binding = null
        super.onDestroyView()
    }
}
