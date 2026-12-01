package blbl.cat3399.feature.settings

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.core.ui.cloneInUserScale
import blbl.cat3399.databinding.ItemDanmakuShieldHeaderBinding
import blbl.cat3399.databinding.ItemDanmakuShieldRowBinding

/** 弹幕屏蔽词管理页的分组类型。 */
internal enum class DanmakuShieldSection(
    val title: String,
    val addLabel: String?,
) {
    Keyword(title = "关键词", addLabel = "添加关键词"),
    Regex(title = "正则表达式", addLabel = "添加正则"),
    User(title = "屏蔽用户", addLabel = null),
}

internal sealed interface DanmakuShieldListItem {
    data class Header(
        val section: DanmakuShieldSection,
        val count: Int,
    ) : DanmakuShieldListItem

    data class Row(
        val section: DanmakuShieldSection,
        val value: String,
        val removable: Boolean,
    ) : DanmakuShieldListItem
}

internal class DanmakuShieldAdapter(
    private val onAdd: (DanmakuShieldSection) -> Unit,
    private val onRemove: (DanmakuShieldSection, String) -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private val items = ArrayList<DanmakuShieldListItem>()

    fun submit(next: List<DanmakuShieldListItem>) {
        items.clear()
        items.addAll(next)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun getItemViewType(position: Int): Int =
        when (items[position]) {
            is DanmakuShieldListItem.Header -> TYPE_HEADER
            is DanmakuShieldListItem.Row -> TYPE_ROW
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context).cloneInUserScale(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderVh(ItemDanmakuShieldHeaderBinding.inflate(inflater, parent, false))
            else -> RowVh(ItemDanmakuShieldRowBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items.getOrNull(position)) {
            is DanmakuShieldListItem.Header -> (holder as HeaderVh).bind(item, onAdd)
            is DanmakuShieldListItem.Row -> (holder as RowVh).bind(item, onRemove)
            null -> Unit
        }
    }

    private class HeaderVh(private val binding: ItemDanmakuShieldHeaderBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: DanmakuShieldListItem.Header, onAdd: (DanmakuShieldSection) -> Unit) {
            binding.tvSection.text = item.section.title + "（" + item.count + "）"
            val label = item.section.addLabel
            if (label == null) {
                binding.btnAdd.visibility = View.GONE
                binding.btnAdd.setOnClickListener(null)
            } else {
                binding.btnAdd.visibility = View.VISIBLE
                binding.btnAdd.text = label
                binding.btnAdd.setOnClickListener { onAdd(item.section) }
            }
        }
    }

    private class RowVh(private val binding: ItemDanmakuShieldRowBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: DanmakuShieldListItem.Row, onRemove: (DanmakuShieldSection, String) -> Unit) {
            binding.tvValue.text = item.value
            binding.btnRemove.visibility = if (item.removable) View.VISIBLE else View.GONE
            binding.btnRemove.setOnClickListener(
                if (item.removable) {
                    View.OnClickListener { onRemove(item.section, item.value) }
                } else {
                    null
                },
            )
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ROW = 1
    }
}
