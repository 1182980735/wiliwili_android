package blbl.cat3399.feature.dynamic

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.image.ImageUrl
import blbl.cat3399.core.model.LiveRoomCard
import blbl.cat3399.databinding.ItemLiveFollowRowBinding

/**
 * 右侧「关注直播」栏的列表适配器。
 *
 * 与 LiveRoomAdapter 的区别：这里不展示直播间封面卡片，
 * 只用「圆形头像 + 直播中角标 + UP 名称 + 直播间标题」的紧凑行样式。
 */
internal class LiveFollowRowAdapter(
    private val onClick: (room: LiveRoomCard) -> Unit,
) : RecyclerView.Adapter<LiveFollowRowAdapter.Vh>() {
    private val items = ArrayList<LiveRoomCard>()

    init {
        setHasStableIds(true)
    }

    fun submit(list: List<LiveRoomCard>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    fun append(list: List<LiveRoomCard>) {
        if (list.isEmpty()) return
        val start = items.size
        items.addAll(list)
        notifyItemRangeInserted(start, list.size)
    }

    override fun getItemCount(): Int = items.size

    override fun getItemId(position: Int): Long = items[position].roomId

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Vh =
        Vh(ItemLiveFollowRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Vh, position: Int) {
        holder.bind(items[position])
    }

    inner class Vh(private val binding: ItemLiveFollowRowBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(room: LiveRoomCard) {
            ImageLoader.loadInto(binding.ivLiveFace, ImageUrl.avatar(room.faceUrl))
            binding.tvLiveUname.text = room.uname
            binding.tvLiveTitle.text = room.title
            // 角标只在真正开播时显示，未开播的 UP 不展示「直播中」
            binding.tvLiveBadge.isVisible = room.isLive
            binding.root.setOnClickListener { onClick(room) }
        }
    }
}
