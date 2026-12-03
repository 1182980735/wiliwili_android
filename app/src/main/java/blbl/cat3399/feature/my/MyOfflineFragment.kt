package blbl.cat3399.feature.my

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import blbl.cat3399.R
import blbl.cat3399.core.download.DownloadPlayback
import blbl.cat3399.core.download.DownloadTask
import blbl.cat3399.core.download.DownloadTaskStore
import blbl.cat3399.core.ui.AppToast
import blbl.cat3399.core.ui.popup.AppPopup
import blbl.cat3399.databinding.FragmentMyOfflineBinding
import blbl.cat3399.feature.player.DownloadRecordAdapter
import blbl.cat3399.ui.RefreshKeyHandler

/**
 * 我的 - 离线缓存
 *
 * 展示已经下载完成的视频（DownloadTask.Status.COMPLETED），
 * 点击直接播放本地文件，长按可删除该条记录。
 * 数据来自 DownloadTaskStore，与「设置 → 通用设置 → 下载记录」同源。
 */
class MyOfflineFragment : Fragment(), RefreshKeyHandler {
    private var _binding: FragmentMyOfflineBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: DownloadRecordAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentMyOfflineBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter =
            DownloadRecordAdapter(
                onClick = { task -> openTask(task) },
                onLongClick = { task -> confirmRemove(task) },
            )
        binding.recyclerOffline.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerOffline.adapter = adapter
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun handleRefreshKey(): Boolean {
        if (!isResumed) return false
        refresh()
        return true
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private fun refresh() {
        val b = _binding ?: return
        // 只展示已完成的下载；进行中 / 失败的任务在「下载记录」里管理。
        val finished =
            DownloadTaskStore
                .all()
                .filter { it.status == DownloadTask.Status.COMPLETED }
                .sortedByDescending { it.updatedAt }
        adapter.submit(finished)
        b.tvOfflineEmpty.visibility = if (finished.isEmpty()) View.VISIBLE else View.GONE
        b.recyclerOffline.visibility = if (finished.isEmpty()) View.GONE else View.VISIBLE
        if (finished.isNotEmpty()) {
            b.recyclerOffline.post { b.recyclerOffline.requestFocus() }
        }
    }

    private fun openTask(task: DownloadTask) {
        if (!DownloadPlayback.open(requireContext(), task)) {
            AppToast.show(requireContext(), getString(R.string.my_offline_file_missing))
        }
    }

    private fun confirmRemove(task: DownloadTask) {
        AppPopup.confirm(
            context = requireContext(),
            title = getString(R.string.my_offline_remove_title),
            message = task.title.ifBlank { task.bvid },
            positiveText = getString(R.string.my_offline_remove_confirm),
        ) {
            // 仅移除记录，不删除已保存到相册/文件的视频，避免误删用户文件。
            DownloadTaskStore.remove(task.id)
            refresh()
        }
    }
}
