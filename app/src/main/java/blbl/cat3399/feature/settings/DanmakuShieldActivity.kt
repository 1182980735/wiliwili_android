package blbl.cat3399.feature.settings

import android.os.Bundle
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import blbl.cat3399.core.model.DanmakuShieldLocalRules
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.ui.AppToast
import blbl.cat3399.core.ui.BaseActivity
import blbl.cat3399.core.ui.Immersive
import blbl.cat3399.core.ui.cloneInUserScale
import blbl.cat3399.core.ui.popup.AppPopup
import blbl.cat3399.databinding.ActivityDanmakuShieldBinding

/**
 * 弹幕屏蔽词管理页
 *
 * 维护本地弹幕屏蔽规则：关键词、正则表达式、屏蔽用户（midHash）。
 * 这些规则与 B 站云端屏蔽规则在播放器内合并使用。
 */
class DanmakuShieldActivity : BaseActivity() {
    private lateinit var binding: ActivityDanmakuShieldBinding
    private lateinit var adapter: DanmakuShieldAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDanmakuShieldBinding.inflate(layoutInflater.cloneInUserScale(this))
        setContentView(binding.root)
        Immersive.apply(this, BiliClient.prefs.fullscreenEnabled)

        binding.btnBack.setOnClickListener { finish() }
        adapter =
            DanmakuShieldAdapter(
                onAdd = { section -> showAddDialog(section) },
                onRemove = { section, value -> removeRule(section, value) },
            )
        binding.recyclerRules.layoutManager = LinearLayoutManager(this)
        binding.recyclerRules.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        refresh()
        binding.recyclerRules.post { binding.recyclerRules.requestFocus() }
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
        val prefs = BiliClient.prefs
        val keywords = prefs.danmakuLocalKeywords
        val regexes = prefs.danmakuLocalRegexes
        val users = prefs.danmakuBlockedMidHashes.sorted()

        val items = ArrayList<DanmakuShieldListItem>(keywords.size + regexes.size + users.size + 6)
        items.add(DanmakuShieldListItem.Header(DanmakuShieldSection.Keyword, keywords.size))
        if (keywords.isEmpty()) {
            items.add(DanmakuShieldListItem.Row(DanmakuShieldSection.Keyword, "（暂无）", removable = false))
        } else {
            keywords.forEach { items.add(DanmakuShieldListItem.Row(DanmakuShieldSection.Keyword, it, removable = true)) }
        }
        items.add(DanmakuShieldListItem.Header(DanmakuShieldSection.Regex, regexes.size))
        if (regexes.isEmpty()) {
            items.add(DanmakuShieldListItem.Row(DanmakuShieldSection.Regex, "（暂无）", removable = false))
        } else {
            regexes.forEach { items.add(DanmakuShieldListItem.Row(DanmakuShieldSection.Regex, it, removable = true)) }
        }
        items.add(DanmakuShieldListItem.Header(DanmakuShieldSection.User, users.size))
        if (users.isEmpty()) {
            items.add(
                DanmakuShieldListItem.Row(
                    DanmakuShieldSection.User,
                    "（暂无，可在评论区长按头像添加）",
                    removable = false,
                ),
            )
        } else {
            users.forEach { items.add(DanmakuShieldListItem.Row(DanmakuShieldSection.User, it, removable = true)) }
        }
        adapter.submit(items)
        binding.tvEmpty.visibility = View.GONE
    }

    private fun showAddDialog(section: DanmakuShieldSection) {
        when (section) {
            DanmakuShieldSection.Keyword -> {
                AppPopup.input(
                    context = this,
                    title = "添加屏蔽关键词",
                    initial = "",
                    hint = "包含该关键词的弹幕将被屏蔽",
                    positiveText = "保存",
                    validate = { text ->
                        val value = text.trim()
                        if (value.isEmpty()) {
                            AppToast.show(this, "关键词不能为空")
                            false
                        } else {
                            true
                        }
                    },
                    onPositive = { text -> addKeyword(text) },
                )
            }

            DanmakuShieldSection.Regex -> {
                AppPopup.input(
                    context = this,
                    title = "添加屏蔽正则",
                    initial = "",
                    hint = "例：^\\d+$",
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                    positiveText = "保存",
                    validate = { text ->
                        val value = text.trim()
                        when {
                            value.isEmpty() -> {
                                AppToast.show(this, "正则表达式不能为空")
                                false
                            }

                            !DanmakuShieldLocalRules.isValidRegex(value) -> {
                                AppToast.show(this, "正则表达式不合法，未保存")
                                false
                            }

                            else -> true
                        }
                    },
                    onPositive = { text -> addRegex(text) },
                )
            }

            DanmakuShieldSection.User -> {
                AppToast.show(this, "屏蔽用户请在评论区长按头像添加")
            }
        }
    }

    private fun addKeyword(raw: String) {
        val value = raw.trim()
        if (value.isEmpty()) return
        val prefs = BiliClient.prefs
        val current = prefs.danmakuLocalKeywords
        if (current.any { it == value }) {
            AppToast.show(this, "该关键词已存在")
            return
        }
        prefs.danmakuLocalKeywords = current + value
        AppToast.show(this, "已添加关键词")
        refresh()
    }

    private fun addRegex(raw: String) {
        val value = raw.trim()
        if (value.isEmpty()) return
        if (!DanmakuShieldLocalRules.isValidRegex(value)) {
            AppToast.show(this, "正则表达式不合法，未保存")
            return
        }
        val prefs = BiliClient.prefs
        val current = prefs.danmakuLocalRegexes
        if (current.any { it == value }) {
            AppToast.show(this, "该正则已存在")
            return
        }
        prefs.danmakuLocalRegexes = current + value
        AppToast.show(this, "已添加正则")
        refresh()
    }

    private fun removeRule(section: DanmakuShieldSection, value: String) {
        val prefs = BiliClient.prefs
        when (section) {
            DanmakuShieldSection.Keyword -> prefs.danmakuLocalKeywords = prefs.danmakuLocalKeywords.filterNot { it == value }
            DanmakuShieldSection.Regex -> prefs.danmakuLocalRegexes = prefs.danmakuLocalRegexes.filterNot { it == value }
            DanmakuShieldSection.User -> prefs.danmakuBlockedMidHashes = prefs.danmakuBlockedMidHashes - value
        }
        AppToast.show(this, "已移除")
        refresh()
    }
}
