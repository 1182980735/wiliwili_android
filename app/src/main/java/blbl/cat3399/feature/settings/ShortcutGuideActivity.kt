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
 * 按设备类型（键盘 / 电视遥控器 / 安卓掌机手柄）分别列出固定键位，
 * 末尾追加当前生效的自定义快捷键，避免用户改完绑定后忘记自己绑过什么。
 *
 * 固定键位与以下实现保持一致，改动按键逻辑时需同步更新本表：
 * - 主界面/列表：MainActivity.dispatchKeyEvent、DpadGridController
 * - 播放器：PlayerActivity.dispatchKeyEvent、PlayerDefaultShortPressRegistry
 * - 刷新键归一化：RemoteKeys.isRefreshKey（REFRESH / F5 / MENU）
 */
class ShortcutGuideActivity : BaseActivity() {
    private lateinit var binding: ActivityShortcutGuideBinding
    private lateinit var adapter: GuideAdapter
    private var device: Int = DEVICE_KEYBOARD

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityShortcutGuideBinding.inflate(layoutInflater.cloneInUserScale(this))
        setContentView(binding.root)
        Immersive.apply(this, BiliClient.prefs.fullscreenEnabled)

        binding.btnBack.setOnClickListener { finish() }
        binding.btnDeviceKeyboard.setOnClickListener { selectDevice(DEVICE_KEYBOARD) }
        binding.btnDeviceRemote.setOnClickListener { selectDevice(DEVICE_REMOTE) }
        binding.btnDeviceGamepad.setOnClickListener { selectDevice(DEVICE_GAMEPAD) }

        adapter = GuideAdapter()
        binding.recyclerKeys.layoutManager = LinearLayoutManager(this)
        binding.recyclerKeys.adapter = adapter
        updateDeviceButtons()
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

    private fun selectDevice(next: Int) {
        if (device == next) return
        device = next
        updateDeviceButtons()
        refresh()
        binding.recyclerKeys.post { binding.recyclerKeys.requestFocus() }
    }

    private fun updateDeviceButtons() {
        listOf(
            binding.btnDeviceKeyboard to DEVICE_KEYBOARD,
            binding.btnDeviceRemote to DEVICE_REMOTE,
            binding.btnDeviceGamepad to DEVICE_GAMEPAD,
        ).forEach { (view, id) ->
            view.alpha = if (id == device) 1f else 0.5f
            view.isSelected = id == device
        }
    }

    private fun refresh() {
        val items =
            when (device) {
                DEVICE_REMOTE -> remoteItems()
                DEVICE_GAMEPAD -> gamepadItems()
                else -> keyboardItems()
            }
        items.addAll(customShortcutItems())
        adapter.submit(items)
    }

    private fun keyboardItems(): MutableList<GuideItem> =
        mutableListOf<GuideItem>().apply {
            add(GuideItem.Header("通用（主界面 / 列表 / 详情页）"))
            add(GuideItem.Row("方向键 ↑↓←→", "移动焦点"))
            add(GuideItem.Row("回车 / 小键盘回车", "打开当前选中的项目"))
            add(GuideItem.Row("A", "确认（等同回车）"))
            add(GuideItem.Row("B", "返回上一级"))
            add(GuideItem.Row("Esc", "返回上一级"))
            add(GuideItem.Row("X", "刷新当前页面"))
            add(GuideItem.Row("F5", "刷新当前页面"))
            add(GuideItem.Row("Y", "打开搜索"))
            add(GuideItem.Row("方向左（内容区最左侧）", "进入左侧导航栏"))
            add(GuideItem.Row("方向右（焦点在导航栏时）", "回到内容区"))
            add(GuideItem.Row("方向上 / 下（焦点在导航栏时）", "切换导航条目"))
            add(GuideItem.Row("菜单键", "刷新当前页面"))

            add(GuideItem.Header("视频播放器"))
            add(GuideItem.Row("回车", "播放 / 暂停"))
            add(GuideItem.Row("方向左 / 方向右", "快退 / 快进，长按连续拖动"))
            add(GuideItem.Row("方向上", "唤出控制条并聚焦进度条；控制条隐藏时直接打开播放列表"))
            add(GuideItem.Row("方向下", "唤出控制条 / 在控件间向下移动"))
            add(GuideItem.Row("Esc", "先关闭当前面板，无面板时退出播放器"))
            add(GuideItem.Row("菜单键 / 设置键", "打开或收起播放设置面板"))
            add(GuideItem.Row("音量键", "系统音量（不经过播放器）"))
        }

