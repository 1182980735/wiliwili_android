package blbl.cat3399.feature.player

import android.os.SystemClock

/**
 * 播放恢复策略：内嵌窗口与全屏播放器共用，避免两处判断分叉。
 *
 * - 首帧阶段：超过 [FIRST_FRAME_TIMEOUT_MS] 仍无帧 → 视为解码器/网络异常；
 *   若当前是 ExoPlayer 且未用过 Ijk 兜底，直接切 Ijk（软解更稳）。
 * - 已出帧后：位置停在 [STALL_PROGRESS_MS] 内且处于 BUFFERING 超过
 *   [STALL_TIMEOUT_MS] → 首次卡顿即切 Ijk；Ijk 已在使用时按 [maxRetries] 重试。
 */
internal object PlaybackRecoveryPolicy {
    /** 首帧看门狗超时 */
    const val FIRST_FRAME_TIMEOUT_MS: Long = 8_000L

    /** 已出帧后判定卡顿的缓冲时长（比首帧更宽松，避免网络抖动误判） */
    const val STALL_TIMEOUT_MS: Long = 15_000L

    /** 位置前进超过该值视为仍在正常播放 */
    const val STALL_PROGRESS_MS: Long = 250L

    /** 全屏重取地址的冷却时间与最大次数 */
    const val RELOAD_MIN_INTERVAL_MS: Long = 25_000L
    const val MAX_RELOAD_ATTEMPTS: Int = 2

    /** 卡顿重试上限（Ijk 已在使用时） */
    const val MAX_STALL_RETRIES: Int = 4

    /** 首帧超时后是否应切到 Ijk 兜底 */
    fun shouldFallbackToIjkOnFirstFrameTimeout(isExo: Boolean, usingIjkFallback: Boolean): Boolean =
        isExo && !usingIjkFallback

    /**
     * 已出帧后卡顿：
     * - Exo 未兜底过 → 直接切 Ijk（同一解码器重启大概率再次卡死）
     * - 否则 → 允许原地重启，最多 [MAX_STALL_RETRIES] 次
     */
    fun nextActionOnStall(isExo: Boolean, usingIjkFallback: Boolean, retryCount: Int): StallAction =
        when {
            !isExo && retryCount >= MAX_STALL_RETRIES -> StallAction.GiveUp
            isExo && !usingIjkFallback -> StallAction.SwitchToIjk
            else -> StallAction.Restart
        }

    /** 卡顿判定：出过首帧、正在缓冲、未拖动、位置停滞超过阈值 */
    fun isStalled(
        firstFrameRendered: Boolean,
        playbackState: Int,
        playWhenReady: Boolean,
        dragging: Boolean,
        lastAdvanceAtMs: Long,
        nowMs: Long = SystemClock.elapsedRealtime(),
    ): Boolean =
        firstFrameRendered &&
            !dragging &&
            playWhenReady &&
            playbackState == androidx.media3.common.Player.STATE_BUFFERING &&
            lastAdvanceAtMs > 0L &&
            nowMs - lastAdvanceAtMs >= STALL_TIMEOUT_MS

    /** 首帧看门狗回调：超时仍未出帧时，是否应切换到 Ijk */
    fun shouldSwitchOnFirstFrameTimeout(
        firstFrameRendered: Boolean,
        isExo: Boolean,
        usingIjkFallback: Boolean,
    ): Boolean = !firstFrameRendered && shouldFallbackToIjkOnFirstFrameTimeout(isExo, usingIjkFallback)
}

internal enum class StallAction { SwitchToIjk, Restart, GiveUp }
