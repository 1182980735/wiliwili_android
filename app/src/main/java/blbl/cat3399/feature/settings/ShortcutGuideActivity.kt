package blbl.cat3399.feature.settings

import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.prefs.PlayerCustomShortcutTrigger
import blbl.cat3399.core.ui.BaseActivity
import blbl.cat3399.core.ui.Immersive
import blbl.cat3399.core.ui.cloneInUserScale
import blbl.cat3399.databinding.ActivityShortcutGuideBinding
import blbl.cat3399.databinding.ItemShortcutGuideHeaderBinding
import blbl.cat3399.databinding.ItemShortcutGuideRowBinding
import blbl.cat3399.feature.player.PlayerCustomShortcutCatalog

/**
 * 按键说明页
 *
 * 上半部分是播放器里写死的固定按键，下半部分读取当前生效的自定义快捷键，
 * 避免用户改完绑定之后忘记自己绑过什么。
 */
class ShortcutGuideActivity : BaseActivity() {
    private lateinit var binding: ActivityShortcutGuideBinding
    private lateinit var adapter: GuideAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityShortcutGuideBinding.inflate(layoutInflater.cloneInUserScale(this))
        setContentView(binding.root)
        Immersive.apply(this, BiliClient.prefs.fullscreenEnabled)

        binding.btnBack.setOnClickListener { finish() }
        adapter = GuideAdapter()
        binding.recyclerKeys.layoutManager = LinearLayoutManager(this)
        binding.recyclerKeys.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        refresh()
        binding.recyclerKeys.post { binding.recyclerKeys.requestFocus() }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && isBackLikeKey(event.keyCode)) {
            finish()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isBackLikeKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_BACK ||
            keyCode == KeyEvent.KEYCODE_ESCAPE ||
            keyCode == KeyEvent.KEYCODE_BUTTON_B

    private fun refresh() {
        val shortcuts = BiliClient.prefs.playerCustomShortcuts
        val items = ArrayList<GuideItem>(FIXED_ROWS.size + shortcuts.size + 4)

        items.add(GuideItem.Header("播放器固定按键"))
        FIXED_ROWS.forEach { (key, action) -> items.add(GuideItem.Row(key, action)) }

        items.add(GuideItem.Header("自定义快捷键（${shortcuts.size} 项）"))
        if (shortcuts.isEmpty()) {
            items.add(
                GuideItem.Row(
                    "—",
                    "尚未配置，可在「设置 → 播放设置 → 自定义播放快捷键」中添加",
                ),
            )
        } else {
            shortcuts.forEach { shortcut ->
                val suffix = if (shortcut.trigger == PlayerCustomShortcutTrigger.LONG_PRESS) " · 长按" else " · 短按"
                items.add(
                    GuideItem.Row(
                        keyLabel(shortcut.keyCode) + suffix,
                        PlayerCustomShortcutCatalog.actionLabel(shortcut.action),
                    ),
                )
            }
        }
        adapter.submit(items)
    }

    private fun keyLabel(keyCode: Int): String =
        when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> "A"
            KeyEvent.KEYCODE_BUTTON_B -> "B"
            KeyEvent.KEYCODE_BUTTON_X -> "X"
            KeyEvent.KEYCODE_BUTTON_Y -> "Y"
            KeyEvent.KEYCODE_BUTTON_L1 -> "LB"
            KeyEvent.KEYCODE_BUTTON_R1 -> "RB"
            KeyEvent.KEYCODE_BUTTON_L2 -> "LT"
            KeyEvent.KEYCODE_BUTTON_R2 -> "RT"
            KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
            KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
            KeyEvent.KEYCODE_BUTTON_START -> "Start"
            KeyEvent.KEYCODE_BUTTON_SELECT -> "Select"
            KeyEvent.KEYCODE_DPAD_UP -> "方向上"
            KeyEvent.KEYCODE_DPAD_DOWN -> "方向下"
            KeyEvent.KEYCODE_DPAD_LEFT -> "方向左"
            KeyEvent.KEYCODE_DPAD_RIGHT -> "方向右"
            KeyEvent.KEYCODE_DPAD_CENTER -> "方向中"
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> "回车"
            KeyEvent.KEYCODE_MENU -> "菜单键"
            KeyEvent.KEYCODE_SETTINGS -> "设置键"
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "媒体键 播放/暂停"
            KeyEvent.KEYCODE_MEDIA_NEXT -> "媒体键 下一首"
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "媒体键 上一首"
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "媒体键 快进"
            KeyEvent.KEYCODE_MEDIA_REWIND -> "媒体键 快退"
            else -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
        }

    private sealed interface GuideItem {
        data class Header(val title: String) : GuideItem

        data class Row(val key: String, val action: String) : GuideItem
    }

    private class GuideAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private val items = ArrayList<GuideItem>()

        fun submit(next: List<GuideItem>) {
            items.clear()
            items.addAll(next)
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int =
            if (items[position] is GuideItem.Header) TYPE_HEADER else TYPE_ROW

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == TYPE_HEADER) {
                HeaderVh(ItemShortcutGuideHeaderBinding.inflate(inflater, parent, false))
            } else {
                RowVh(ItemShortcutGuideRowBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val item = items[position]) {
                is GuideItem.Header -> (holder as HeaderVh).bind(item)
                is GuideItem.Row -> (holder as RowVh).bind(item)
            }
        }

        private class HeaderVh(
            private val b: ItemShortcutGuideHeaderBinding,
        ) : RecyclerView.ViewHolder(b.root) {
            fun bind(item: GuideItem.Header) {
                b.tvHeader.text = item.title
            }
        }

        private class RowVh(
            private val b: ItemShortcutGuideRowBinding,
        ) : RecyclerView.ViewHolder(b.root) {
            fun bind(item: GuideItem.Row) {
                b.tvKey.text = item.key
                b.tvAction.text = item.action
            }
        }

        private companion object {
            const val TYPE_HEADER = 0
            const val TYPE_ROW = 1
        }
    }

    private companion object {
        /** 与 PlayerActivity.dispatchKeyEvent 中的固定分支保持一致，按键逻辑调整时需同步此表。 */
        val FIXED_ROWS: List<Pair<String, String>> =
            listOf(
                "B / ESC / 返回" to "退出播放器",
                "方向左" to "快退，长按连续拖动进度",
                "方向右" to "快进，长按连续拖动进度",
                "LB (L1)" to "快退一档",
                "RB (R1)" to "快进一档",
                "LT (L2)" to "音量 -5%",
                "RT (R2)" to "音量 +5%",
                "菜单键 / 设置键" to "打开或收起播放设置面板",
                "音量键" to "系统音量（不经过播放器）",
                "A / 确定" to "触发当前焦点按钮",
            )
    }
}
