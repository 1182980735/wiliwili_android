package blbl.cat3399.feature.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackRecoveryPolicyTest {
    @Test
    fun firstFrame_timeout_on_exo_without_fallback_switches_to_ijk() {
        assertTrue(PlaybackRecoveryPolicy.shouldSwitchOnFirstFrameTimeout(firstFrameRendered = false, isExo = true, usingIjkFallback = false))
        assertFalse(PlaybackRecoveryPolicy.shouldSwitchOnFirstFrameTimeout(firstFrameRendered = true, isExo = true, usingIjkFallback = false))
        assertFalse(PlaybackRecoveryPolicy.shouldSwitchOnFirstFrameTimeout(firstFrameRendered = false, isExo = true, usingIjkFallback = true))
        assertFalse(PlaybackRecoveryPolicy.shouldSwitchOnFirstFrameTimeout(firstFrameRendered = false, isExo = false, usingIjkFallback = false))
    }

    @Test
    fun stall_action_prefers_ijk_once_then_retries() {
        assertEquals(StallAction.SwitchToIjk, PlaybackRecoveryPolicy.nextActionOnStall(isExo = true, usingIjkFallback = false, retryCount = 1))
        assertEquals(StallAction.Restart, PlaybackRecoveryPolicy.nextActionOnStall(isExo = false, usingIjkFallback = true, retryCount = 1))
        assertEquals(StallAction.GiveUp, PlaybackRecoveryPolicy.nextActionOnStall(isExo = false, usingIjkFallback = true, retryCount = PlaybackRecoveryPolicy.MAX_STALL_RETRIES))
    }

    @Test
    fun is_stalled_requires_first_frame_buffering_progress_time() {
        val last = 10_000L
        val now = last + PlaybackRecoveryPolicy.STALL_TIMEOUT_MS
        assertTrue(
            PlaybackRecoveryPolicy.isStalled(
                firstFrameRendered = true,
                playbackState = androidx.media3.common.Player.STATE_BUFFERING,
                playWhenReady = true,
                dragging = false,
                lastAdvanceAtMs = last,
                nowMs = now,
            ),
        )
        assertFalse(
            PlaybackRecoveryPolicy.isStalled(
                firstFrameRendered = false,
                playbackState = androidx.media3.common.Player.STATE_BUFFERING,
                playWhenReady = true,
                dragging = false,
                lastAdvanceAtMs = last,
                nowMs = now,
            ),
        )
        assertFalse(
            PlaybackRecoveryPolicy.isStalled(
                firstFrameRendered = true,
                playbackState = androidx.media3.common.Player.STATE_BUFFERING,
                playWhenReady = true,
                dragging = true,
                lastAdvanceAtMs = last,
                nowMs = now,
            ),
        )
    }
}
