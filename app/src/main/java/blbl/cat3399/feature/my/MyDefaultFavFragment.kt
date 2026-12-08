package blbl.cat3399.feature.my

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import blbl.cat3399.R
import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.core.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 「默认收藏夹」页签：先解析默认收藏夹 id，再把它里面的视频列表呈现出来。
 *
 * 直接展示收藏夹列表是不对的——默认收藏夹只有一个，用户想看的是里面的内容。
 */
class MyDefaultFavFragment : Fragment() {
    private var _binding: android.widget.FrameLayout? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val frame = android.widget.FrameLayout(inflater.context).apply {
            id = R.id.fav_default_container
            layoutParams =
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
        }
        _binding = frame
        return frame
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (childFragmentManager.findFragmentById(R.id.fav_default_container) != null) return
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val nav = BiliApi.nav()
                val mid = nav.optJSONObject("data")?.optLong("mid") ?: 0L
                if (mid <= 0) return@launch
                val folders = BiliApi.favFolders(upMid = mid)
                // attr == 1 是官方默认收藏夹；拿不到就退回第一个
                val target = folders.firstOrNull { it.attr == 1 } ?: folders.firstOrNull()
                if (target == null || _binding == null) return@launch
                childFragmentManager.beginTransaction()
                    .replace(R.id.fav_default_container, MyFavFolderDetailFragment.newInstance(target.mediaId, target.title))
                    .commitNowAllowingStateLoss()
                // 嵌入到收藏页时不需要详情页自带的标题栏（返回箭头 + 标题 + 管理）
                childFragmentManager.findFragmentById(R.id.fav_default_container)?.view?.let { v ->
                    v.findViewById<android.view.View>(R.id.tv_title)?.isVisible = false
                    v.findViewById<android.view.View>(R.id.btn_manage)?.isVisible = false
                    v.findViewById<android.view.View>(R.id.btn_back)?.isVisible = false
                    // 内层 SwipeRefresh 与外层滚动争抢手势时会把列表顶回开头，
                    // 收藏页整体刷新由一级页负责，这里关掉内层下拉。
                    v.findViewById<androidx.swiperefreshlayout.widget.SwipeRefreshLayout>(R.id.swipe_refresh)
                        ?.apply {
                            isNestedScrollingEnabled = false
                            // 彻底关掉下拉：嵌入后与外层滚动叠加时会被误触发，
                            // 表现为「白屏 + 列表回到顶部」
                            isEnabled = false
                        }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.e("MyDefaultFav", "load default folder failed", t)
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
