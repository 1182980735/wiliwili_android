package blbl.cat3399.core.api.video

import blbl.cat3399.core.api.BiliApiSource

data class VideoDetailRequest(
    val bvid: String? = null,
    val aid: Long? = null,
)

data class VideoDetail(
    val source: BiliApiSource,
    val request: VideoDetailRequest,
    val aid: Long?,
    val bvid: String,
    val cid: Long?,
    val title: String?,
    val description: String?,
    val coverUrl: String?,
    val tabId: Int?,
    val tabName: String?,
    val redirectUrl: String?,
    val owner: VideoOwner?,
    val stat: VideoDetailStat,
    val pubDateSec: Long?,
    val durationSec: Long?,
    val dimension: VideoDimension?,
    val pages: List<VideoDetailPage>,
    val ugcSeason: VideoUgcSeason?,
    val subtitles: List<VideoSubtitle>,
    val upFollowed: Boolean?,
)

data class VideoOwner(
    val mid: Long,
    val name: String?,
    val avatarUrl: String?,
    /** 认证类型，见 user/official_role：1=知名UP主 2=大V达人 3=企业 4=组织 5=媒体 6=政府 7=高能主播 9=社会知名人士 */
    val officialType: Int? = null,
    /** 认证说明（接口里的 title，缺省回落到 desc） */
    val officialDesc: String? = null,
) {
    /** 认证标识文本，未认证返回 null。 */
    val officialBadgeText: String?
        get() {
            val type = officialType?.takeIf { it > 0 } ?: return null
            return officialDesc?.takeIf { it.isNotBlank() } ?: when (type) {
                1 -> "知名UP主"
                2 -> "大V达人"
                3 -> "企业认证"
                4 -> "组织认证"
                5 -> "媒体认证"
                6 -> "政府认证"
                7 -> "高能主播"
                9 -> "社会知名人士"
                else -> "认证"
            }
        }
}

data class VideoDetailStat(
    val view: Long?,
    val danmaku: Long?,
    val reply: Long?,
    val like: Long?,
    val coin: Long?,
    val favorite: Long?,
    val share: Long?,
)

data class VideoDimension(
    val width: Int,
    val height: Int,
    val rotate: Int,
)

data class VideoDetailPage(
    val cid: Long,
    val page: Int,
    val title: String?,
    val durationSec: Int?,
    val dimension: VideoDimension?,
)

data class VideoUgcSeason(
    val id: Long?,
    val title: String?,
    val epCount: Int?,
    val ownerMid: Long?,
    val sections: List<VideoUgcSeasonSection>,
)

data class VideoUgcSeasonSection(
    val episodes: List<VideoUgcSeasonEpisode>,
)

data class VideoUgcSeasonEpisode(
    val bvid: String,
    val cid: Long?,
    val aid: Long?,
    val title: String?,
    val coverUrl: String?,
    val durationSec: Int?,
    val owner: VideoOwner?,
    val stat: VideoDetailStat,
    val pubDateSec: Long?,
)

data class VideoSubtitle(
    val url: String,
    val language: String,
    val languageDoc: String,
)
