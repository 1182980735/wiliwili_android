package blbl.cat3399.feature.player

import kotlinx.coroutines.Job

/**
 * 全屏播放器恢复相关状态持有者（P2-12 渐进式状态抽离的第一步）。
 *
 * 把原先散落在 PlayerActivity 的 6 个恢复字段收敛到一处，
 * 通过属性委托保持原有访问方式，调用点无需改动。后续可继续按领域
 * （播放源、字幕、弹幕、自动续播等）拆分到独立持有者。
 */
internal class PlaybackRecoveryState {
    var stallRecoveryJob: Job? = null
    var stallRecoveryAttempt: Int = 0
    var stallRecoveryLastAtMs: Long = 0L
    var networkRecoveryAttempt: Int = 0
    var firstFrameWatchJob: Job? = null
    var firstFrameRenderedForRecovery: Boolean = false
    var traceFirstFrameLogged: Boolean = false
}
