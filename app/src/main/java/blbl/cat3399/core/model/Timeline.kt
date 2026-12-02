package blbl.cat3399.core.model

/** 番剧时间表中的一集更新。 */
data class TimelineEpisode(
    val seasonId: Long,
    val title: String,
    val pubIndex: String?,
    val coverUrl: String?,
    val pubTime: String?,
    val pubTs: Long?,
    val published: Boolean,
    val delay: Boolean,
    val delayIndex: String?,
    val delayReason: String?,
    val plays: String?,
    val follows: String?,
)

/** 番剧时间表中的一天。 */
data class TimelineDay(
    val date: String,
    val dateTs: Long?,
    val dayOfWeek: Int,
    val isToday: Boolean,
    val episodes: List<TimelineEpisode>,
) {
    val weekdayLabel: String
        get() = WEEKDAY_LABELS.getOrNull(dayOfWeek - 1) ?: ""

    companion object {
        private val WEEKDAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    }
}
