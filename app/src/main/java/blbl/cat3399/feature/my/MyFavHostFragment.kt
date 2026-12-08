package blbl.cat3399.feature.my

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import blbl.cat3399.databinding.FragmentMyFavHostBinding

/**
 * 「我的收藏」二级 Tab 容器。
 *
 * 5 个页签：默认收藏夹 / 我创建的收藏夹 / 我的收藏与订阅 / 我的追番 / 我的追剧。
 * 追番与追剧原先在一级 Tab，改由这里承载。
 */
class MyFavHostFragment : Fragment() {
    private var _binding: FragmentMyFavHostBinding? = null
    private val binding get() = _binding!!

    private var mediator: TabLayoutMediator? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentMyFavHostBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.favViewPager.adapter = FavPagerAdapter(this)
        binding.favViewPager.offscreenPageLimit = 1
        mediator =
            TabLayoutMediator(binding.favTabLayout, binding.favViewPager) { tab, position ->
                tab.text = TITLES.getOrNull(position).orEmpty()
            }.also { it.attach() }
        binding.favTabLayout.addOnTabSelectedListener(
            object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab) = Unit
                override fun onTabUnselected(tab: TabLayout.Tab) = Unit
                override fun onTabReselected(tab: TabLayout.Tab) = Unit
            },
        )
    }

    override fun onDestroyView() {
        mediator?.detach()
        mediator = null
        binding.favViewPager.adapter = null
        _binding = null
        super.onDestroyView()
    }

    private class FavPagerAdapter(host: Fragment) : FragmentStateAdapter(host) {
        override fun getItemCount(): Int = TITLES.size

        override fun createFragment(position: Int): Fragment =
            when (position) {
                0 -> MyDefaultFavFragment()
                1 -> MyFavFoldersFragment.newInstance(MyFavFoldersFragment.MODE_CREATED)
                2 -> MyFavFoldersFragment.newInstance(MyFavFoldersFragment.MODE_SUBSCRIBED)
                3 -> MyBangumiFollowFragment.newInstance(type = 1)
                else -> MyBangumiFollowFragment.newInstance(type = 2)
            }
    }

    companion object {
        private val TITLES =
            listOf(
                "默认收藏夹",
                "我创建的收藏夹",
                "我的收藏与订阅",
                "我的追番",
                "我的追剧",
            )
    }
}