    private fun remoteItems(): MutableList<GuideItem> =
        mutableListOf<GuideItem>().apply {
            add(GuideItem.Header("通用（主界面 / 列表 / 详情页）"))
            add(GuideItem.Row("方向键", "移动焦点"))
            add(GuideItem.Row("OK / 确定", "打开当前选中的项目"))
            add(GuideItem.Row("返回键", "返回上一级"))
            add(GuideItem.Row("菜单键", "刷新当前页面"))
            add(GuideItem.Row("方向左（内容区最左侧）", "进入左侧导航栏"))
            add(GuideItem.Row("方向右（焦点在导航栏时）", "回到内容区"))
            add(GuideItem.Row("方向上 / 下（焦点在导航栏时）", "切换导航条目"))

            add(GuideItem.Header("视频播放器"))
            add(GuideItem.Row("OK / 确定", "播放 / 暂停"))
            add(GuideItem.Row("方向左 / 方向右", "快退 / 快进，长按连续拖动"))
            add(GuideItem.Row("快退键 / 快进键", "快退 / 快进"))
            add(GuideItem.Row("上一个 / 下一个", "上一集 / 下一集"))
            add(GuideItem.Row("播放 / 暂停键", "播放 / 暂停"))
            add(GuideItem.Row("方向上", "聚焦进度条；控制条隐藏时直接打开播放列表"))
            add(GuideItem.Row("方向下", "唤出控制条并聚焦第一个控件"))
            add(GuideItem.Row("菜单键 / 设置键", "打开或收起播放设置面板"))
            add(GuideItem.Row("信息键 / GUIDE", "唤出控制条并聚焦第一个控件"))
            add(GuideItem.Row("音量键", "系统音量（不经过播放器）"))
            add(GuideItem.Row("返回键", "先关闭当前面板，无面板时退出播放器"))
        }

    private fun gamepadItems(): MutableList<GuideItem> =
        mutableListOf<GuideItem>().apply {
            add(GuideItem.Header("通用（主界面 / 列表 / 详情页）"))
            add(GuideItem.Row("十字键", "移动焦点"))
            add(GuideItem.Row("A", "打开当前选中的项目"))
            add(GuideItem.Row("B", "返回上一级"))
            add(GuideItem.Row("X", "刷新当前页面"))
            add(GuideItem.Row("Y", "打开搜索"))
            add(GuideItem.Row("十字左（内容区最左侧）", "进入左侧导航栏"))
            add(GuideItem.Row("十字右（焦点在导航栏时）", "回到内容区"))
            add(GuideItem.Row("十字上 / 下（焦点在导航栏时）", "切换导航条目"))

            add(GuideItem.Header("视频播放器"))
            add(GuideItem.Row("A", "播放 / 暂停"))
            add(GuideItem.Row("十字左 / 十字右", "快退 / 快进，长按连续拖动"))
            add(GuideItem.Row("LB / RB", "快退 / 快进一档"))
            add(GuideItem.Row("LT / RT", "音量 -5% / +5%"))
            add(GuideItem.Row("十字上", "唤出控制条并聚焦进度条；控制条隐藏时直接打开播放列表"))
            add(GuideItem.Row("十字下", "唤出控制条 / 在控件间向下移动"))
            add(GuideItem.Row("Start / 菜单键", "打开或收起播放设置面板"))
            add(GuideItem.Row("B", "先关闭当前面板，无面板时退出播放器"))
        }

    private fun customShortcutItems(): MutableList<GuideItem> {
        val shortcuts = BiliClient.prefs.playerCustomShortcuts
        return mutableListOf<GuideItem>().apply {
            add(GuideItem.Header("我的自定义快捷键（${shortcuts.size} 项，仅播放器内生效）"))
            if (shortcuts.isEmpty()) {
                add(GuideItem.Row("—", "尚未配置，可在「设置 → 播放设置 → 自定义播放快捷键」中添加"))
            } else {
                shortcuts.forEach { shortcut ->
                    val suffix = if (shortcut.trigger == PlayerCustomShortcutTrigger.LONG_PRESS) " · 长按" else " · 短按"
                    add(
                        GuideItem.Row(
                            keyLabel(shortcut.keyCode) + suffix,
                            PlayerCustomShortcutCatalog.actionLabel(shortcut.action),
                        ),
                    )
                }
            }
        }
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
        const val DEVICE_KEYBOARD = 0
        const val DEVICE_REMOTE = 1
        const val DEVICE_GAMEPAD = 2
    }
}
