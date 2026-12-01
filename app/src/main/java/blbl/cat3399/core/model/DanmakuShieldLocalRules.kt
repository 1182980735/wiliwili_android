package blbl.cat3399.core.model

import java.util.Locale
import java.util.zip.CRC32

/**
 * 本地弹幕屏蔽规则工具
 *
 * 负责本地自定义屏蔽词/正则/屏蔽用户的规整与合并：
 * - 与服务端（B 站云端弹幕屏蔽）规则合并并按内容去重
 * - 编译本地正则时跳过非法表达式，避免运行时崩溃
 * - 由评论区长按头像得到的用户 mid 计算弹幕 midHash（CRC32 十六进制小写）
 */
object DanmakuShieldLocalRules {
    /** 编译正则列表，非法表达式直接跳过（不抛出）。 */
    fun compileRegexes(patterns: List<String>): List<Regex> {
        if (patterns.isEmpty()) return emptyList()
        val out = ArrayList<Regex>(patterns.size)
        val seen = LinkedHashSet<String>(patterns.size * 2)
        for (raw in patterns) {
            val pattern = raw.trim()
            if (pattern.isBlank()) continue
            if (!seen.add(pattern)) continue
            val compiled = runCatching { Regex(pattern) }.getOrNull() ?: continue
            out.add(compiled)
        }
        return out
    }

    /** 合并关键词，保持「云端在前、本地在后」，按内容去重。 */
    fun mergeKeywords(
        remote: List<String> = emptyList(),
        local: List<String> = emptyList(),
    ): List<String> = mergeDistinct(remote, local, normalize = { it.trim() })

    /** 合并正则，按 pattern 文本去重（云端在前）。 */
    fun mergeRegexes(
        remote: List<Regex> = emptyList(),
        local: List<Regex> = emptyList(),
    ): List<Regex> {
        if (remote.isEmpty() && local.isEmpty()) return emptyList()
        val out = ArrayList<Regex>(remote.size + local.size)
        val seen = LinkedHashSet<String>(remote.size + local.size)
        for (r in remote) {
            if (r.pattern.isBlank()) continue
            if (seen.add(r.pattern)) out.add(r)
        }
        for (r in local) {
            if (r.pattern.isBlank()) continue
            if (seen.add(r.pattern)) out.add(r)
        }
        return out
    }

    /** 合并屏蔽用户 midHash（统一小写），云端与本地取并集。 */
    fun mergeBlockedUserMidHashes(
        remote: Set<String> = emptySet(),
        local: Set<String> = emptySet(),
    ): Set<String> {
        if (remote.isEmpty() && local.isEmpty()) return emptySet()
        val out = LinkedHashSet<String>(remote.size + local.size)
        for (raw in remote) {
            val v = raw.trim().lowercase(Locale.US)
            if (v.isNotBlank()) out.add(v)
        }
        for (raw in local) {
            val v = raw.trim().lowercase(Locale.US)
            if (v.isNotBlank()) out.add(v)
        }
        return out
    }

    /**
     * 由用户 mid 计算弹幕 midHash。
     *
     * B 站弹幕协议里的 midHash 即 uid_crc32：对 mid 的十进制字符串做 CRC32，
     * 取 8 位十六进制小写（例如 49546492 -> 6939dc3c）。
     */
    fun midHashForMid(mid: Long): String? {
        if (mid <= 0L) return null
        val crc = CRC32()
        crc.update(mid.toString().toByteArray(Charsets.UTF_8))
        return String.format(Locale.US, "%08x", crc.value and 0xFFFFFFFFL)
    }

    /** 校验正则表达式是否合法。 */
    fun isValidRegex(pattern: String): Boolean {
        val p = pattern.trim()
        if (p.isBlank()) return false
        return runCatching { Regex(p) }.isSuccess
    }

    private fun mergeDistinct(
        remote: List<String>,
        local: List<String>,
        normalize: (String) -> String,
    ): List<String> {
        if (remote.isEmpty() && local.isEmpty()) return emptyList()
        val out = ArrayList<String>(remote.size + local.size)
        val seen = LinkedHashSet<String>(remote.size + local.size)
        for (raw in remote) {
            val v = normalize(raw)
            if (v.isNotBlank() && seen.add(v)) out.add(v)
        }
        for (raw in local) {
            val v = normalize(raw)
            if (v.isNotBlank() && seen.add(v)) out.add(v)
        }
        return out
    }
}
