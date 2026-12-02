package blbl.cat3399.feature.bangumi

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import blbl.cat3399.databinding.FragmentBangumiTabsBinding
import blbl.cat3399.feature.my.MyBangumiFollowFragment
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator

/**
 * 番剧 Tab 容器：热门 / 找番 / 追番 / 时间表
 *
 * - 热门：/pgc/season/rank/list 排行榜
 * - 找番：/pgc/season/index/result 条件筛选
 * - 追番：我的收藏中的「追番 - 在看」
 * - 时间表：/pgc/web/timeline 新番更新
 */
class BangumiTabFragment : Fragment() {
    private var _binding: FragmentBangumiTabsBinding? = null
    private val binding get() = _binding!!

    private var mediator: TabLayoutMediator? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentBangumiTabsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.pagerBangumi.adapter = Pager(requireActivity())
        binding.pagerBangumi.offscreenPageLimit = 1
        binding.pagerBangumi.registerOnPageChangeCallback(
            object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    // ViewPager2 内部是 RecyclerView，取当前页面根 View 请求焦点，保证遥控器可用。
                    binding.pagerBangumi.post {
                        (binding.pagerBangumi.getChildAt(0) as? androidx.recyclerview.widget.RecyclerView)
                            ?.layoutManager
                            ?.findViewByPosition(position)
                            ?.requestFocus()
                    }
                }
            },
        )
        mediator =
            TabLayoutMediator(binding.tabsBangumi, binding.pagerBangumi) { tab: TabLayout.Tab, position: Int ->
                tab.text = TITLES[position]
            }.also { it.attach() }
    }

    override fun onDestroyView() {
        mediator?.detach()
        mediator = null
        _binding = null
        super.onDestroyView()
    }

    private class Pager(
        activity: FragmentActivity,
    ) : FragmentStateAdapter(activity) {
        override fun getItemCount(): Int = TITLES.size

        override fun createFragment(position: Int): Fragment =
            when (position) {
                0 -> BangumiRankFragment()
                1 -> BangumiIndexFragment()
                2 -> MyBangumiFollowFragment.newInstance(type = 1)
                else -> BangumiTimelineFragment()
            }
    }

    companion object {
        private val TITLES = listOf("热门", "找番", "追番", "时间表")

        fun newInstance(): BangumiTabFragment = BangumiTabFragment()
    }
}
