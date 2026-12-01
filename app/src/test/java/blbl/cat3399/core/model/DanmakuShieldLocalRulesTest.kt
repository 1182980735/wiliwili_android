package blbl.cat3399.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DanmakuShieldLocalRulesTest {
    @Test
    fun mergeKeywords_should_dedupe_remote_and_local() {
        val merged =
            DanmakuShieldLocalRules.mergeKeywords(
                remote = listOf("刷屏", " 广告 "),
                local = listOf("广告", "菜"),
            )
        assertEquals(listOf("刷屏", "广告", "菜"), merged)
    }

    @Test
    fun mergeRegexes_should_dedupe_by_pattern() {
        val merged =
            DanmakuShieldLocalRules.mergeRegexes(
                remote = listOf(Regex("^\\d+$")),
                local = listOf(Regex("^\\d+$"), Regex("哈哈+")),
            )
        assertEquals(listOf("^\\d+$", "哈哈+"), merged.map { it.pattern })
    }

    @Test
    fun mergeBlockedUserMidHashes_should_normalize_case_and_dedupe() {
        val merged =
            DanmakuShieldLocalRules.mergeBlockedUserMidHashes(
                remote = setOf("59417E95"),
                local = setOf("59417e95", "6939DC3C"),
            )
        assertEquals(setOf("59417e95", "6939dc3c"), merged)
    }

    @Test
    fun compileRegexes_should_skip_invalid_patterns() {
        val compiled =
            DanmakuShieldLocalRules.compileRegexes(
                listOf("^abc$", "([a-z", " ", "^abc$"),
            )
        assertEquals(listOf("^abc$"), compiled.map { it.pattern })
    }

    @Test
    fun isValidRegex_should_reject_invalid_patterns() {
        assertTrue(DanmakuShieldLocalRules.isValidRegex("^abc\\d*$"))
        assertFalse(DanmakuShieldLocalRules.isValidRegex("([a-z"))
        assertFalse(DanmakuShieldLocalRules.isValidRegex("   "))
    }

    @Test
    fun midHashForMid_should_match_bilibili_uid_crc32() {
        // 公开样本：mid 49546492 的弹幕 midHash 为 6939dc3c（crc32 十六进制小写）。
        assertEquals("6939dc3c", DanmakuShieldLocalRules.midHashForMid(49546492L))
        assertEquals(null, DanmakuShieldLocalRules.midHashForMid(0L))
    }
}
