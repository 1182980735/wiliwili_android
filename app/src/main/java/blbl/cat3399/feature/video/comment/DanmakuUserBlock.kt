package blbl.cat3399.feature.video.comment

import android.content.Context
import blbl.cat3399.core.model.DanmakuShieldLocalRules
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.ui.AppToast
import blbl.cat3399.core.ui.popup.AppPopup

/**
 * 屏蔽评论作者的弹幕
 *
 * 由评论作者 mid 计算弹幕 midHash（uid_crc32）后写入本地屏蔽用户列表；
 * 计算失败（mid 缺失）时提示暂不支持。
 */
internal fun blockCommentAuthorDanmaku(
    context: Context,
    item: VideoCommentItem,
    onApplied: (() -> Unit)? = null,
) {
    val midHash = DanmakuShieldLocalRules.midHashForMid(item.mid)
    if (midHash == null) {
        AppToast.show(context, "无法获取该用户的弹幕标识，暂不支持屏蔽")
        return
    }
    val prefs = BiliClient.prefs
    if (prefs.danmakuBlockedMidHashes.contains(midHash)) {
        AppToast.show(context, "已经屏蔽过该用户的弹幕")
        return
    }
    val name = item.userName.ifBlank { "该用户" }
    AppPopup.confirm(
        context = context,
        title = "屏蔽此人弹幕",
        message = "将不再显示 " + name + " 发送的弹幕。",
        positiveText = "屏蔽",
        negativeText = "取消",
        onPositive = {
            prefs.danmakuBlockedMidHashes = prefs.danmakuBlockedMidHashes + midHash
            AppToast.show(context, "已屏蔽 " + name + " 的弹幕")
            onApplied?.invoke()
        },
    )
}
