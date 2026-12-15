package blbl.cat3399.core.api

import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.model.BangumiEpisode
import blbl.cat3399.core.model.BangumiEpisodeSection
import blbl.cat3399.core.model.BangumiSeason
import blbl.cat3399.core.model.BangumiSeasonDetail
import blbl.cat3399.core.model.Danmaku
import blbl.cat3399.core.model.DanmakuUserFilter
import blbl.cat3399.core.model.TimelineDay
import blbl.cat3399.core.model.TimelineEpisode
import blbl.cat3399.core.model.FavFolder
import blbl.cat3399.core.model.Following
import blbl.cat3399.core.model.HistoryEntry
import blbl.cat3399.core.model.LiveAreaParent
import blbl.cat3399.core.model.LiveRoomCard
import blbl.cat3399.core.model.LiveSuperChat
import blbl.cat3399.core.model.SearchHotItem
import blbl.cat3399.core.model.VideoCard
import blbl.cat3399.core.model.VideoTag
import blbl.cat3399.core.prefs.AppPrefs
import blbl.cat3399.core.api.video.ArchiveRelatedRequest
import blbl.cat3399.core.api.video.UgcSeasonArchivesPage
import blbl.cat3399.core.api.video.UgcSeasonArchivesRequest
import blbl.cat3399.core.api.video.VideoApiGateway
import blbl.cat3399.core.api.video.VideoCardPage
import blbl.cat3399.core.api.video.VideoCollectionSectionsPage
import blbl.cat3399.core.api.video.VideoCollectionSectionsRequest
import blbl.cat3399.core.api.video.VideoDetail
import blbl.cat3399.core.api.video.VideoDetailRequest
import blbl.cat3399.core.api.video.VideoDynamicTagRequest
import blbl.cat3399.core.api.video.VideoOnlineStatus
import blbl.cat3399.core.api.video.VideoOnlineStatusRequest
import blbl.cat3399.core.api.video.VideoPlayerInfo
import blbl.cat3399.core.api.video.VideoPlayerInfoRequest
import blbl.cat3399.core.api.video.VideoPlayRequest
import blbl.cat3399.core.api.video.VideoPlayStream
import blbl.cat3399.core.api.video.VideoPopularRequest
import blbl.cat3399.core.api.video.VideoRecommendRequest
import blbl.cat3399.core.api.video.VideoRegionRankRequest
import blbl.cat3399.core.api.video.VideoSeriesArchivesRequest
import blbl.cat3399.core.api.video.VideoShotInfo
import blbl.cat3399.core.api.video.VideoShotRequest
import blbl.cat3399.core.api.video.VideoSubtitle
import blbl.cat3399.core.api.video.VideoTagsRequest
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.net.PiliWebHeaders
import blbl.cat3399.core.net.WebCookieMaintainer
import blbl.cat3399.core.util.Format
import blbl.cat3399.core.util.runSuspendCatching
import blbl.cat3399.core.util.parseBangumiRedirectUrl
import blbl.cat3399.proto.dm.DmSegMobileReply
import blbl.cat3399.proto.dmview.DmWebViewReply
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.roundToLong

/**
 * B站API接口封装类
 *
 * 提供B站各类API的封装，包括：
 * - 用户相关（导航、关系、空间统计）
 * - 视频相关（播放、详情、推荐、排行）
 * - 搜索相关（视频、番剧、直播、用户）
 * - 直播相关（分区、推荐、房间信息、播放地址）
 * - 历史记录相关
 * - 收藏相关
 * - 番剧相关
 */
object BiliApi {
    private const val TAG = "BiliApi"
    private val VIDEO_DYNAMIC_TYPES =
        setOf(
            "DYNAMIC_TYPE_AV",
            "DYNAMIC_TYPE_PGC",
            "DYNAMIC_TYPE_PGC_UNION",
            "DYNAMIC_TYPE_LIVE",
            "DYNAMIC_TYPE_LIVE_RCMD",
            "DYNAMIC_TYPE_UGC_SEASON",
            "DYNAMIC_TYPE_COURSES",
            "DYNAMIC_TYPE_MEDIALIST",
        )
    private val ARTICLE_DYNAMIC_TYPES = setOf("DYNAMIC_TYPE_ARTICLE", "DYNAMIC_TYPE_OPUS")
    private val DRAW_DYNAMIC_TYPES = setOf("DYNAMIC_TYPE_DRAW", "DYNAMIC_TYPE_WORD")
    private val FORWARD_DYNAMIC_TYPES = setOf("DYNAMIC_TYPE_FORWARD")
    private val VIDEO_TAB_DYNAMIC_TYPES =
        setOf("DYNAMIC_TYPE_AV", "DYNAMIC_TYPE_PGC", "DYNAMIC_TYPE_PGC_UNION", "DYNAMIC_TYPE_UGC_SEASON")

    /** 动态首页消费特性列表 */
    private const val DYNAMIC_HOST_FEED_CONSUME_FEATURES =
        "itemOpusStyle,listOnlyfans,opusBigCover,onlyfansVote,decorationCard,onlyfansAssetsV2," +
            "forwardListHidden,ugcDelete,onlyfansQaCard,commentsNewVersion,avatarAutoTheme," +
            "sunflowerStyle,cardsEnhance,eva3CardOpus,eva3CardVideo,eva3CardComment,eva3CardVote,eva3CardUser"

    /** PGC聚合页面默认build版本 */
    private const val PGC_PAGE_BUILD_DEFAULT = 8130300

    /** PGC聚合页面默认mobi_app参数 */
    private const val PGC_PAGE_MOBI_APP_DEFAULT = "android"

    /** BV号与AV号转换相关常量 */
    private const val BV_XOR = 177451812L
    private const val BV_ADD = 8728348608L
    private val BV_TABLE = "fZodR9XQDSUm21yCkr6zBqiveYah8bt4xsWpHnJE7jL5VG3guMTKNPAwcF"
    private val BV_POS = intArrayOf(11, 10, 3, 8, 4, 6)
    private val BV_REGEX = Regex("BV[0-9A-Za-z]{10}")

    /**
     * 从JSON响应中提取v_voucher参数
     *
     * @param json API响应JSON对象
     * @return v_voucher值，如果未找到则返回null
     */
    private fun extractVVoucher(json: JSONObject): String? {
        val data = json.optJSONObject("data") ?: json.optJSONObject("result") ?: return null
        return data.optString("v_voucher", "").trim().takeIf { it.isNotBlank() }
    }

    /**
     * 获取Pili Web请求头，用于某些需要特殊头的API请求
     *
     * @param targetUrl 目标URL
     * @param includeCookie 是否包含Cookie
     * @return 请求头映射
     */
    internal fun piliWebHeaders(targetUrl: String, includeCookie: Boolean = true): Map<String, String> =
        PiliWebHeaders.forUrl(targetUrl = targetUrl, includeCookie = includeCookie)

    /**
     * Gaia验证注册结果数据类
     *
     * @param gt Geetest验证ID
     * @param challenge Geetest挑战值
     * @param token 注册返回的token
     */
    data class GaiaVgateRegister(
        val gt: String,
        val challenge: String,
        val token: String,
    )

    /**
     * 注册Gaia验证
     *
     * @param vVoucher 验证凭证
     * @return 注册结果，包含gt、challenge和token
     * @throws BiliApiException API调用失败时抛出
     */
    suspend fun gaiaVgateRegister(vVoucher: String): GaiaVgateRegister {
        val csrf = BiliClient.cookies.getCookieValue("bili_jct").orEmpty()
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/x/gaia-vgate/v1/register",
                if (csrf.isNotBlank()) mapOf("csrf" to csrf) else emptyMap(),
            )
        val json =
            BiliClient.postFormJson(
                url,
                form = mapOf("v_voucher" to vVoucher),
                headers = piliWebHeaders(targetUrl = url, includeCookie = true),
                noCookies = true,
            )
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        val token = data.optString("token", "").trim()
        val geetest = data.optJSONObject("geetest") ?: JSONObject()
        val gt = geetest.optString("gt", "").trim()
        val challenge = geetest.optString("challenge", "").trim()
        if (token.isBlank() || gt.isBlank() || challenge.isBlank()) error("gaia_vgate_register_invalid_data")
        return GaiaVgateRegister(gt = gt, challenge = challenge, token = token)
    }

    /**
     * 验证Gaia验证结果
     *
     * @param token 注册时返回的token
     * @param geetestChallenge Geetest挑战值
     * @param validate 用户验证结果
     * @param seccode 安全码
     * @return grisk_id用于后续请求
     * @throws BiliApiException API调用失败时抛出
     */
    suspend fun gaiaVgateValidate(
        token: String,
        geetestChallenge: String,
        validate: String,
        seccode: String,
    ): String {
        val csrf = BiliClient.cookies.getCookieValue("bili_jct").orEmpty()
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/x/gaia-vgate/v1/validate",
                if (csrf.isNotBlank()) mapOf("csrf" to csrf) else emptyMap(),
            )
        val json =
            BiliClient.postFormJson(
                url,
                form =
                    mapOf(
                        "token" to token,
                        "challenge" to geetestChallenge,
                        "validate" to validate,
                        "seccode" to seccode,
                    ),
                headers = piliWebHeaders(targetUrl = url, includeCookie = true),
                noCookies = true,
            )
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        val isValid = data.optInt("is_valid", 0)
        if (isValid != 1) error("gaia_vgate_validate_invalid")
        return data.optString("grisk_id", "").trim().takeIf { it.isNotBlank() } ?: error("gaia_vgate_validate_missing_grisk_id")
    }

    /**
     * 分页结果数据类
     *
     * @param T 列表项类型
     * @param items 当前页数据列表
     * @param page 当前页码
     * @param pages 总页数
     * @param total 总数据量
     */
    data class PagedResult<T>(
        val items: List<T>,
        val page: Int,
        val pages: Int,
        val total: Int,
    )

    /**
     * 游标分页结果数据类
     *
     * @param T 列表项类型
     * @param items 当前页数据列表
     * @param hasNext 是否有下一页
     * @param nextCursor 下一页游标
     */
    data class CursorPage<T>(
        val items: List<T>,
        val hasNext: Boolean,
        val nextCursor: String?,
    )

    /**
     * 用户关系统计数据类
     *
     * @param following 关注数
     * @param follower 粉丝数
     */
    data class RelationStat(
        val following: Long,
        val follower: Long,
    )

    /**
     * UP主空间统计数据类
     *
     * @param archiveView 视频播放量
     * @param articleView 文章阅读量（可为null）
     * @param likes 获赞数
     */
    data class SpaceUpStat(
        val archiveView: Long,
        val articleView: Long?,
        val likes: Long,
    )

    /**
     * Web弹幕设置数据类
     *
     * @param dmSwitch 弹幕开关
     * @param allowScroll 允许滚动弹幕
     * @param allowTop 允许顶部弹幕
     * @param allowBottom 允许底部弹幕
     * @param allowColor 允许彩色弹幕
     * @param allowSpecial 允许特殊弹幕
     * @param aiEnabled AI弹幕开关
     * @param aiLevel AI弹幕等级
     */
    data class DanmakuWebSetting(
        val dmSwitch: Boolean,
        val allowScroll: Boolean,
        val allowTop: Boolean,
        val allowBottom: Boolean,
        val allowColor: Boolean,
        val allowSpecial: Boolean,
        val aiEnabled: Boolean,
        val aiLevel: Int,
    )

    /**
     * Web弹幕视图数据类
     *
     * @param segmentTotal 弹幕分段总数
     * @param segmentPageSizeMs 每段弹幕时间长度（毫秒）
     * @param count 弹幕总数
     * @param setting 弹幕设置
     */
    data class DanmakuWebView(
        val segmentTotal: Int,
        val segmentPageSizeMs: Long,
        val count: Long,
        val setting: DanmakuWebSetting?,
    )

    /**
     * 历史记录游标数据类
     *
     * @param max 最大记录ID
     * @param business 业务类型（如archive、pgc、live）
     * @param viewAt 最后观看时间戳
     */
    data class HistoryCursor(
        val max: Long,
        val business: String?,
        val viewAt: Long,
    )

    /**
     * 历史记录分页结果数据类
     *
     * @param items 历史记录列表
     * @param cursor 游标，用于加载更多
     */
    data class HistoryPage(
        val items: List<HistoryEntry>,
        val cursor: HistoryCursor?,
    )

    /**
     * 用户空间基本信息数据类
     *
     * @param mid 用户ID
     * @param name 用户名
     * @param faceUrl 头像URL
     * @param sign 签名
     * @param isFollowed 是否已关注
     */
    data class SpaceAccInfo(
        val mid: Long,
        val name: String,
        val faceUrl: String?,
        val sign: String?,
        val isFollowed: Boolean,
    )

    /**
     * 带更多标记的分页结果数据类
     *
     * @param T 列表项类型
     * @param items 当前页数据列表
     * @param page 当前页码
     * @param hasMore 是否有更多数据
     * @param total 总数据量
     */
    data class HasMorePage<T>(
        val items: List<T>,
        val page: Int,
        val hasMore: Boolean,
        val total: Int,
    )

    private fun VideoCardPage<*>.toHasMorePage(): HasMorePage<VideoCard> =
        HasMorePage(items = items, page = page, hasMore = hasMore, total = total)

    /**
     * PGC关注操作结果数据类
     *
     * @param status 操作状态
     * @param toast 提示信息
     */
    data class PgcFollowActionResult(
        val status: Int?,
        val toast: String?,
    )

    /**
     * 直播间信息数据类
     *
     * @param roomId 房间ID
     * @param uid 主播UID
     * @param uname 主播名称
     * @param faceUrl 主播头像URL
     * @param title 直播间标题
     * @param liveStatus 直播状态（0=未开播，1=直播中）
     * @param areaName 子分区名称
     * @param parentAreaName 父分区名称
     */
    data class LiveRoomInfo(
        val roomId: Long,
        val uid: Long,
        val uname: String?,
        val faceUrl: String?,
        val title: String,
        val liveStatus: Int,
        val areaName: String?,
        val parentAreaName: String?,
    )

    /**
     * 直播播放地址数据类
     *
     * @param currentQn 当前清晰度
     * @param acceptQn 支持的清晰度列表
     * @param qnDesc 清晰度描述映射
     * @param lines 播放线路列表
     */
    data class LivePlayUrl(
        val currentQn: Int,
        val acceptQn: List<Int>,
        val qnDesc: Map<Int, String>,
        val lines: List<LivePlayLine>,
    )

    /**
     * 直播播放线路数据类
     *
     * @param order 线路序号
     * @param url 播放地址
     */
    data class LivePlayLine(
        val order: Int,
        val url: String,
    )

    /**
     * 直播弹幕信息数据类
     *
     * @param token 弹幕token
     * @param hosts 弹幕服务器列表
     */
    data class LiveDanmuInfo(
        val token: String,
        val hosts: List<LiveDanmuHost>,
    )

    /**
     * 直播弹幕服务器数据类
     *
     * @param host 服务器地址
     * @param wssPort WSS端口
     * @param wsPort WS端口
     */
    data class LiveDanmuHost(
        val host: String,
        val wssPort: Int,
        val wsPort: Int,
    )

    /**
     * 获取用户导航信息（登录状态、用户信息等）
     *
     * @return 用户导航信息JSON对象
     */
    suspend fun nav(): JSONObject {
        return BiliClient.getJson("https://api.bilibili.com/x/web-interface/nav")
    }

    /**
     * 获取搜索默认文本
     *
     * @return 默认搜索词，如果未设置则返回null
     */
    suspend fun searchDefaultText(): String? = SearchApi.searchDefaultText()

    /**
     * 获取热门搜索词
     *
     * @param limit 返回数量限制，默认10
     * @return 热门搜索词列表
     */
    suspend fun searchHot(limit: Int = 10): List<SearchHotItem> = SearchApi.searchHot(limit = limit)

    /**
     * 获取搜索建议
     *
     * @param term 搜索关键词前缀
     * @return 搜索建议列表
     */
    suspend fun searchSuggest(term: String): List<String> = SearchApi.searchSuggest(term = term)

    /**
     * 搜索视频
     *
     * @param keyword 搜索关键词
     * @param page 页码，默认1
     * @param order 排序方式，默认totalrank
     * @return 视频分页结果
     */
    suspend fun searchVideo(
        keyword: String,
        page: Int = 1,
        order: String = "totalrank",
        duration: String = "0",
        tids: String = "0",
        pubtimeBeginSec: Long? = null,
        pubtimeEndSec: Long? = null,
    ): PagedResult<VideoCard> {
        return SearchApi.searchVideo(
            keyword = keyword,
            page = page,
            order = order,
            duration = duration,
            tids = tids,
            pubtimeBeginSec = pubtimeBeginSec,
            pubtimeEndSec = pubtimeEndSec,
        )
    }

    /**
     * 搜索影视内容
     *
     * @param keyword 搜索关键词
     * @param page 页码，默认1
     * @param order 排序方式，默认totalrank
     * @return 影视分页结果
     */
    suspend fun searchMediaFt(
        keyword: String,
        page: Int = 1,
        order: String = "totalrank",
    ): PagedResult<BangumiSeason> {
        return SearchApi.searchMediaFt(keyword = keyword, page = page, order = order)
    }

    /**
     * 搜索番剧
     *
     * @param keyword 搜索关键词
     * @param page 页码，默认1
     * @param order 排序方式，默认totalrank
     * @return 番剧分页结果
     */
    suspend fun searchMediaBangumi(
        keyword: String,
        page: Int = 1,
        order: String = "totalrank",
    ): PagedResult<BangumiSeason> {
        return SearchApi.searchMediaBangumi(keyword = keyword, page = page, order = order)
    }

    /**
     * 搜索直播间
     *
     * @param keyword 搜索关键词
     * @param page 页码，默认1
     * @param order 排序方式，默认online（在线人数）
     * @return 直播间分页结果
     */
    suspend fun searchLiveRoom(
        keyword: String,
        page: Int = 1,
        order: String = "online",
    ): PagedResult<LiveRoomCard> {
        return SearchApi.searchLiveRoom(keyword = keyword, page = page, order = order)
    }

    /**
     * 搜索用户
     *
     * @param keyword 搜索关键词
     * @param page 页码，默认1
     * @param order 排序方式，默认0
     * @param orderSort 排序方向，默认0
     * @param userType 用户类型，默认0
     * @return 用户分页结果
     */
    suspend fun searchUser(
        keyword: String,
        page: Int = 1,
        order: String = "0",
        orderSort: Int = 0,
        userType: Int = 0,
    ): PagedResult<Following> {
        return SearchApi.searchUser(
            keyword = keyword,
            page = page,
            order = order,
            orderSort = orderSort,
            userType = userType,
        )
    }

    /**
     * 获取用户关系统计
     *
     * @param vmid 用户ID
     * @return 关注数和粉丝数
     */
    suspend fun relationStat(vmid: Long): RelationStat {
        val url = BiliClient.withQuery(
            "https://api.bilibili.com/x/relation/stat",
            mapOf("vmid" to vmid.toString()),
        )
        val json = BiliClient.getJson(url)
        val data = json.optJSONObject("data") ?: JSONObject()
        return RelationStat(
            following = data.optLong("following"),
            follower = data.optLong("follower"),
        )
    }

    suspend fun dynamicCount(mid: Long): Long {
        val safeMid = mid.takeIf { it > 0L } ?: return 0L
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/x/dynamic/feed/space/dyn_num",
                mapOf("uid_str" to safeMid.toString()),
            )
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        return json.optJSONObject("data")?.optLong("dyn_num", 0L)?.coerceAtLeast(0L) ?: 0L
    }

    /**
     * 获取UP主空间统计数据
     *
     * @param mid UP主ID
     * @return 视频播放量、文章阅读量、获赞数
     * @throws BiliApiException API调用失败时抛出
     */
    suspend fun spaceUpStat(mid: Long): SpaceUpStat {
        val safeMid = mid.takeIf { it > 0 } ?: error("mid required")
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/x/space/upstat",
                mapOf("mid" to safeMid.toString()),
            )
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        if (data.length() <= 0) error("space_upstat_empty")

        val archiveView =
            data.optJSONObject("archive")
                ?.optLong("view")
                ?.takeIf { it >= 0 }
                ?: 0L
        val articleView =
            data.optJSONObject("article")
                ?.optLong("view")
                ?.takeIf { it >= 0 }
        val likesAny = data.opt("likes")
        val likes =
            when (likesAny) {
                is Number -> likesAny.toLong().coerceAtLeast(0)
                is String -> likesAny.toLongOrNull()?.coerceAtLeast(0) ?: 0L
                else -> data.optLong("likes").coerceAtLeast(0)
            }

        return SpaceUpStat(
            archiveView = archiveView,
            articleView = articleView,
            likes = likes,
        )
    }

    /**
     * 获取直播分区列表
     *
     * @param force 是否强制刷新缓存
     * @return 直播父分区列表
     */
    suspend fun liveAreas(force: Boolean = false): List<LiveAreaParent> = LiveApi.liveAreas(force = force)

    /**
     * 获取直播推荐列表
     *
     * @param page 页码，默认1
     * @return 推荐直播间列表
     */
    suspend fun liveRecommend(page: Int = 1): List<LiveRoomCard> = LiveApi.liveRecommend(page = page)

    /**
     * 获取指定分区的直播间列表
     *
     * @param parentAreaId 父分区ID
     * @param areaId 子分区ID
     * @param page 页码，默认1
     * @param pageSize 每页大小，默认30
     * @param sortType 排序方式，默认online（在线人数）
     * @return 直播间列表
     */
    suspend fun liveAreaRooms(
        parentAreaId: Int,
        areaId: Int,
        page: Int = 1,
        pageSize: Int = 30,
        sortType: String = "online",
    ): List<LiveRoomCard> {
        return LiveApi.liveAreaRooms(
            parentAreaId = parentAreaId,
            areaId = areaId,
            page = page,
            pageSize = pageSize,
            sortType = sortType,
        )
    }

    /**
     * 获取关注的直播间列表
     *
     * @param page 页码，默认1
     * @param pageSize 每页大小，默认10
     * @return 关注直播间分页结果
     */
    suspend fun liveFollowing(page: Int = 1, pageSize: Int = 10): HasMorePage<LiveRoomCard> {
        return LiveApi.liveFollowing(page = page, pageSize = pageSize)
    }

    /**
     * 获取直播间详细信息
     *
     * @param roomId 房间ID
     * @return 直播间信息
     */
    suspend fun liveRoomInfo(roomId: Long): LiveRoomInfo = LiveApi.liveRoomInfo(roomId = roomId)

    /**
     * 执行进入直播间操作（用于记录访问记录）
     *
     * @param roomId 房间ID
     */
    suspend fun liveRoomEntryAction(roomId: Long) = LiveApi.liveRoomEntryAction(roomId = roomId)

    /**
     * 获取直播播放地址
     *
     * @param roomId 房间ID
     * @param qn 清晰度等级
     * @param highBitrateEnabled 是否开启高码率
     * @return 直播播放地址信息
     */
    suspend fun livePlayUrl(roomId: Long, qn: Int, highBitrateEnabled: Boolean): LivePlayUrl =
        LiveApi.livePlayUrl(roomId = roomId, qn = qn, highBitrateEnabled = highBitrateEnabled)

    /**
     * 获取直播弹幕服务器信息
     *
     * @param roomId 房间ID
     * @return 弹幕服务器信息
     */
    suspend fun liveDanmuInfo(roomId: Long): LiveDanmuInfo = LiveApi.liveDanmuInfo(roomId = roomId)

    /**
     * 获取直播 SC（Super Chat）消息列表
     *
     * @param roomId 直播间ID
     * @return SC 消息列表
     */
    suspend fun liveSuperChats(roomId: Long): List<LiveSuperChat> =
        LiveApi.liveSuperChats(roomId = roomId)

    suspend fun sendLiveDanmaku(
        roomId: Long,
        message: String,
    ) = LiveApi.sendLiveDanmaku(roomId = roomId, message = message)

    /**
     * 获取历史记录（游标分页）
     *
     * @param max 最大记录ID，用于分页
     * @param business 业务类型过滤（如archive、pgc、live）
     * @param viewAt 最后观看时间戳
     * @param ps 每页大小，默认24，范围1-30
     * @return 历史记录分页结果
     * @throws BiliApiException API调用失败时抛出
     */
    suspend fun historyCursor(
        max: Long = 0,
        business: String? = null,
        viewAt: Long = 0,
        ps: Int = 24,
    ): HistoryPage {
        val params = mutableMapOf(
            "max" to max.coerceAtLeast(0).toString(),
            "view_at" to viewAt.coerceAtLeast(0).toString(),
            "ps" to ps.coerceIn(1, 30).toString(),
        )
        if (!business.isNullOrBlank()) params["business"] = business
        WebCookieMaintainer.ensureWebFingerprintCookies()
        val url = BiliClient.withQuery("https://api.bilibili.com/x/web-interface/history/cursor", params)
        val json =
            BiliClient.getJson(
                url,
                headers = piliWebHeaders(targetUrl = url, includeCookie = true),
                noCookies = true,
            )
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        val cursorObj = data.optJSONObject("cursor")
        val cursor =
            cursorObj?.let {
                HistoryCursor(
                    max = it.optLong("max"),
                    business = it.optString("business", "").takeIf { s -> s.isNotBlank() },
                    viewAt = it.optLong("view_at"),
                )
            }
        val list = data.optJSONArray("list") ?: JSONArray()
        val items = withContext(Dispatchers.Default) { parseHistoryEntries(list) }
        AppLog.i("History", "cursor max=$max viewAt=$viewAt raw=${list.length()} parsed=${items.size} next=${cursor != null}")
        if (items.isEmpty() && max <= 0L) {
            runSuspendCatching { historyLegacyPage(ps = ps) }
                .onSuccess { legacy ->
                    if (legacy.items.isNotEmpty()) {
                        AppLog.i("History", "cursor empty, legacy fallback count=${legacy.items.size}")
                        return legacy
                    }
                }
                .onFailure { AppLog.w("History", "legacy fallback failed", it) }
        }
        return HistoryPage(items = items, cursor = cursor)
    }

    /** 新版游标接口异常/为空时的兼容回退。 */
    private suspend fun historyLegacyPage(ps: Int): HistoryPage {
        WebCookieMaintainer.ensureWebFingerprintCookies()
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/x/v2/history",
                mapOf(
                    "pn" to "1",
                    "ps" to ps.coerceIn(1, 30).toString(),
                ),
            )
        val json =
            BiliClient.getJson(
                url,
                headers = piliWebHeaders(targetUrl = url, includeCookie = true),
                noCookies = true,
            )
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val list = json.optJSONArray("data") ?: JSONArray()
        val items =
            withContext(Dispatchers.Default) {
                buildList {
                    for (i in 0 until list.length()) {
                        val obj = list.optJSONObject(i) ?: continue
                        parseLegacyHistoryEntry(obj)?.let(::add)
                    }
                }
            }
        return HistoryPage(items = items, cursor = null)
    }

    private fun parseLegacyHistoryEntry(obj: JSONObject): HistoryEntry? {
        val bvid = obj.optString("bvid", "").trim()
        val aid = obj.optLong("aid", 0L).takeIf { it > 0L }
        val cid = obj.optLong("cid", 0L).takeIf { it > 0L }
        if (bvid.isBlank() && aid == null) return null
        val durationSec = obj.optInt("duration", 0).coerceAtLeast(0)
        val rawProgress = obj.optLong("progress", 0L)
        val finished = rawProgress < 0 || (durationSec > 0 && rawProgress >= durationSec.toLong())
        val progressSec = rawProgress.takeIf { it > 0L && finished.not() }
        val owner = obj.optJSONObject("owner")
        val cover =
            obj.optString("pic", "").trim().takeIf { it.isNotBlank() }
                ?: obj.optString("cover", "").trim().takeIf { it.isNotBlank() }
                ?: ""
        val viewAt = obj.optLong("view_at", 0L).takeIf { it > 0L }
        val subtitle =
            listOfNotNull(
                viewAt?.let { Format.timeText(it) },
                obj.optString("tname", "").trim().takeIf { it.isNotBlank() },
            ).joinToString(" · ").takeIf { it.isNotBlank() }
        return HistoryEntry.Video(
            VideoCard(
                bvid = bvid,
                cid = cid,
                aid = aid,
                business = "archive",
                title = obj.optString("title", ""),
                coverUrl = cover,
                durationSec = durationSec,
                ownerName = owner?.optString("name", "").orEmpty(),
                ownerFace = owner?.optString("face", "").orEmpty().trim().takeIf { it.isNotBlank() },
                ownerMid = owner?.optLong("mid", 0L)?.takeIf { it > 0L },
                view = obj.optJSONObject("stat")?.optLong("view")?.takeIf { it > 0L },
                danmaku = obj.optJSONObject("stat")?.optLong("danmaku")?.takeIf { it > 0L },
                pubDate = null,
                progressSec = progressSec,
                progressFinished = finished,
                pubDateText = subtitle,
            ),
        )
    }

    /**
     * 解析历史记录条目列表
     *
     * @param list 历史记录JSON数组
     * @return 解析后的历史记录列表
     */
    private fun parseHistoryEntries(list: JSONArray): List<HistoryEntry> {
        val out = ArrayList<HistoryEntry>(list.length())
        for (i in 0 until list.length()) {
            val obj = list.optJSONObject(i) ?: continue
            val history = obj.optJSONObject("history") ?: JSONObject()
            val businessType = history.optString("business", "").trim().ifBlank { obj.optString("business", "").trim() }
            when {
                businessType == "live" -> parseHistoryLiveRoom(obj, history)?.let { out += HistoryEntry.Live(it) }
                else -> parseHistoryVideoCard(obj, history, businessType)?.let { out += HistoryEntry.Video(it) }
            }
        }
        return out
    }

    private fun parseHistoryVideoCard(
        obj: JSONObject,
        history: JSONObject,
        businessType: String,
    ): VideoCard? {
        val bvid = history.optString("bvid", "").trim()
        val aid = history.optLong("oid").takeIf { v -> v > 0 } ?: obj.optLong("aid").takeIf { v -> v > 0 }
        val cid = history.optLong("cid").takeIf { v -> v > 0 } ?: obj.optLong("cid").takeIf { v -> v > 0 }
        val epId = history.optLong("epid").takeIf { v -> v > 0 }
        val seasonId =
            if (businessType == "pgc") {
                obj.optLong("kid").takeIf { v -> v > 0 }
                    ?: parseBangumiRedirectUrl(obj.optString("uri", ""))?.seasonId
            } else {
                null
            }

        // 不同账号/接口版本下 history 字段可能不完整；只要有可播放标识就保留。
        if (bvid.isBlank() && aid == null && epId == null) return null

        val coverUrl =
            obj.optString("cover", "").takeIf { s -> s.isNotBlank() }
                ?: obj.optJSONArray("covers")?.optString(0)?.takeIf { s -> s.isNotBlank() }
                ?: ""

        val durationSec = obj.optInt("duration", 0).coerceAtLeast(0)
        val viewAtSec = obj.optLong("view_at").takeIf { v -> v > 0 }
        val rawProgressSec = obj.optLong("progress")
        val progressFinished = rawProgressSec < 0 || (durationSec > 0 && rawProgressSec >= durationSec.toLong())
        val progressSec = rawProgressSec.takeIf { v -> v > 0 && !progressFinished }
        val showTitle = obj.optString("show_title", "").trim().takeIf { s -> s.isNotBlank() }
        val badge = obj.optString("badge", "").trim().takeIf { s -> s.isNotBlank() }
        val subtitleParts = buildList {
            viewAtSec?.let { add(Format.timeText(it)) }
            badge?.let { add(it) }
            showTitle?.let { add(it) }
        }
        val subtitle = subtitleParts.joinToString(" · ").takeIf { s -> s.isNotBlank() }
        return VideoCard(
            bvid = bvid,
            cid = cid,
            aid = aid,
            epId = epId,
            seasonId = seasonId,
            business = businessType.takeIf { s -> s.isNotBlank() },
            title = obj.optString("title", ""),
            coverUrl = coverUrl,
            durationSec = durationSec,
            ownerName = obj.optString("author_name", ""),
            ownerFace = obj.optString("author_face").takeIf { s -> s.isNotBlank() },
            ownerMid =
                obj.optLong("author_mid").takeIf { v -> v > 0 }
                    ?: obj.optLong("mid").takeIf { v -> v > 0 },
            view = null,
            danmaku = null,
            pubDate = null,
            pubDateText = subtitle,
            progressSec = progressSec,
            progressFinished = progressFinished,
        )
    }

    private fun parseHistoryLiveRoom(
        obj: JSONObject,
        history: JSONObject,
    ): LiveRoomCard? {
        val roomId =
            history.optLong("oid").takeIf { v -> v > 0 }
                ?: obj.optLong("kid").takeIf { v -> v > 0 }
                ?: parseLiveRoomIdFromUrl(obj.optString("uri", ""))
                ?: return null
        val areaName = obj.optString("tag_name", "").trim().takeIf { s -> s.isNotBlank() }
        val liveStatus = obj.optInt("live_status", 0)
        val coverUrl =
            obj.optString("cover", "").trim().takeIf { it.isNotBlank() }
                ?: obj.optJSONArray("covers")?.optString(0)?.trim()?.takeIf { it.isNotBlank() }
                ?: ""
        return LiveRoomCard(
            roomId = roomId,
            uid =
                obj.optLong("author_mid").takeIf { v -> v > 0 }
                    ?: obj.optLong("mid").takeIf { v -> v > 0 }
                    ?: 0L,
            title = obj.optString("title", ""),
            uname = obj.optString("author_name", ""),
            coverUrl = coverUrl,
            faceUrl = obj.optString("author_face", "").trim().takeIf { it.isNotBlank() },
            online = 0L,
            isLive = liveStatus == 1,
            parentAreaId = null,
            parentAreaName = null,
            areaId = null,
            areaName = areaName,
            keyframe = null,
        )
    }

    private fun parseLiveRoomIdFromUrl(raw: String): Long? {
        val path = raw.substringBefore('?').substringBefore('#').trimEnd('/')
        return path.substringAfterLast('/', missingDelimiterValue = "").toLongOrNull()?.takeIf { it > 0 }
    }

    /**
     * 获取稍后再看列表
     *
     * @return 稍后再看视频列表
     */
    suspend fun toViewList(): List<VideoCard> = VideoApi.toViewList()

    /**
     * 添加视频到稍后再看
     *
     * @param bvid 视频BV号
     * @param aid 视频AV号
     */
    suspend fun toViewAdd(
        bvid: String? = null,
        aid: Long? = null,
    ) = VideoApi.toViewAdd(bvid = bvid, aid = aid)

    /**
     * 从稍后再看删除视频
     *
     * @param aid 视频AV号
     */
    suspend fun toViewDelete(aid: Long) = VideoApi.toViewDelete(aid = aid)

    /**
     * 删除历史记录
     *
     * @param kid 历史记录ID
     */
    suspend fun historyDelete(kid: String) = VideoApi.historyDelete(kid = kid)

    /**
     * 反馈不感兴趣的视频
     *
     * @param card 视频卡片
     */
    suspend fun videoFeedbackDislike(card: VideoCard) = VideoApi.feedbackDislike(card = card)

    /**
     * 获取用户喜欢的视频列表
     *
     * @param vmid 用户ID
     * @return 喜欢的视频列表
     */
    suspend fun spaceLikeVideoList(vmid: Long): List<VideoCard> = VideoApi.spaceLikeVideoList(vmid = vmid)

    /**
     * 删除收藏资源
     *
     * @param aid 视频AV号
     * @param mediaId 收藏夹ID
     */
    suspend fun favResourceDelete(
        aid: Long,
        mediaId: Long,
    ) = VideoApi.favResourceDeal(rid = aid, addMediaIds = emptyList(), delMediaIds = listOf(mediaId))

    /**
     * 获取收藏夹详情信息（用于补充封面）
     *
     * @param mediaId 收藏夹ID
     * @return 收藏夹信息，如果获取失败则返回null
     */
    private suspend fun favFolderInfo(mediaId: Long): FavFolder? {
        val url = BiliClient.withQuery(
            "https://api.bilibili.com/x/v3/fav/folder/info",
            mapOf("media_id" to mediaId.toString()),
        )
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) return null
        val data = json.optJSONObject("data") ?: return null
        return FavFolder(
            mediaId = data.optLong("id"),
            title = data.optString("title", ""),
            coverUrl = data.optString("cover").takeIf { it.isNotBlank() },
            mediaCount = data.optInt("media_count", 0),
        )
    }

    /**
     * 获取用户创建的收藏夹列表
     *
     * @param upMid 用户ID
     * @return 收藏夹列表
     * @throws BiliApiException API调用失败时抛出
     */
    suspend fun favFolders(upMid: Long): List<FavFolder> {
        val url = BiliClient.withQuery(
            "https://api.bilibili.com/x/v3/fav/folder/created/list-all",
            mapOf(
                "up_mid" to upMid.toString(),
                "type" to "2",
                "web_location" to "333.1387",
            ),
        )
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val list = json.optJSONObject("data")?.optJSONArray("list") ?: JSONArray()
        val folders = withContext(Dispatchers.Default) {
            val out = ArrayList<FavFolder>(list.length())
            for (i in 0 until list.length()) {
                val obj = list.optJSONObject(i) ?: continue
                val mediaId = obj.optLong("id").takeIf { it > 0 } ?: continue
                out.add(
                    FavFolder(
                        mediaId = mediaId,
                        title = obj.optString("title", ""),
                        coverUrl = obj.optString("cover").takeIf { it.isNotBlank() },
                        mediaCount = obj.optInt("media_count", 0),
                        attr = obj.optInt("attr", 0),
                    ),
                )
            }
            out
        }
        val missingIndices = folders.withIndex().filter { it.value.coverUrl.isNullOrBlank() }.map { it.index }
        if (missingIndices.isEmpty()) return folders

        val enriched = folders.toMutableList()
        for (idx in missingIndices) {
            val f = folders[idx]
            val info = runSuspendCatching { favFolderInfo(f.mediaId) }.getOrNull()
            if (info != null && !info.coverUrl.isNullOrBlank()) {
                enriched[idx] = f.copy(coverUrl = info.coverUrl)
            }
        }
        return enriched
    }

    /**
     * 我收藏 / 订阅的收藏夹（官方「我的收藏与订阅」）。
     *
     * 接口：/x/v3/fav/folder/collected/list，返回自己被别人收藏夹收录的条目，
     * 其中 collections 为订阅的合集，其余为收藏夹。
     */
    suspend fun favFoldersCollected(
        upMid: Long,
        pn: Int = 1,
        ps: Int = 20,
    ): BiliApi.HasMorePage<FavFolder> {
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/x/v3/fav/folder/collected/list",
                mapOf(
                    "up_mid" to upMid.toString(),
                    "rid" to "0",
                    "pn" to pn.coerceAtLeast(1).toString(),
                    "ps" to ps.coerceIn(1, 40).toString(),
                    "platform" to "web",
                    "web_location" to "333.1387",
                ),
            )
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val data = json.optJSONObject("data")
        val list = data?.optJSONArray("list") ?: JSONArray()
        val hasMore = data?.optBoolean("has_more", false) ?: false
        val total = data?.optInt("count", 0) ?: 0
        val out = withContext(Dispatchers.Default) {
            val acc = ArrayList<FavFolder>(list.length())
            for (i in 0 until list.length()) {
                val obj = list.optJSONObject(i) ?: continue
                val mediaId = obj.optLong("id").takeIf { it > 0 } ?: continue
                acc.add(
                    FavFolder(
                        mediaId = mediaId,
                        title = obj.optString("title", ""),
                        coverUrl = obj.optString("cover").takeIf { it.isNotBlank() },
                        mediaCount = obj.optInt("media_count", 0),
                        attr = null,
                    ),
                )
            }
            acc
        }
        return BiliApi.HasMorePage(items = out, page = pn.coerceAtLeast(1), hasMore = hasMore, total = total)
    }

    /**
     * 带收藏状态的收藏夹数据类
     *
     * @param mediaId 收藏夹ID
     * @param title 收藏夹名称
     * @param mediaCount 收藏数量
     * @param favState 是否已收藏指定资源
     */
    data class FavFolderWithState(
        val mediaId: Long,
        val title: String,
        val mediaCount: Int,
        val favState: Boolean,
    )

    /**
     * 获取用户收藏夹列表（包含指定资源的收藏状态）
     *
     * @param upMid 用户ID
     * @param rid 资源ID（视频AV号）
     * @return 收藏夹列表，包含指定资源的收藏状态
     * @throws BiliApiException API调用失败时抛出
     */
    suspend fun favFoldersWithState(upMid: Long, rid: Long): List<FavFolderWithState> {
        if (upMid <= 0L) error("fav_folders_with_state_invalid_up_mid")
        if (rid <= 0L) error("fav_folders_with_state_invalid_rid")
        val url = BiliClient.withQuery(
            "https://api.bilibili.com/x/v3/fav/folder/created/list-all",
            mapOf(
                "up_mid" to upMid.toString(),
                "type" to "2",
                "rid" to rid.toString(),
                "web_location" to "333.1387",
            ),
        )
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val list = json.optJSONObject("data")?.optJSONArray("list") ?: JSONArray()
        return withContext(Dispatchers.Default) {
            val out = ArrayList<FavFolderWithState>(list.length())
            for (i in 0 until list.length()) {
                val obj = list.optJSONObject(i) ?: continue
                val mediaId = obj.optLong("id").takeIf { it > 0 } ?: continue
                val favState = obj.optInt("fav_state", 0) == 1
                out.add(
                    FavFolderWithState(
                        mediaId = mediaId,
                        title = obj.optString("title", ""),
                        mediaCount = obj.optInt("media_count", 0),
                        favState = favState,
                    ),
                )
            }
            out
        }
    }

    /**
     * 处理收藏资源（添加/删除）
     *
     * @param rid 资源ID（视频AV号）
     * @param addMediaIds 要添加到的收藏夹ID列表
     * @param delMediaIds 要删除的收藏夹ID列表
     */
    suspend fun favResourceDeal(
        rid: Long,
        addMediaIds: List<Long>,
        delMediaIds: List<Long>,
    ) = VideoApi.favResourceDeal(rid = rid, addMediaIds = addMediaIds, delMediaIds = delMediaIds)

    /**
     * 查询视频是否已点赞
     *
     * @param bvid 视频BV号
     * @param aid 视频AV号
     * @return 是否已点赞
     */
    suspend fun archiveHasLike(
        bvid: String? = null,
        aid: Long? = null,
    ) = VideoApi.archiveHasLike(bvid = bvid, aid = aid)

    /**
     * 查询视频投币信息
     *
     * @param bvid 视频BV号
     * @param aid 视频AV号
     * @return 投币信息
     */
    suspend fun archiveCoins(
        bvid: String? = null,
        aid: Long? = null,
    ) = VideoApi.archiveCoins(bvid = bvid, aid = aid)

    /**
     * 查询视频是否已收藏
     *
     * @param bvid 视频BV号
     * @param aid 视频AV号
     * @return 是否已收藏
     */
    suspend fun archiveFavoured(
        bvid: String? = null,
        aid: Long? = null,
    ) = VideoApi.archiveFavoured(bvid = bvid, aid = aid)

    /**
     * 点赞/取消点赞视频
     *
     * @param bvid 视频BV号
     * @param aid 视频AV号
     * @param like true=点赞，false=取消点赞
     */
    suspend fun archiveLike(
        bvid: String? = null,
        aid: Long? = null,
        like: Boolean,
    ) = VideoApi.archiveLike(bvid = bvid, aid = aid, like = like)

    /**
     * 给视频投币
     *
     * @param bvid 视频BV号
     * @param aid 视频AV号
     * @param multiply 投币数量（1或2）
     * @param selectLike 是否同时点赞
     */
    suspend fun coinAdd(
        bvid: String? = null,
        aid: Long? = null,
        multiply: Int = 1,
        selectLike: Boolean = false,
    ) = VideoApi.coinAdd(bvid = bvid, aid = aid, multiply = multiply, selectLike = selectLike)

    /**
     * 获取收藏夹中的视频资源列表
     *
     * @param mediaId 收藏夹ID
     * @param pn 页码，默认1
     * @param ps 每页大小，默认20，范围1-20
     * @return 收藏视频分页结果
     * @throws BiliApiException API调用失败时抛出
     */
    suspend fun favFolderResources(
        mediaId: Long,
        pn: Int = 1,
        ps: Int = 20,
    ): HasMorePage<VideoCard> {
        val url = BiliClient.withQuery(
            "https://api.bilibili.com/x/v3/fav/resource/list",
            mapOf(
                "media_id" to mediaId.toString(),
                "pn" to pn.coerceAtLeast(1).toString(),
                "ps" to ps.coerceIn(1, 20).toString(),
                "platform" to "web",
            ),
        )
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        val medias = data.optJSONArray("medias") ?: JSONArray()
        val hasMore = data.optBoolean("has_more", false)
        val total = data.optJSONObject("info")?.optInt("media_count", 0) ?: 0
        val cards =
            withContext(Dispatchers.Default) {
                val out = ArrayList<VideoCard>(medias.length())
                for (i in 0 until medias.length()) {
                    val obj = medias.optJSONObject(i) ?: continue
                    val bvid = obj.optString("bvid", "").trim()
                    if (bvid.isBlank()) continue
                    val upper = obj.optJSONObject("upper") ?: JSONObject()
                    val cnt = obj.optJSONObject("cnt_info") ?: JSONObject()
                    val favTime = obj.optLong("fav_time").takeIf { it > 0 }
                    out.add(
                        VideoCard(
                            bvid = bvid,
                            cid = obj.optLong("cid").takeIf { it > 0 },
                            title = obj.optString("title", ""),
                            coverUrl = obj.optString("cover", ""),
                            durationSec = obj.optInt("duration", 0),
                            ownerName = upper.optString("name", ""),
                            ownerFace = upper.optString("face").takeIf { it.isNotBlank() },
                            ownerMid = upper.optLong("mid").takeIf { it > 0 },
                            view = cnt.optLong("play").takeIf { it > 0 },
                            danmaku = cnt.optLong("danmaku").takeIf { it > 0 },
                            pubDate = obj.optLong("pubdate").takeIf { it > 0 },
                            pubDateText = favTime?.let { "收藏于：${Format.timeText(it)}" },
                        ),
                    )
                }
                out
            }
        return HasMorePage(items = cards, page = pn.coerceAtLeast(1), hasMore = hasMore, total = total)
    }

    /**
     * 获取用户追番列表
     *
     * @param vmid 用户ID
     * @param type 类型：1=正在看，2=想看
     * @param pn 页码，默认1
     * @param ps 每页大小，默认15，范围1-30
     * @return 番剧分页结果
     * @throws BiliApiException API调用失败时抛出
     */
    suspend fun bangumiFollowList(
        vmid: Long,
        type: Int,
        pn: Int = 1,
        ps: Int = 15,
    ): PagedResult<BangumiSeason> {
        if (type != 1 && type != 2) error("invalid bangumi follow type=$type")
        val url = BiliClient.withQuery(
            "https://api.bilibili.com/x/space/bangumi/follow/list",
            mapOf(
                "vmid" to vmid.toString(),
                "type" to type.toString(),
                "pn" to pn.coerceAtLeast(1).toString(),
                "ps" to ps.coerceIn(1, 30).toString(),
            ),
        )
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        val list = data.optJSONArray("list") ?: JSONArray()
        val total = data.optInt("total", 0)
        val page = data.optInt("pn", pn)
        val pageSize = data.optInt("ps", ps)
        val pages = if (pageSize <= 0) 0 else ((total + pageSize - 1) / pageSize)
        val items =
            withContext(Dispatchers.Default) {
                val out = ArrayList<BangumiSeason>(list.length())
                for (i in 0 until list.length()) {
                    val obj = list.optJSONObject(i) ?: continue
                    val seasonId = obj.optLong("season_id").takeIf { it > 0 } ?: continue
                    val progressAny = obj.opt("progress")
                    val progressObj = progressAny as? JSONObject
                    val progressText =
                        when (progressAny) {
                            is JSONObject -> {
                                progressAny.optString("index_show").takeIf { it.isNotBlank() }
                                    ?: progressAny.optInt("last_ep_index").takeIf { it > 0 }?.let { "看到第${it}话" }
                            }
                            is String -> progressAny.takeIf { it.isNotBlank() }
                            else -> null
                        }
                    val progressLastEpId =
                        progressObj?.optLong("last_ep_id")?.takeIf { it > 0 }
                            ?: progressObj?.optLong("last_epid")?.takeIf { it > 0 }
                            ?: obj.optLong("last_ep_id").takeIf { it > 0 }
                    out.add(
                        BangumiSeason(
                            seasonId = seasonId,
                            seasonTypeName = obj.optString("season_type_name").takeIf { it.isNotBlank() },
                            title = obj.optString("title", ""),
                            coverUrl = obj.optString("cover").takeIf { it.isNotBlank() },
                            badge =
                                normalizeBadgeText(obj.optString("badge"))
                                    ?: normalizeBadgeText(obj.optJSONObject("badge_info")?.optString("text"))
                                    ?: normalizeBadgeText(obj.optJSONObject("badgeInfo")?.optString("text")),
                            badgeEp =
                                normalizeBadgeText(obj.optString("badge_ep"))
                                    ?: normalizeBadgeText(obj.optString("badgeEp"))
                                    ?: normalizeBadgeText(obj.optJSONObject("badge_ep_info")?.optString("text"))
                                    ?: normalizeBadgeText(obj.optJSONObject("badgeEpInfo")?.optString("text"))
                                    ?: obj.optJSONObject("new_ep")?.let { newEp ->
                                        normalizeBadgeText(newEp.optString("badge"))
                                            ?: normalizeBadgeText(newEp.optJSONObject("badge_info")?.optString("text"))
                                            ?: normalizeBadgeText(newEp.optJSONObject("badgeInfo")?.optString("text"))
                                    },
                            progressText = progressText,
                            totalCount = obj.optInt("total_count").takeIf { it > 0 },
                            isFinish = obj.optInt("is_finish", -1).takeIf { it >= 0 }?.let { it == 1 },
                            newestEpIndex = obj.optInt("newest_ep_index").takeIf { it > 0 },
                            lastEpIndex = obj.optInt("last_ep_index").takeIf { it > 0 },
                            lastEpId = progressLastEpId,
                        ),
                    )
                }
                out
            }
        return PagedResult(items = items, page = page, pages = pages, total = total)
    }

    /**
     * 获取番剧详情（通过seasonId）
     *
     * @param seasonId 番剧季ID
     * @return 番剧详情
     */
    suspend fun bangumiSeasonDetail(seasonId: Long): BangumiSeasonDetail {
        val safeSeasonId = seasonId.takeIf { it > 0L } ?: error("seasonId required")
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/pgc/view/web/season",
                mapOf("season_id" to safeSeasonId.toString()),
            )
        return bangumiSeasonDetailInner(url = url, seasonId = safeSeasonId, epId = null)
    }

    /**
     * 获取番剧详情（通过epId）
     *
     * @param epId 剧集ID
     * @return 番剧详情
     */
    suspend fun bangumiSeasonDetailByEpId(epId: Long): BangumiSeasonDetail {
        val safeEpId = epId.takeIf { it > 0L } ?: error("epId required")
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/pgc/view/web/season",
                mapOf("ep_id" to safeEpId.toString()),
            )
        return bangumiSeasonDetailInner(url = url, seasonId = null, epId = safeEpId)
    }

    /**
     * 关注番剧
     *
     * @param seasonId 番剧季ID
     * @return 关注操作结果
     */
    /**
     * 把本地弹幕偏好同步到 B 站账号（web 端个人弹幕配置）
     *
     * 对应 POST /x/v2/dm/web/config。只同步语义明确的字段：
     * 开关、各类型屏蔽、智能云屏蔽、透明度、显示区域；
     * 速度与字号在客户端使用自定义档位，与 web 的 0.4~1.6 倍率不同，故不参与同步。
     *
     * @return 服务端提示（可能为空）
     */
    suspend fun danmakuWebConfigSync(
        enabled: Boolean,
        allowScroll: Boolean,
        allowTop: Boolean,
        allowBottom: Boolean,
        allowColor: Boolean,
        allowSpecial: Boolean,
        aiEnabled: Boolean,
        aiLevel: Int,
        opacity: Float,
        area: Float,
    ): String? {
        WebCookieMaintainer.ensureWebFingerprintCookies()
        WebCookieMaintainer.ensureBuvidActiveOncePerDay()
        val csrf = BiliClient.cookies.getCookieValue("bili_jct").orEmpty().trim()
        if (csrf.isBlank()) throw BiliApiException(apiCode = -111, apiMessage = "missing_csrf")

        val dmArea =
            when {
                area >= 1f -> "100"
                area >= 0.75f -> "75"
                area >= 0.5f -> "50"
                area >= 0.25f -> "25"
                else -> "0"
            }
        val url = "https://api.bilibili.com/x/v2/dm/web/config"
        val form =
            linkedMapOf(
                "dm_switch" to enabled.toString(),
                "blockscroll" to allowScroll.toString(),
                "blocktop" to allowTop.toString(),
                "blockbottom" to allowBottom.toString(),
                "blockcolor" to allowColor.toString(),
                "blockspecial" to allowSpecial.toString(),
                "ai_switch" to aiEnabled.toString(),
                "ai_level" to aiLevel.coerceIn(0, 10).toString(),
                "opacity" to opacity.coerceIn(0.05f, 1f).toString(),
                "dmarea" to dmArea,
                "csrf" to csrf,
            )
        val json =
            BiliClient.postFormJson(
                url,
                form = form,
                headers = piliWebHeaders(targetUrl = url, includeCookie = true),
                noCookies = true,
            )
        val code = json.optInt("code", 0)
        if (code != 0) {
            throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
        }
        return json.optString("message", "").trim().takeIf { it.isNotBlank() && it != "0" }
    }

    /**
     * 查询某月存在历史弹幕的日期
     *
     * @param month YYYY-MM
     * @return 形如 2020-01-21 的日期列表，无弹幕时为空
     */
    suspend fun danmakuHistoryDates(
        cid: Long,
        month: String,
    ): List<String> {
        val safeCid = cid.takeIf { it > 0L } ?: error("cid required")
        val safeMonth = month.trim().takeIf { Regex("\\d{4}-\\d{2}").matches(it) } ?: error("month required YYYY-MM")
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/x/v2/dm/history/index",
                mapOf(
                    "type" to "1",
                    "oid" to safeCid.toString(),
                    "month" to safeMonth,
                ),
            )
        val json = BiliClient.getJson(url, headers = piliWebHeaders(targetUrl = url, includeCookie = true))
        val code = json.optInt("code", 0)
        if (code != 0) {
            throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
        }
        val arr = json.optJSONArray("data") ?: return emptyList()
        return withContext(Dispatchers.Default) {
            (0 until arr.length()).mapNotNull { index ->
                arr.optString(index, "").trim().takeIf { it.isNotBlank() }
            }
        }
    }

    /**
     * 弹幕点赞 / 取消点赞
     *
     * 对应 /x/v2/dm/thumbup/add：op=1 点赞、op=2 取消点赞，需要 csrf（bili_jct）。
     * 服务端常见业务码：36106 弹幕已删除、36805 该视频禁止点赞、65004 未点赞过、65006 已赞过。
     */
    suspend fun danmakuThumbup(
        cid: Long,
        dmid: Long,
        like: Boolean,
    ) {
        val safeCid = cid.takeIf { it > 0L } ?: error("cid required")
        val safeDmid = dmid.takeIf { it > 0L } ?: error("dmid required")

        WebCookieMaintainer.ensureWebFingerprintCookies()
        WebCookieMaintainer.ensureBuvidActiveOncePerDay()
        val csrf = BiliClient.cookies.getCookieValue("bili_jct").orEmpty().trim()
        if (csrf.isBlank()) throw BiliApiException(apiCode = -111, apiMessage = "missing_csrf")

        val url = "https://api.bilibili.com/x/v2/dm/thumbup/add"
        val form =
            mapOf(
                "dmid" to safeDmid.toString(),
                "oid" to safeCid.toString(),
                "op" to if (like) "1" else "2",
                "platform" to "android",
                "csrf" to csrf,
            )
        val json =
            BiliClient.postFormJson(
                url,
                form = form,
                headers = piliWebHeaders(targetUrl = url, includeCookie = true),
                noCookies = true,
            )
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
    }

    /**
     * 提交番剧/影视评分（1..10）
     *
     * 走 web 端同一套写接口约定：POST 表单 season_id + score + csrf（bili_jct）。
     * 说明：该端点无法从 bilibili-API-collect 复核（上游仓库已清空），
     * 若线上行为变化，只需调整这里的 URL 与表单字段，调用方无需改动。
     *
     * @return 服务端返回的提示文案（可能为空）
     */
    suspend fun seasonScoreSubmit(seasonId: Long, score: Int): String? {
        val safeSeasonId = seasonId.takeIf { it > 0L } ?: error("seasonId required")
        val safeScore = score.coerceIn(1, 10)

        WebCookieMaintainer.ensureWebFingerprintCookies()
        WebCookieMaintainer.ensureBuvidActiveOncePerDay()
        val csrf = BiliClient.cookies.getCookieValue("bili_jct").orEmpty().trim()
        if (csrf.isBlank()) throw BiliApiException(apiCode = -111, apiMessage = "missing_csrf")

        val url = "https://api.bilibili.com/pgc/web/season/score"
        val form =
            mapOf(
                "season_id" to safeSeasonId.toString(),
                "score" to safeScore.toString(),
                "csrf" to csrf,
            )
        val json =
            BiliClient.postFormJson(
                url,
                form = form,
                headers = piliWebHeaders(targetUrl = url, includeCookie = true),
                noCookies = true,
            )
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        return json.optJSONObject("result")?.optString("toast")?.trim()?.takeIf { it.isNotBlank() }
    }

    suspend fun pgcFollowAdd(seasonId: Long): PgcFollowActionResult {
        return pgcFollowAction(
            url = "https://api.bilibili.com/pgc/web/follow/add",
            seasonId = seasonId,
        )
    }

    /**
     * 取消关注番剧
     *
     * @param seasonId 番剧季ID
     * @return 取消关注操作结果
     */
    suspend fun pgcFollowDel(seasonId: Long): PgcFollowActionResult {
        return pgcFollowAction(
            url = "https://api.bilibili.com/pgc/web/follow/del",
            seasonId = seasonId,
        )
    }

    /**
     * 执行PGC关注/取消关注操作
     *
     * @param url 操作API地址
     * @param seasonId 番剧季ID
     * @return 操作结果
     * @throws BiliApiException API调用失败时抛出
     */
    private suspend fun pgcFollowAction(
        url: String,
        seasonId: Long,
    ): PgcFollowActionResult {
        val safeSeasonId = seasonId.takeIf { it > 0L } ?: error("seasonId required")

        WebCookieMaintainer.ensureWebFingerprintCookies()
        WebCookieMaintainer.ensureBuvidActiveOncePerDay()
        val csrf = BiliClient.cookies.getCookieValue("bili_jct").orEmpty().trim()
        if (csrf.isBlank()) throw BiliApiException(apiCode = -111, apiMessage = "missing_csrf")

        val form =
            mapOf(
                "season_id" to safeSeasonId.toString(),
                "csrf" to csrf,
            )
        val json =
            BiliClient.postFormJson(
                url,
                form = form,
                headers = piliWebHeaders(targetUrl = url, includeCookie = true),
                noCookies = true,
            )
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }

        val result = json.optJSONObject("result") ?: JSONObject()
        val status = result.optInt("status", -1).takeIf { it >= 0 }
        val toast = result.optString("toast", "").trim().takeIf { it.isNotBlank() }
        return PgcFollowActionResult(status = status, toast = toast)
    }

    private suspend fun bangumiSeasonDetailInner(
        url: String,
        seasonId: Long?,
        epId: Long?,
    ): BangumiSeasonDetail {
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val result = json.optJSONObject("result") ?: JSONObject()
        val progressLastEpId =
            result.optJSONObject("user_status")?.optJSONObject("progress")?.optLong("last_ep_id")?.takeIf { it > 0 }
                ?: result.optJSONObject("user_status")?.optLong("progress")?.takeIf { it > 0 }
                ?: result.optJSONObject("progress")?.optLong("last_ep_id")?.takeIf { it > 0 }
                ?: result.optLong("last_ep_id").takeIf { it > 0 }
        val ratingScore = result.optJSONObject("rating")?.optDouble("score")?.takeIf { it > 0 }
        val stat = result.optJSONObject("stat") ?: JSONObject()
        val views = stat.optLong("views").takeIf { it > 0 } ?: stat.optLong("view").takeIf { it > 0 }
        val danmaku = stat.optLong("danmakus").takeIf { it > 0 } ?: stat.optLong("danmaku").takeIf { it > 0 }
        val episodes = result.optJSONArray("episodes") ?: JSONArray()
        val sections = result.optJSONArray("section") ?: JSONArray()
        val parsed =
            withContext(Dispatchers.Default) {
                val seen = HashSet<Long>(episodes.length() * 3 + 64)

                fun parseEpisode(ep: JSONObject): BangumiEpisode? {
                    val parsedEpId = ep.optLong("id").takeIf { it > 0 } ?: ep.optLong("ep_id").takeIf { it > 0 } ?: return null
                    val badge =
                        normalizeBadgeText(ep.optString("badge"))
                            ?: normalizeBadgeText(ep.optJSONObject("badge_info")?.optString("text"))
                            ?: normalizeBadgeText(ep.optJSONObject("badgeInfo")?.optString("text"))
                    return BangumiEpisode(
                        epId = parsedEpId,
                        aid = ep.optLong("aid").takeIf { it > 0 } ?: ep.optLong("avid").takeIf { it > 0 },
                        cid = ep.optLong("cid").takeIf { it > 0 },
                        bvid = ep.optString("bvid").takeIf { it.isNotBlank() },
                        title = ep.optString("title", ""),
                        longTitle = ep.optString("long_title", ""),
                        coverUrl = ep.optString("cover").takeIf { it.isNotBlank() },
                        badge = badge,
                    )
                }

                val mainEpisodes = ArrayList<BangumiEpisode>(episodes.length())
                val extraEpisodesFromRoot = ArrayList<BangumiEpisode>(32)
                for (i in 0 until episodes.length()) {
                    val ep = episodes.optJSONObject(i) ?: continue
                    val parsedEpisode = parseEpisode(ep) ?: continue
                    if (isPgcMainEpisodeFromSeasonEpisodes(ep = ep, normalizedBadge = parsedEpisode.badge)) {
                        if (!seen.add(parsedEpisode.epId)) continue
                        mainEpisodes.add(parsedEpisode)
                    } else {
                        extraEpisodesFromRoot.add(parsedEpisode)
                    }
                }

                val extraSections = ArrayList<BangumiEpisodeSection>(sections.length() + 1)
                for (i in 0 until sections.length()) {
                    val section = sections.optJSONObject(i) ?: continue
                    val sectionTitle = section.optString("title", "").trim()
                    val sectionEpisodes = section.optJSONArray("episodes") ?: continue
                    val parsedEpisodes = ArrayList<BangumiEpisode>(sectionEpisodes.length())
                    for (j in 0 until sectionEpisodes.length()) {
                        val ep = sectionEpisodes.optJSONObject(j) ?: continue
                        val parsedEpisode = parseEpisode(ep) ?: continue
                        if (!seen.add(parsedEpisode.epId)) continue
                        parsedEpisodes.add(parsedEpisode)
                    }
                    if (parsedEpisodes.isEmpty()) {
                        continue
                    }
                    extraSections.add(
                        BangumiEpisodeSection(
                            title = sectionTitle,
                            episodes = parsedEpisodes,
                        ),
                    )
                }

                val rootOnlyExtras = ArrayList<BangumiEpisode>(extraEpisodesFromRoot.size)
                for (episode in extraEpisodesFromRoot) {
                    if (!seen.add(episode.epId)) continue
                    rootOnlyExtras.add(episode)
                }
                if (rootOnlyExtras.isNotEmpty()) {
                    extraSections.add(
                        BangumiEpisodeSection(
                            title = "其他内容",
                            episodes = rootOnlyExtras,
                        ),
                    )
                }

                mainEpisodes to extraSections
            }

        val userProgress = result.optJSONObject("user_status")?.optJSONObject("progress") ?: JSONObject()
        val rawUserLastEpId = userProgress.optLong("last_ep_id", -1L).takeIf { it > 0 }
        val rawUserLastEpid = userProgress.optLong("last_epid", -1L).takeIf { it > 0 }
        val rawUserLastTime = userProgress.optLong("last_time", -1L).takeIf { it > 0 }
        val rawUserLastEpIndex =
            userProgress.optInt("last_ep_index", -1).takeIf { it > 0 }
                ?: userProgress.optString("last_ep_index", "").trim().toIntOrNull()?.takeIf { it > 0 }
        val rawProgressLastEpId = result.optJSONObject("progress")?.optLong("last_ep_id", -1L)?.takeIf { it > 0 }
        val rawResultLastEpId = result.optLong("last_ep_id", -1L).takeIf { it > 0 }
        AppLog.i(
            TAG,
            "CONTINUE_DEBUG seasonDetail seasonId=${seasonId ?: -1L} epId=${epId ?: -1L} sess=${BiliClient.cookies.hasSessData()} " +
                "user_progress.last_ep_id=${rawUserLastEpId ?: -1L} user_progress.last_epid=${rawUserLastEpid ?: -1L} " +
                "user_progress.last_ep_index=${rawUserLastEpIndex ?: -1} user_progress.last_time=${rawUserLastTime ?: -1L} " +
                "result.progress.last_ep_id=${rawProgressLastEpId ?: -1L} result.last_ep_id=${rawResultLastEpId ?: -1L} " +
                "parsed=$progressLastEpId episodes=${parsed.first.size} extra=${parsed.second.sumOf { it.episodes.size }}",
        )
        val resolvedSeasonId = result.optLong("season_id").takeIf { it > 0 } ?: seasonId ?: 0L
        val userStatus = result.optJSONObject("user_status") ?: JSONObject()
        val follow = userStatus.optInt("follow", -1).takeIf { it >= 0 }
        val followStatus = userStatus.optInt("follow_status", -1).takeIf { it >= 0 }
        val isFollowed =
            when {
                follow == 1 -> true
                follow == 0 -> false
                followStatus != null -> followStatus > 0
                else -> null
            }
        return BangumiSeasonDetail(
            seasonId = resolvedSeasonId,
            title = result.optString("title", result.optString("season_title", "")),
            coverUrl = result.optString("cover").takeIf { it.isNotBlank() },
            subtitle = result.optString("subtitle").takeIf { it.isNotBlank() },
            evaluate = result.optString("evaluate").takeIf { it.isNotBlank() },
            ratingScore = ratingScore,
            views = views,
            danmaku = danmaku,
            episodes = parsed.first,
            extraSections = parsed.second,
            progressLastEpId = progressLastEpId,
            progressLastTimeSec = rawUserLastTime,
            isFollowed = isFollowed,
        )
    }

    private fun pgcSeasonTypeName(type: Int): String? {
        return when (type) {
            1 -> "番剧"
            2 -> "电影"
            3 -> "纪录片"
            4 -> "国创"
            5 -> "电视剧"
            7 -> "综艺"
            else -> null
        }
    }

    private fun normalizeBadgeText(raw: String?): String? {
        val s = raw?.trim().orEmpty()
        if (s.isBlank()) return null
        if (s == "0") return null
        if (s.equals("null", ignoreCase = true)) return null
        return s
    }

    internal fun isPgcMainEpisodeFromSeasonEpisodes(
        ep: JSONObject,
        normalizedBadge: String? = null,
    ): Boolean {
        val sectionType = parseOptionalInt(ep.opt("section_type"))
        if (sectionType != null && sectionType != 0) return false

        val texts =
            buildList {
                add(normalizeBadgeText(normalizedBadge))
                add(normalizeBadgeText(ep.optJSONObject("badge_info")?.optString("text")))
                add(normalizeBadgeText(ep.optJSONObject("badgeInfo")?.optString("text")))
                add(ep.optString("show_title"))
                add(ep.optString("share_copy"))
            }
        return texts.none(::looksLikePgcExtraByText)
    }

    private fun parseOptionalInt(raw: Any?): Int? {
        return when (raw) {
            null,
            JSONObject.NULL,
            -> null
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull()
            else -> null
        }
    }

    private fun looksLikePgcExtraByText(raw: String?): Boolean {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return false
        if (text.contains("预告")) return true
        if (text.contains("花絮")) return true
        if (text.contains("番外")) return true
        if (text.contains("幕后")) return true
        if (text.uppercase(Locale.ROOT).contains("PV")) return true
        return false
    }

    private fun parsePgcScoreText(any: Any?): String? {
        return when (any) {
            is Number -> any.toDouble().takeIf { it > 0 }?.let { String.format(Locale.getDefault(), "%.1f", it) }
            is String ->
                any
                    .trim()
                    .trimEnd('分')
                    .takeIf { it.isNotBlank() }
                    ?.toDoubleOrNull()
                    ?.takeIf { it > 0 }
                    ?.let { String.format(Locale.getDefault(), "%.1f", it) }
            else -> null
        }
    }

    private fun parsePgcPageToBangumiSeasons(json: JSONObject): CursorPage<BangumiSeason> {
        val result = json.optJSONObject("result") ?: JSONObject()
        val hasNext = result.optInt("has_next", 0) == 1
        val nextCursor = result.optString("next_cursor").trim().takeIf { it.isNotBlank() }
        val modules = result.optJSONArray("modules") ?: JSONArray()

        val items =
            run {
                val out = ArrayList<BangumiSeason>(128)
                val seen = HashSet<Long>(256)
                for (i in 0 until modules.length()) {
                    val module = modules.optJSONObject(i) ?: continue
                    val list = module.optJSONArray("items") ?: continue
                    for (j in 0 until list.length()) {
                        val obj = list.optJSONObject(j) ?: continue
                        val seasonId = obj.optLong("season_id").takeIf { it > 0 } ?: continue
                        if (!seen.add(seasonId)) continue

                        val title = obj.optString("title", "").trim()
                        val cover = obj.optString("cover").trim().takeIf { it.isNotBlank() }
                        val seasonType = obj.optInt("season_type", 0).takeIf { it > 0 }
                        val typeName = seasonType?.let(::pgcSeasonTypeName)
                        val badge =
                            normalizeBadgeText(obj.optString("badge"))
                                ?: normalizeBadgeText(obj.optJSONObject("badge_info")?.optString("text"))
                                ?: normalizeBadgeText(obj.optJSONObject("badgeInfo")?.optString("text"))

                        val scoreText = parsePgcScoreText(obj.opt("score"))
                        val newEpIndexShow =
                            obj.optJSONObject("new_ep")
                                ?.optString("index_show")
                                ?.trim()
                                ?.takeIf { it.isNotBlank() }
                        val desc = obj.optString("desc").trim().takeIf { it.isNotBlank() }
                        val styles = obj.optString("season_styles").trim().takeIf { it.isNotBlank() }

                        val progressText =
                            buildList {
                                scoreText?.let { add("${it}分") }
                                newEpIndexShow?.let { add(it) }
                                if (newEpIndexShow == null) {
                                    desc?.let { add(it) }
                                }
                                if (newEpIndexShow == null && desc == null) {
                                    styles?.let { add(it) }
                                }
                            }.joinToString(" · ").takeIf { it.isNotBlank() }

                        out.add(
                            BangumiSeason(
                                seasonId = seasonId,
                                seasonTypeName = typeName,
                                title = title,
                                coverUrl = cover,
                                badge = badge,
                                badgeEp = null,
                                progressText = progressText,
                                totalCount = null,
                                lastEpIndex = null,
                                lastEpId = null,
                                newestEpIndex = null,
                                isFinish = null,
                            ),
                        )
                    }
                }
                out
            }

        return CursorPage(items = items, hasNext = hasNext, nextCursor = nextCursor)
    }

    private fun parsePgcPcBangumiTabToBangumiSeasons(data: JSONObject): CursorPage<BangumiSeason> {
        val hasNext = data.optInt("has_next", 0) == 1
        val nextCursor = data.optString("next_cursor", "").trim().takeIf { it.isNotBlank() && hasNext }
        val modules = data.optJSONArray("modules") ?: JSONArray()

        val items =
            run {
                val out = ArrayList<BangumiSeason>(128)
                val seen = HashSet<Long>(256)
                for (i in 0 until modules.length()) {
                    val module = modules.optJSONObject(i) ?: continue
                    val moduleTitle = module.optString("title", "").trim()
                    if (!moduleTitle.contains("猜你喜欢")) continue
                    val list = module.optJSONArray("items") ?: continue
                    for (j in 0 until list.length()) {
                        val obj = list.optJSONObject(j) ?: continue
                        val seasonId = obj.optLong("season_id").takeIf { it > 0 } ?: continue
                        if (!seen.add(seasonId)) continue
                        val title = obj.optString("title", "").trim()
                        if (title.isBlank()) continue

                        val cover = obj.optString("cover", "").trim().takeIf { it.isNotBlank() }
                        val seasonType = obj.optInt("season_type", 0).takeIf { it > 0 }
                        val typeName = seasonType?.let(::pgcSeasonTypeName)
                        val badge = normalizeBadgeText(obj.optJSONObject("badge_info")?.optString("text"))
                        val badgeEp = normalizeBadgeText(obj.optJSONObject("bottom_right_badge")?.optString("text"))
                        val newEpIndexShow = obj.optJSONObject("new_ep")?.optString("index_show", "")?.trim().takeIf { !it.isNullOrBlank() }
                        val followView = obj.optJSONObject("stat")?.optString("follow_view", "")?.trim().takeIf { !it.isNullOrBlank() }
                        val desc = obj.optString("desc", "").trim().takeIf { it.isNotBlank() }
                        val subTitle = obj.optString("sub_title", "").trim().takeIf { it.isNotBlank() }
                        val progressText = badgeEp ?: newEpIndexShow ?: followView ?: desc ?: subTitle

                        out.add(
                            BangumiSeason(
                                seasonId = seasonId,
                                seasonTypeName = typeName,
                                title = title,
                                coverUrl = cover,
                                badge = badge,
                                badgeEp = badgeEp,
                                progressText = progressText,
                                totalCount = null,
                                lastEpIndex = null,
                                lastEpId = null,
                                newestEpIndex = null,
                                isFinish = null,
                            ),
                        )
                    }
                }
                out
            }

        return CursorPage(items = items, hasNext = hasNext, nextCursor = nextCursor)
    }

    data class PgcIndexPage(
        val items: List<BangumiSeason>,
        val page: Int,
        val hasNext: Boolean,
        val total: Int,
    )

    /**
     * PGC 索引（番剧/影视筛选）
     *
     * 参数与 web 端番剧索引页一致，未选条件统一传 -1。
     * 说明：该端点同样无法从 bilibili-API-collect 复核，解析全部走宽松读取，
     * 字段或参数变化时只需调整本方法。
     *
     * @param seasonType 1=番剧 2=电影 3=纪录片 4=国创 5=电视剧 7=综艺
     * @param order 排序：0=默认 2=更新 3=评分 4=开播时间
     * @param year 年份，-1 表示不限
     * @param isFinish -1=不限 1=完结 0=连载
     */
    suspend fun pgcSeasonIndex(
        seasonType: Int,
        order: Int = 0,
        /** 地区：-1 全部、2 日本、3 美国、逗号串表示「其他」。 */
        area: String = "-1",
        /** 版本类型：-1 全部、1 正片、2 电影、3 其他。 */
        seasonVersion: String = "-1",
        /** 完结状态：-1 全部、1 完结、0 连载。 */
        isFinish: String = "-1",
        /** 版权：-1 全部、3 独家、逗号串表示「其他」。 */
        copyright: String = "-1",
        /** 付费类型：-1 全部、1 免费、逗号串表示付费 / 大会员。 */
        seasonStatus: String = "-1",
        /** 配音：-1 全部、1 原声、2 中文配音。 */
        spokenLanguageType: String = "-1",
        /** 季度：-1 全部、1/4/7/10。 */
        seasonMonth: String = "-1",
        /** 风格：-1 全部或 10010/10011/10012/10013/10102 等。 */
        styleId: String = "-1",
        /** 年份：-1 全部，或区间格式 `[2024,2025)`。 */
        year: String = "-1",
        page: Int = 1,
        pageSize: Int = 20,
    ): PgcIndexPage {
        val safePage = page.coerceAtLeast(1)
        val params =
            linkedMapOf(
                "season_type" to seasonType.toString(),
                // type=1 与 st=1 是必需的：缺少任一个服务端都会返回 code=-400（实测）。
                "type" to "1",
                "st" to "1",
                "sort" to "0",
                "page" to safePage.toString(),
                "season_version" to seasonVersion,
                "spoken_language_type" to spokenLanguageType,
                "area" to area,
                "is_finish" to isFinish,
                "copyright" to copyright,
                "season_status" to seasonStatus,
                "season_month" to seasonMonth,
                "style_id" to styleId,
                "year" to year,
                "order" to order.toString(),
                "pagesize" to pageSize.toString(),
            )
        val url = BiliClient.withQuery("https://api.bilibili.com/pgc/season/index/result", params)
        val json = BiliClient.getJson(url, headers = mapOf("Referer" to "https://www.bilibili.com/"))
        val code = json.optInt("code", 0)
        if (code != 0) {
            throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
        }
        val result = json.optJSONObject("result") ?: json.optJSONObject("data") ?: JSONObject()
        val list = result.optJSONArray("list") ?: result.optJSONArray("data") ?: JSONArray()
        val total = result.optInt("total", 0)
        val items =
            withContext(Dispatchers.Default) {
                val out = ArrayList<BangumiSeason>(list.length())
                val seen = HashSet<Long>()
                for (i in 0 until list.length()) {
                    val obj = list.optJSONObject(i) ?: continue
                    val seasonId = obj.optLong("season_id", 0L).takeIf { it > 0L } ?: continue
                    if (!seen.add(seasonId)) continue
                    val title = obj.optString("title", "").trim()
                    if (title.isBlank()) continue
                    out.add(
                        BangumiSeason(
                            seasonId = seasonId,
                            seasonTypeName = obj.optInt("season_type", 0).takeIf { it > 0 }?.let(::pgcSeasonTypeName),
                            title = title,
                            coverUrl = obj.optString("cover", "").trim().takeIf { it.isNotBlank() },
                            badge = normalizeBadgeText(obj.optString("index_show").ifBlank { obj.optString("badge") }),
                            badgeEp = normalizeBadgeText(obj.optString("order")),
                            progressText =
                                obj.optString("index_show", "").trim().takeIf { it.isNotBlank() }
                                    ?: obj.optString("desc", "").trim().takeIf { it.isNotBlank() },
                            totalCount = null,
                            lastEpIndex = null,
                            lastEpId = null,
                            newestEpIndex = null,
                            isFinish = obj.optInt("is_finish", -1).takeIf { it >= 0 }?.let { it == 1 },
                        ),
                    )
                }
                out
            }
        val hasNext = items.isNotEmpty() && (total <= 0 || safePage * pageSize < total)
        return PgcIndexPage(items = items, page = safePage, hasNext = hasNext, total = total)
    }

    data class AiSummary(
        /** 0=有摘要 1=无摘要 -1=不支持（敏感内容等） */
        val statusCode: Int,
        val summary: String?,
        val outline: List<Pair<String, String>>,
    )

    /**
     * 视频 AI 摘要（B 站"AI 小助手"总结）
     *
     * 对老视频、无字幕视频、敏感内容会返回无摘要或不支持，调用方必须允许整块隐藏。
     */
    suspend fun videoAiSummary(
        bvid: String? = null,
        aid: Long? = null,
        cid: Long,
        upMid: Long,
    ): AiSummary? {
        val safeCid = cid.takeIf { it > 0L } ?: return null
        val params = linkedMapOf("cid" to safeCid.toString())
        bvid?.trim()?.takeIf { it.isNotBlank() }?.let { params["bvid"] = it }
        aid?.takeIf { it > 0L }?.let { params["aid"] = it.toString() }
        upMid.takeIf { it > 0L }?.let { params["up_mid"] = it.toString() }
        if (!params.containsKey("bvid") && !params.containsKey("aid")) return null

        val url = BiliClient.withQuery("https://api.bilibili.com/x/web-interface/view/conclusion/get", params)
        return try {
            val json = BiliClient.getJson(url, headers = piliWebHeaders(targetUrl = url, includeCookie = true))
            if (json.optInt("code", 0) != 0) return null
            val data = json.optJSONObject("data") ?: return null
            val model = data.optJSONObject("model")
            val statusCode = model?.optInt("result_type", data.optInt("code", -1)) ?: data.optInt("code", -1)
            val summary = model?.optString("summary", "")?.trim()?.takeIf { it.isNotBlank() }
            val outlineRaw = model?.optJSONArray("outline") ?: data.optJSONArray("outline")
            val outline = ArrayList<Pair<String, String>>()
            if (outlineRaw != null) {
                for (i in 0 until outlineRaw.length()) {
                    val o = outlineRaw.optJSONObject(i) ?: continue
                    val title = o.optString("title", "").trim()
                    if (title.isBlank()) continue
                    val points =
                        o.optJSONArray("part_outline")?.let { arr ->
                            (0 until arr.length()).mapNotNull { idx ->
                                arr.optJSONObject(idx)?.optString("content", "")?.trim()?.takeIf { it.isNotBlank() }
                            }
                        }.orEmpty()
                    outline.add(title to points.joinToString("；"))
                }
            }
            if (summary == null && outline.isEmpty()) null else AiSummary(statusCode, summary, outline)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            AppLog.w(TAG, "ai summary failed cid=$safeCid", t)
            null
        }
    }

    /** 索引页的单个筛选组（field + 可选项）。 */
    data class PgcIndexFilter(
        val field: String,
        val name: String,
        /** keyword 为服务端要求的值（可能是区间或逗号串），label 为展示文案。 */
        val values: List<Pair<String, String>>,
    )

    /**
     * 获取 PGC 索引页的筛选项定义（官方筛选项的唯一来源）。
     *
     * `/pgc/season/index/condition?season_type=1&type=1&st=1` 返回 field/name/values，
     * 其中 year 是区间格式（如 `[2024,2025)`）、area 的「其他」是逗号串，
     * 因此筛选值统一按字符串透传，不做数值假设。
     */
    suspend fun pgcSeasonIndexCondition(
        seasonType: Int = 1,
    ): List<PgcIndexFilter> {
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/pgc/season/index/condition",
                linkedMapOf(
                    "season_type" to seasonType.toString(),
                    "type" to "1",
                    "st" to "1",
                ),
            )
        val json = BiliClient.getJson(url, headers = piliWebHeaders(targetUrl = url, includeCookie = true))
        if (json.optInt("code", 0) != 0) return emptyList()
        val filters = json.optJSONObject("data")?.optJSONArray("filter") ?: return emptyList()
        return withContext(Dispatchers.Default) {
            val out = ArrayList<PgcIndexFilter>(filters.length())
            for (i in 0 until filters.length()) {
                val f = filters.optJSONObject(i) ?: continue
                val field = f.optString("field", "").trim()
                if (field.isBlank()) continue
                val vals = f.optJSONArray("values") ?: continue
                val values = ArrayList<Pair<String, String>>(vals.length())
                for (j in 0 until vals.length()) {
                    val v = vals.optJSONObject(j) ?: continue
                    val keyword = v.optString("keyword", "").trim()
                    val label = v.optString("name", "").trim()
                    if (keyword.isBlank() || label.isBlank()) continue
                    values.add(keyword to label)
                }
                if (values.isEmpty()) continue
                out.add(PgcIndexFilter(field = field, name = f.optString("name", field).trim(), values = values))
            }
            out
        }
    }

    /**
     * 番剧排行榜
     *
     * `GET /pgc/season/rank/list?season_type=1&day_type=3`，返回 100 条带名次的条目。
     * 注：`st`（分类榜）参数实测无效，始终返回综合榜，因此这里只暴露 day_type。
     *
     * @param seasonType 1=番剧 2=电影 4=国创
     * @param dayType 1=日榜 3=三日榜 7=周榜
     */
    suspend fun bangumiRank(
        seasonType: Int = 1,
        dayType: Int = 3,
    ): List<BangumiSeason> {
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/pgc/season/rank/list",
                mapOf(
                    "season_type" to seasonType.toString(),
                    "day_type" to dayType.toString(),
                ),
            )
        val json = BiliClient.getJson(url, headers = piliWebHeaders(targetUrl = url, includeCookie = true))
        val code = json.optInt("code", 0)
        if (code != 0) {
            throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
        }
        val list = json.optJSONObject("data")?.optJSONArray("list") ?: return emptyList()
        return withContext(Dispatchers.Default) {
            val out = ArrayList<BangumiSeason>(list.length())
            for (i in 0 until list.length()) {
                val obj = list.optJSONObject(i) ?: continue
                val seasonId = obj.optLong("season_id", 0L).takeIf { it > 0L } ?: continue
                val title = obj.optString("title", "").trim()
                if (title.isBlank()) continue
                val statText =
                    obj.optJSONObject("stat")?.let { stat ->
                        listOfNotNull(
                            stat.optString("views", "").trim().takeIf { it.isNotBlank() },
                            stat.optString("follow", "").trim().takeIf { it.isNotBlank() },
                        ).joinToString(" · ").takeIf { it.isNotBlank() }
                    } ?: obj.optJSONObject("icon_font")?.optString("text", "")?.trim()?.takeIf { it.isNotBlank() }
                out.add(
                    BangumiSeason(
                        seasonId = seasonId,
                        seasonTypeName = null,
                        title = title,
                        coverUrl = obj.optString("cover", "").trim().takeIf { it.isNotBlank() },
                        badge = normalizeBadgeText(obj.optString("badge")),
                        badgeEp = null,
                        progressText = obj.optString("desc", "").trim().takeIf { it.isNotBlank() },
                        totalCount = null,
                        lastEpIndex = null,
                        lastEpId = null,
                        newestEpIndex = null,
                        isFinish = null,
                        rank = obj.optInt("rank", 0).takeIf { it > 0 },
                        statText = statText,
                    ),
                )
            }
            out
        }
    }

    /**
     * 番剧/影视时间表
     *
     * @param types 1=番剧 3=电影 4=国创
     * @param before 向前天数 [0,7]
     * @param after 向后天数 [0,7]
     */
    suspend fun bangumiTimeline(
        types: Int = 1,
        before: Int = 0,
        after: Int = 6,
    ): List<TimelineDay> {
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/pgc/web/timeline",
                mapOf(
                    "types" to types.toString(),
                    "before" to before.coerceIn(0, 7).toString(),
                    "after" to after.coerceIn(0, 7).toString(),
                ),
            )
        val json = BiliClient.getJson(url, headers = piliWebHeaders(targetUrl = url, includeCookie = true))
        val code = json.optInt("code", 0)
        if (code != 0) {
            throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
        }
        val arr = json.optJSONArray("result") ?: return emptyList()
        return withContext(Dispatchers.Default) {
            val out = ArrayList<TimelineDay>(arr.length())
            for (i in 0 until arr.length()) {
                val day = arr.optJSONObject(i) ?: continue
                val episodesRaw = day.optJSONArray("episodes")
                val episodes = ArrayList<TimelineEpisode>(episodesRaw?.length() ?: 0)
                if (episodesRaw != null) {
                    for (j in 0 until episodesRaw.length()) {
                        val e = episodesRaw.optJSONObject(j) ?: continue
                        val seasonId = e.optLong("season_id", 0L).takeIf { it > 0L } ?: continue
                        val title = e.optString("title", "").trim()
                        if (title.isBlank()) continue
                        episodes.add(
                            TimelineEpisode(
                                seasonId = seasonId,
                                title = title,
                                pubIndex = e.optString("pub_index", "").trim().takeIf { it.isNotBlank() },
                                coverUrl =
                                    e.optString("cover", "").trim().takeIf { it.isNotBlank() }
                                        ?: e.optString("square_cover", "").trim().takeIf { it.isNotBlank() },
                                pubTime = e.optString("pub_time", "").trim().takeIf { it.isNotBlank() },
                                pubTs = e.optLong("pub_ts", 0L).takeIf { it > 0L },
                                published = e.optInt("published", 0) != 0,
                                delay = e.optInt("delay", 0) != 0,
                                delayIndex = e.optString("delay_index", "").trim().takeIf { it.isNotBlank() },
                                delayReason = e.optString("delay_reason", "").trim().takeIf { it.isNotBlank() },
                                plays = e.optString("plays", "").trim().takeIf { it.isNotBlank() },
                                follows = e.optString("follows", "").trim().takeIf { it.isNotBlank() },
                            ),
                        )
                    }
                }
                out.add(
                    TimelineDay(
                        date = day.optString("date", "").trim(),
                        dateTs = day.optLong("date_ts", 0L).takeIf { it > 0L },
                        dayOfWeek = day.optInt("day_of_week", 0),
                        isToday = day.optInt("is_today", 0) != 0,
                        episodes = episodes,
                    ),
                )
            }
            out
        }
    }

    suspend fun pgcBangumiPage(cursor: String? = null, build: Int = PGC_PAGE_BUILD_DEFAULT): CursorPage<BangumiSeason> {
        val safeCursor = cursor?.trim()?.takeIf { it.isNotBlank() } ?: "0"
        val params = LinkedHashMap<String, String>(4)
        params["mobi_app"] = PGC_PAGE_MOBI_APP_DEFAULT
        params["build"] = build.toString()
        params["is_refresh"] = "0"
        params["cursor"] = safeCursor
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/pgc/page/pc/bangumi/tab",
                params,
            )
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        return withContext(Dispatchers.Default) { parsePgcPcBangumiTabToBangumiSeasons(data) }
    }

    suspend fun pgcCinemaTabPage(cursor: String? = null, build: Int = PGC_PAGE_BUILD_DEFAULT): CursorPage<BangumiSeason> {
        val params = LinkedHashMap<String, String>(4)
        params["mobi_app"] = PGC_PAGE_MOBI_APP_DEFAULT
        params["build"] = build.toString()
        cursor?.trim()?.takeIf { it.isNotBlank() }?.let { params["cursor"] = it }
        val url = BiliClient.withQuery("https://api.bilibili.com/pgc/page/cinema/tab", params)
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        return withContext(Dispatchers.Default) { parsePgcPageToBangumiSeasons(json) }
    }

    suspend fun recommend(
        freshIdx: Int = 1,
        ps: Int = 20,
        fetchRow: Int = 1,
    ): List<VideoCard> =
        VideoApiGateway
            .recommend(VideoRecommendRequest(freshIdx = freshIdx, ps = ps, fetchRow = fetchRow))
            .items

    suspend fun popular(pn: Int = 1, ps: Int = 20): List<VideoCard> = popularPage(pn = pn, ps = ps).items

    suspend fun popularPage(
        pn: Int = 1,
        ps: Int = 20,
    ): HasMorePage<VideoCard> =
        VideoApiGateway
            .popular(VideoPopularRequest(pn = pn, ps = ps))
            .toHasMorePage()

    suspend fun regionRank(rid: Int, pn: Int = 1, ps: Int = 20): List<VideoCard> =
        regionRankPage(rid = rid, pn = pn, ps = ps).items

    suspend fun regionRankPage(
        rid: Int,
        pn: Int = 1,
        ps: Int = 20,
    ): HasMorePage<VideoCard> =
        VideoApiGateway
            .regionRank(VideoRegionRankRequest(rid = rid, pn = pn, ps = ps))
            .toHasMorePage()

    suspend fun dynamicTag(
        rid: Int,
        tagId: Long,
        pn: Int = 1,
        ps: Int = 20,
    ): HasMorePage<VideoCard> =
        VideoApiGateway
            .dynamicTag(VideoDynamicTagRequest(rid = rid, tagId = tagId, pn = pn, ps = ps))
            .toHasMorePage()

    suspend fun videoDetail(bvid: String): VideoDetail =
        VideoApiGateway.detail(VideoDetailRequest(bvid = bvid))

    suspend fun videoDetail(aid: Long): VideoDetail =
        VideoApiGateway.detail(VideoDetailRequest(aid = aid))

    suspend fun viewTags(
        bvid: String? = null,
        aid: Long? = null,
        cid: Long? = null,
    ): List<VideoTag> =
        VideoApiGateway
            .tags(VideoTagsRequest(bvid = bvid, aid = aid, cid = cid))
            .tags

    suspend fun commentPage(
        type: Int,
        oid: Long,
        sort: Int = 1,
        pn: Int = 1,
        ps: Int = 20,
        noHot: Int = 1,
    ): JSONObject = VideoApi.commentPage(type = type, oid = oid, sort = sort, pn = pn, ps = ps, noHot = noHot)

    suspend fun commentRepliesPage(
        type: Int,
        oid: Long,
        rootRpid: Long,
        pn: Int = 1,
        ps: Int = 20,
    ): JSONObject = VideoApi.commentRepliesPage(type = type, oid = oid, rootRpid = rootRpid, pn = pn, ps = ps)

    suspend fun addVideoComment(
        oid: Long,
        message: String,
        root: Long? = null,
        parent: Long? = null,
    ): JSONObject = VideoApi.addComment(oid = oid, message = message, root = root, parent = parent)

    suspend fun likeVideoComment(oid: Long, rpid: Long): JSONObject =
        VideoApi.likeComment(oid = oid, rpid = rpid)

    suspend fun dislikeVideoComment(oid: Long, rpid: Long): JSONObject =
        VideoApi.dislikeComment(oid = oid, rpid = rpid)

    suspend fun sendVideoDanmaku(
        cid: Long,
        aid: Long?,
        bvid: String?,
        message: String,
        progressMs: Long,
    ): JSONObject = VideoApi.sendDanmaku(cid = cid, aid = aid, bvid = bvid, message = message, progressMs = progressMs)

    suspend fun archiveRelated(bvid: String, aid: Long? = null): List<VideoCard> =
        VideoApiGateway
            .archiveRelated(ArchiveRelatedRequest(bvid = bvid, aid = aid))
            .items

    suspend fun ugcSeasonArchives(
        mid: Long,
        seasonId: Long,
        pageNum: Int = 1,
        pageSize: Int = 200,
        sortReverse: Boolean = false,
    ): UgcSeasonArchivesPage =
        VideoApiGateway.ugcSeasonArchives(
            UgcSeasonArchivesRequest(
                mid = mid,
                seasonId = seasonId,
                pageNum = pageNum,
                pageSize = pageSize,
                sortReverse = sortReverse,
            ),
        )

    suspend fun collectionSections(
        mid: Long,
        pageNum: Int = 1,
        pageSize: Int = 20,
    ): VideoCollectionSectionsPage =
        VideoApiGateway.collectionSections(
            VideoCollectionSectionsRequest(
                mid = mid,
                pageNum = pageNum,
                pageSize = pageSize,
            ),
        )

    suspend fun seriesArchives(
        mid: Long,
        seriesId: Long,
        pageNum: Int = 1,
        pageSize: Int = 20,
        sort: String = "desc",
        onlyNormal: Boolean = true,
    ): VideoCardPage<VideoSeriesArchivesRequest> =
        VideoApiGateway.seriesArchives(
            VideoSeriesArchivesRequest(
                mid = mid,
                seriesId = seriesId,
                pageNum = pageNum,
                pageSize = pageSize,
                sort = sort,
                onlyNormal = onlyNormal,
            ),
        )

    suspend fun videoOnlineStatus(bvid: String, cid: Long): VideoOnlineStatus =
        VideoApiGateway.onlineStatus(VideoOnlineStatusRequest(bvid = bvid, cid = cid))

    suspend fun playUrl(request: VideoPlayRequest): VideoPlayStream = VideoApiGateway.playUrl(request)

    suspend fun videoPlayerInfo(bvid: String, cid: Long): VideoPlayerInfo =
        VideoApiGateway.playerInfo(VideoPlayerInfoRequest(bvid = bvid, cid = cid))

    suspend fun dmViewSubtitles(aid: Long, cid: Long): List<VideoSubtitle> =
        blbl.cat3399.core.api.video.app.DmViewGrpcApi.subtitles(aid = aid, cid = cid)

    suspend fun historyReport(aid: Long, cid: Long, progressSec: Long, platform: String = "android") =
        VideoApi.historyReport(aid = aid, cid = cid, progressSec = progressSec, platform = platform)

    suspend fun webHeartbeat(
        aid: Long? = null,
        bvid: String? = null,
        cid: Long? = null,
        epId: Long? = null,
        seasonId: Long? = null,
        playedTimeSec: Long,
        type: Int,
        subType: Int? = null,
        playType: Int = 0,
    ) = VideoApi.webHeartbeat(
        aid = aid,
        bvid = bvid,
        cid = cid,
        epId = epId,
        seasonId = seasonId,
        playedTimeSec = playedTimeSec,
        type = type,
        subType = subType,
        playType = playType,
    )

    suspend fun dmSeg(cid: Long, segmentIndex: Int): List<Danmaku> = VideoApi.dmSeg(cid = cid, segmentIndex = segmentIndex)

    suspend fun dmWebView(cid: Long, aid: Long? = null): DanmakuWebView = VideoApi.dmWebView(cid = cid, aid = aid)

    suspend fun dmFilterUser(forceRefresh: Boolean = false): DanmakuUserFilter = VideoApi.dmFilterUser(forceRefresh = forceRefresh)

    internal fun isChargingArc(
        isChargingArc: Boolean,
        elecArcType: Int,
        badgeText: String?,
    ): Boolean {
        if (isChargingArc) return true
        if (elecArcType > 0) return true
        val text = badgeText?.trim().orEmpty()
        if (text.isBlank()) return false
        return text.contains("充电")
    }

    private fun parseSpaceArcSearchVideoCards(arr: JSONArray): List<VideoCard> {
        val out = ArrayList<VideoCard>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val bvid = obj.optString("bvid", "").trim()
            if (bvid.isBlank()) continue

            val aid = obj.optLong("aid").takeIf { it > 0 }
            val cid = obj.optLong("cid").takeIf { it > 0 }
            val title = obj.optString("title", "")
            val cover = obj.optString("pic", obj.optString("cover", "")).trim()
            val durationText = obj.optString("length", obj.optString("duration", "0:00"))
            val isChargingArc =
                isChargingArc(
                    isChargingArc = obj.optBoolean("is_charging_arc", false),
                    elecArcType = obj.optInt("elec_arc_type", 0),
                    badgeText = null,
                )
            val play =
                obj.optLong("play").takeIf { it > 0 }
                    ?: obj.optString("play").trim().toLongOrNull()?.takeIf { it > 0 }
            val danmaku =
                obj.optLong("video_review").takeIf { it > 0 }
                    ?: obj.optString("video_review").trim().toLongOrNull()?.takeIf { it > 0 }
            val created =
                obj.optLong("created").takeIf { it > 0 }
                    ?: obj.optLong("pubdate").takeIf { it > 0 }

            out.add(
                VideoCard(
                    bvid = bvid,
                    cid = cid,
                    aid = aid,
                    title = title,
                    coverUrl = cover,
                    durationSec = parseDuration(durationText),
                    ownerName = obj.optString("author", ""),
                    ownerFace = null,
                    ownerMid = obj.optLong("mid").takeIf { it > 0 },
                    view = play,
                    danmaku = danmaku,
                    pubDate = created,
                    pubDateText = null,
                    isChargingArc = isChargingArc,
                    trackId = obj.optString("track_id", obj.optString("trackid", "")).trim().takeIf { it.isNotBlank() },
                ),
            )
        }
        return out
    }

    internal fun parseDuration(durationText: String): Int {
        val parts = durationText.split(":")
        if (parts.isEmpty()) return 0
        return try {
            when (parts.size) {
                3 -> parts[0].toInt() * 3600 + parts[1].toInt() * 60 + parts[2].toInt()
                2 -> parts[0].toInt() * 60 + parts[1].toInt()
                else -> parts[0].toInt()
            }
        } catch (_: Throwable) {
            0
        }
    }

    private fun parseCountText(text: String): Long? {
        val s = text.trim()
        if (s.isBlank()) return null
        val multiplier = when {
            s.contains("亿") -> 100_000_000L
            s.contains("万") -> 10_000L
            else -> 1L
        }
        val numText = s.replace(Regex("[^0-9.]"), "")
        if (numText.isBlank()) return null
        val value = numText.toDoubleOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null
        return (value * multiplier).roundToLong()
    }

    suspend fun followings(
        vmid: Long,
        pn: Int = 1,
        ps: Int = 20,
        order: String = AppPrefs.FOLLOWING_LIST_ORDER_FOLLOW_TIME,
    ): List<Following> {
        return followingsPage(vmid = vmid, pn = pn, ps = ps, order = order).items
    }

    suspend fun followingsPage(
        vmid: Long,
        pn: Int = 1,
        ps: Int = 50,
        order: String = AppPrefs.FOLLOWING_LIST_ORDER_FOLLOW_TIME,
    ): HasMorePage<Following> {
        val normalizedOrder =
            when (order.trim()) {
                AppPrefs.FOLLOWING_LIST_ORDER_RECENT_VISIT -> AppPrefs.FOLLOWING_LIST_ORDER_RECENT_VISIT
                else -> AppPrefs.FOLLOWING_LIST_ORDER_FOLLOW_TIME
            }
        val query =
            linkedMapOf(
                "vmid" to vmid.toString(),
                "pn" to pn.coerceAtLeast(1).toString(),
                "ps" to ps.coerceIn(1, 50).toString(),
            )
        if (normalizedOrder == AppPrefs.FOLLOWING_LIST_ORDER_RECENT_VISIT) {
            query["order_type"] = "attention"
        }
        val url = BiliClient.withQuery(
            "https://api.bilibili.com/x/relation/followings",
            query,
        )
        val json = BiliClient.getJson(
            url,
            headers = mapOf(
                "Referer" to "https://www.bilibili.com/",
            ),
        )
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }

        val data = json.optJSONObject("data") ?: JSONObject()
        val list = data.optJSONArray("list") ?: JSONArray()
        val total = data.optInt("total", 0)
        val page = pn.coerceAtLeast(1)
        val pageSize = ps.coerceIn(1, 50)
        return withContext(Dispatchers.Default) {
            val out = ArrayList<Following>(list.length())
            for (i in 0 until list.length()) {
                val obj = list.optJSONObject(i) ?: continue
                out.add(
                    Following(
                        mid = obj.optLong("mid"),
                        name = obj.optString("uname", ""),
                        avatarUrl = obj.optString("face").takeIf { it.isNotBlank() },
                        sign = obj.optString("sign").trim().takeIf { it.isNotBlank() },
                    ),
                )
            }
            AppLog.d(TAG, "followings vmid=$vmid page=$page size=${out.size} total=$total order=$normalizedOrder")
            HasMorePage(
                items = out,
                page = page,
                hasMore = out.isNotEmpty() && page * pageSize < total,
                total = total,
            )
        }
    }

    data class FollowingTag(
        val tagId: Long,
        val name: String,
        val count: Int,
    )

    suspend fun followingTags(): List<FollowingTag> {
        val url = "https://api.bilibili.com/x/relation/tags"
        val json = BiliClient.getJson(url, headers = mapOf("Referer" to "https://www.bilibili.com/"))
        val code = json.optInt("code", 0)
        if (code != 0) throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
        val list = json.optJSONArray("data") ?: return emptyList()
        return withContext(Dispatchers.Default) {
            buildList {
                for (index in 0 until list.length()) {
                    val obj = list.optJSONObject(index) ?: continue
                    add(
                        FollowingTag(
                            tagId = obj.optLong("tagid", Long.MIN_VALUE),
                            name = obj.optString("name", "").trim(),
                            count = obj.optInt("count", 0),
                        ),
                    )
                }
            }
        }
    }

    private fun requireCsrfForRelation(): String {
        val csrf = BiliClient.cookies.getCookieValue("bili_jct").orEmpty().trim()
        if (csrf.isBlank()) throw BiliApiException(apiCode = -111, apiMessage = "missing_csrf")
        return csrf
    }

    private suspend fun postRelationTag(path: String, form: Map<String, String>) {
        val json = BiliClient.postFormJson("https://api.bilibili.com$path", form)
        val code = json.optInt("code", 0)
        if (code != 0) {
            throw BiliApiException(
                apiCode = code,
                apiMessage = json.optString("message", json.optString("msg", "")),
            )
        }
    }

    suspend fun createFollowingTag(name: String) {
        val safe = name.trim()
        if (safe.isBlank()) return
        postRelationTag(
            path = "/x/relation/tag/create",
            form = mapOf("tag" to safe, "csrf" to requireCsrfForRelation()),
        )
    }

    suspend fun renameFollowingTag(tagId: Long, name: String) {
        val safe = name.trim()
        if (tagId <= 0L || safe.isBlank()) return
        postRelationTag(
            path = "/x/relation/tag/update",
            form = mapOf("tagid" to tagId.toString(), "name" to safe, "csrf" to requireCsrfForRelation()),
        )
    }

    suspend fun deleteFollowingTag(tagId: Long) {
        if (tagId <= 0L) return
        postRelationTag(
            path = "/x/relation/tag/del",
            form = mapOf("tagid" to tagId.toString(), "csrf" to requireCsrfForRelation()),
        )
    }

    suspend fun followingsByTagPage(
        tagId: Long,
        pn: Int = 1,
        ps: Int = 50,
    ): HasMorePage<Following> {
        val page = pn.coerceAtLeast(1)
        val pageSize = ps.coerceIn(1, 50)
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/x/relation/tag",
                linkedMapOf(
                    "tagid" to tagId.toString(),
                    "pn" to page.toString(),
                    "ps" to pageSize.toString(),
                ),
            )
        val json = BiliClient.getJson(url, headers = mapOf("Referer" to "https://www.bilibili.com/"))
        val code = json.optInt("code", 0)
        if (code != 0) throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
        val list = json.optJSONArray("data") ?: JSONArray()
        return withContext(Dispatchers.Default) {
            val out = ArrayList<Following>(list.length())
            for (i in 0 until list.length()) {
                val obj = list.optJSONObject(i) ?: continue
                out.add(
                    Following(
                        mid = obj.optLong("mid"),
                        name = obj.optString("uname", ""),
                        avatarUrl = obj.optString("face").takeIf { it.isNotBlank() },
                        sign = obj.optString("sign").trim().takeIf { it.isNotBlank() },
                    ),
                )
            }
            HasMorePage(items = out, page = page, hasMore = out.size >= pageSize, total = out.size)
        }
    }

    suspend fun followersPage(
        vmid: Long,
        pn: Int = 1,
        ps: Int = 50,
    ): HasMorePage<Following> {
        val safeVmid = vmid.takeIf { it > 0L } ?: throw BiliApiException(apiCode = -400, apiMessage = "missing_vmid")
        val page = pn.coerceAtLeast(1)
        val pageSize = ps.coerceIn(1, 50)
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/x/relation/fans",
                linkedMapOf(
                    "vmid" to safeVmid.toString(),
                    "pn" to page.toString(),
                    "ps" to pageSize.toString(),
                ),
            )
        val json = BiliClient.getJson(url, headers = mapOf("Referer" to "https://www.bilibili.com/"))
        val code = json.optInt("code", 0)
        if (code != 0) throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
        val data = json.optJSONObject("data") ?: JSONObject()
        val list = data.optJSONArray("list") ?: JSONArray()
        val total = data.optInt("total", 0)
        return withContext(Dispatchers.Default) {
            val out = ArrayList<Following>(list.length())
            for (i in 0 until list.length()) {
                val obj = list.optJSONObject(i) ?: continue
                out.add(
                    Following(
                        mid = obj.optLong("mid"),
                        name = obj.optString("uname", ""),
                        avatarUrl = obj.optString("face").takeIf { it.isNotBlank() },
                        sign = obj.optString("sign").trim().takeIf { it.isNotBlank() },
                    ),
                )
            }
            AppLog.d(TAG, "followers vmid=$safeVmid page=$page size=${out.size} total=$total")
            HasMorePage(items = out, page = page, hasMore = out.isNotEmpty() && page * pageSize < total, total = total)
        }
    }

    data class DynamicPage(
        val items: List<VideoCard>,
        val nextOffset: String?,
    )

    enum class DynamicArticleFeedMode {
        ALL,
        NON_VIDEO,
        ARTICLE,
        DRAW,
        FORWARD,
    }

    /** Unified dynamic-feed article/opus card model. */
    data class DynamicArticleCard(
        val id: Long,
        val title: String,
        val summary: String?,
        val coverUrl: String?,
        val authorName: String,
        val authorFace: String?,
        val authorMid: Long?,
        val publishTime: Long?,
        val likeCount: Long?,
        val commentCount: Long?,
        val jumpUrl: String,
        val bvid: String? = null,
        val aid: Long? = null,
        val commentOid: Long? = null,
        val commentType: Int? = null,
        /** 图文动态的多图列表（官方九宫格渲染用），视频类为空。 */
        val imageUrls: List<String> = emptyList(),
        /** 转发数，官方卡片底部展示。 */
        val forwardCount: Long? = null,
        /** 是否为转发动态（官方会在正文前加「转发」标识）。 */
        val isForward: Boolean = false,
        /** 转发动态的原作者昵称。 */
        val forwardAuthor: String? = null,
        /** 转发动态的原正文。 */
        val forwardText: String? = null,
        /** 转发动态的原配图。 */
        val forwardImages: List<String> = emptyList(),
        /** 视频类动态的播放量（角标展示）。 */
        val viewCount: Long? = null,
        /** 视频类动态的时长秒数（角标展示）。 */
        val durationSec: Int? = null,
        /** 转发内容为视频动态时的视频信息，用于卡片封面角标与点击跳转。 */
        val forwardBvid: String? = null,
        val forwardAid: Long? = null,
        val forwardCoverUrl: String? = null,
        val forwardDurationSec: Int? = null,
        val forwardViewCount: Long? = null,
    )

    data class DynamicArticlePage(
        val items: List<DynamicArticleCard>,
        val nextOffset: String?,
    )

    data class DynamicContentBlock(
        val kind: String,
        val text: String? = null,
        val imageUrls: List<String> = emptyList(),
        val bold: Boolean = false,
        val align: Int = 0,
    )

    data class DynamicForwardDetail(
        val authorName: String,
        val authorFace: String?,
        val title: String?,
        val text: String?,
        val imageUrls: List<String> = emptyList(),
        val contentBlocks: List<DynamicContentBlock> = emptyList(),
        /** 转发内容若为视频动态，这里带出视频信息，用于卡片角标与点击跳转。 */
        val bvid: String? = null,
        val aid: Long? = null,
        val coverUrl: String? = null,
        val durationSec: Int? = null,
        val viewCount: Long? = null,
    )

    data class DynamicDetail(
        val id: Long,
        val type: String,
        val title: String,
        val text: String?,
        val authorName: String,
        val authorFace: String?,
        val pubTime: String?,
        val imageUrls: List<String>,
        val bvid: String?,
        val videoTitle: String?,
        val videoDuration: String?,
        val videoPlay: String?,
        val videoDanmaku: String?,
        val likeCount: Long?,
        val commentCount: Long?,
        val contentBlocks: List<DynamicContentBlock> = emptyList(),
        val forward: DynamicForwardDetail? = null,
        val commentOid: Long? = null,
        val commentType: Int? = null,
    )

    private data class DynamicFeedPage(
        val cards: List<VideoCard>,
        val articles: List<DynamicArticleCard>,
        val nextOffset: String?,
        val hasMore: Boolean,
        val rawItemCount: Int,
    )

    /** 解析 "01:23" 或 "1:02:03" 形式的时长文本。 */
    private fun parseDurationText(text: String): Int? {
        val raw = text.trim()
        if (raw.isBlank()) return null
        val parts = raw.split(":").mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }

    /** 把视频投稿类动态映射成动态卡片，供空间页动态流统一展示。 */
    private fun VideoCard.toDynamicArticleCard(): DynamicArticleCard? {
        if (bvid.isBlank()) return null
        return DynamicArticleCard(
            id = aid ?: bvid.hashCode().toLong(),
            title = title,
            summary = null,
            coverUrl = coverUrl.takeIf { it.isNotBlank() },
            authorName = ownerName,
            authorFace = ownerFace,
            authorMid = ownerMid,
            publishTime = pubDate,
            likeCount = null,
            commentCount = null,
            jumpUrl = "https://www.bilibili.com/video/$bvid",
            bvid = bvid,
            aid = aid,
            commentOid = aid,
            commentType = 1,
            imageUrls = listOfNotNull(coverUrl.takeIf { it.isNotBlank() }),
            viewCount = view,
            durationSec = durationSec.takeIf { it > 0 },
        )
    }

    private fun parseBvidFromJumpUrl(jumpUrl: String?): String? {
        if (jumpUrl.isNullOrBlank()) return null
        return BV_REGEX.find(jumpUrl)?.value
    }

    private fun avToBv(aid: Long): String? {
        if (aid <= 0) return null
        val x = (aid xor BV_XOR) + BV_ADD
        val out = "BV1  4 1 7  ".toCharArray()
        var pow = 1L
        for (i in 0 until 6) {
            val idx = ((x / pow) % 58L).toInt()
            out[BV_POS[i]] = BV_TABLE[idx]
            pow *= 58L
        }
        return String(out)
    }

    private fun parseDynamicVideoCards(items: JSONArray): List<VideoCard> {
        val cards = ArrayList<VideoCard>()
        for (i in 0 until items.length()) {
            val it = items.optJSONObject(i) ?: continue
            val trackId = it.optString("track_id", it.optString("trackid", "")).trim().takeIf { value -> value.isNotBlank() }
            val modules = it.optJSONObject("modules") ?: continue
            val moduleDynamic = modules.optJSONObject("module_dynamic") ?: continue
            val major = moduleDynamic.optJSONObject("major") ?: continue

            val author = modules.optJSONObject("module_author")
            val ownerName = author?.optString("name", "") ?: ""
            val ownerFace = author?.optString("face")?.takeIf { it.isNotBlank() }
            val ownerMid = author?.optLong("mid")?.takeIf { v -> v > 0 }
            val authorPubTs = author?.optLong("pub_ts")?.takeIf { v -> v > 0 }

            val archive = major.optJSONObject("archive")
            if (archive != null) {
                val bvid = archive.optString("bvid", "")
                if (bvid.isBlank()) continue
                val stat = archive.optJSONObject("stat") ?: JSONObject()
                val aid =
                    archive.optLong("aid").takeIf { v -> v > 0 }
                        ?: archive.optLong("avid").takeIf { v -> v > 0 }
                val isChargingArc =
                    isChargingArc(
                        isChargingArc = archive.optBoolean("is_charging_arc", false),
                        elecArcType = archive.optInt("elec_arc_type", 0),
                        badgeText = archive.optJSONObject("badge")?.optString("text", ""),
                    )
                val pubDate = archive.optLong("pubdate").takeIf { v -> v > 0 } ?: authorPubTs
                cards.add(
                    VideoCard(
                        bvid = bvid,
                        cid = null,
                        aid = aid,
                        title = archive.optString("title", ""),
                        coverUrl = archive.optString("cover", ""),
                        durationSec = parseDuration(archive.optString("duration_text", "0:00")),
                        ownerName = ownerName,
                        ownerFace = ownerFace,
                        ownerMid = ownerMid,
                        view = parseCountText(stat.optString("play", "")),
                        danmaku = parseCountText(stat.optString("danmaku", "")),
                        pubDate = pubDate,
                        pubDateText = null,
                        isChargingArc = isChargingArc,
                        trackId = trackId,
                    ),
                )
                continue
            }

            val ugcSeason = major.optJSONObject("ugc_season")
            if (ugcSeason != null) {
                val jumpUrl = ugcSeason.optString("jump_url", "").takeIf { u -> u.isNotBlank() }
                val aid = ugcSeason.optLong("aid").takeIf { v -> v > 0 }
                val bvid =
                    parseBvidFromJumpUrl(jumpUrl)
                        ?: (aid?.let { avToBv(it) })
                        ?: ""
                if (bvid.isBlank()) continue
                val stat = ugcSeason.optJSONObject("stat") ?: JSONObject()
                val isChargingArc =
                    isChargingArc(
                        isChargingArc = ugcSeason.optBoolean("is_charging_arc", false),
                        elecArcType = ugcSeason.optInt("elec_arc_type", 0),
                        badgeText = ugcSeason.optJSONObject("badge")?.optString("text", ""),
                    )
                cards.add(
                    VideoCard(
                        bvid = bvid,
                        cid = null,
                        aid = aid,
                        title = ugcSeason.optString("title", ""),
                        coverUrl = ugcSeason.optString("cover", ""),
                        durationSec = parseDuration(ugcSeason.optString("duration_text", "0:00")),
                        ownerName = ownerName,
                        ownerFace = ownerFace,
                        ownerMid = ownerMid,
                        view = parseCountText(stat.optString("play", "")),
                        danmaku = parseCountText(stat.optString("danmaku", "")),
                        pubDate = authorPubTs,
                        pubDateText = null,
                        isChargingArc = isChargingArc,
                        trackId = trackId,
                    ),
                )
                continue
            }

            val additional = moduleDynamic.optJSONObject("additional")
            val additionalUgc = additional?.optJSONObject("ugc")
            if (additionalUgc != null) {
                val jumpUrl = additionalUgc.optString("jump_url", "").takeIf { u -> u.isNotBlank() }
                val aid = additionalUgc.optString("id_str", "").toLongOrNull()?.takeIf { v -> v > 0 }
                val bvid =
                    parseBvidFromJumpUrl(jumpUrl)
                        ?: (aid?.let { avToBv(it) })
                        ?: ""
                if (bvid.isBlank()) continue
                val isChargingArc =
                    isChargingArc(
                        isChargingArc = additionalUgc.optBoolean("is_charging_arc", false),
                        elecArcType = additionalUgc.optInt("elec_arc_type", 0),
                        badgeText = additionalUgc.optString("head_text", ""),
                    )
                cards.add(
                    VideoCard(
                        bvid = bvid,
                        cid = null,
                        aid = aid,
                        title = additionalUgc.optString("title", ""),
                        coverUrl = additionalUgc.optString("cover", ""),
                        durationSec = parseDuration(additionalUgc.optString("duration", "0:00")),
                        ownerName = ownerName,
                        ownerFace = ownerFace,
                        ownerMid = ownerMid,
                        view = null,
                        danmaku = null,
                        pubDate = authorPubTs,
                        pubDateText = null,
                        isChargingArc = isChargingArc,
                        trackId = trackId,
                    ),
                )
            }
        }
        return cards
    }

    suspend fun dynamicAllVideo(offset: String? = null): DynamicPage {
        val params = mutableMapOf(
            "type" to "video",
            "platform" to "web",
            "features" to "itemOpusStyle,listOnlyfans,opusBigCover",
        )
        if (!offset.isNullOrBlank()) params["offset"] = offset
        val url = BiliClient.withQuery("https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/all", params)
        val json = BiliClient.getJson(url)
        val data = json.optJSONObject("data") ?: JSONObject()
        val hasMore = data.optBoolean("has_more", false)
        val items = data.optJSONArray("items") ?: JSONArray()
        return withContext(Dispatchers.Default) {
            val cards = parseDynamicVideoCards(items)
            val next = data.optString("offset", "").takeIf { it.isNotBlank() }
            val nextOffset = if (hasMore) next else null
            AppLog.d(TAG, "dynamicAllVideo items=${items.length()} cards=${cards.size} hasMore=$hasMore nextOffset=${nextOffset?.take(8)}")
            DynamicPage(cards, nextOffset)
        }
    }

    suspend fun dynamicArticles(
        hostMid: Long = 0L,
        offset: String? = null,
        page: Int = 1,
        mode: DynamicArticleFeedMode = DynamicArticleFeedMode.ALL,
    ): DynamicArticlePage {
        val params =
            mutableMapOf(
                "page" to page.coerceAtLeast(1).toString(),
                "platform" to "web",
                "features" to "itemOpusStyle,listOnlyfans,opusBigCover",
            )
        if (mode == DynamicArticleFeedMode.ARTICLE) params["type"] = "article"
        if (hostMid > 0L) params["host_mid"] = hostMid.toString()
        offset?.trim()?.takeIf { it.isNotBlank() }?.let { params["offset"] = it }
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/all",
                params,
            )
        val json = BiliClient.getJson(url, headers = mapOf("Referer" to "https://t.bilibili.com/"))
        val code = json.optInt("code", 0)
        if (code != 0) {
            throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        val items = data.optJSONArray("items") ?: JSONArray()
        val hasMore = data.optBoolean("has_more", false)
        return withContext(Dispatchers.Default) {
            val nonVideoItems = JSONArray()
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val type = item.optString("type")
                val keep =
                    when (mode) {
                        DynamicArticleFeedMode.ALL -> true
                        DynamicArticleFeedMode.NON_VIDEO -> type !in VIDEO_DYNAMIC_TYPES
                        DynamicArticleFeedMode.ARTICLE -> type in ARTICLE_DYNAMIC_TYPES
                        DynamicArticleFeedMode.DRAW -> type in DRAW_DYNAMIC_TYPES
                        DynamicArticleFeedMode.FORWARD -> type in FORWARD_DYNAMIC_TYPES
                    }
                if (keep) nonVideoItems.put(item)
            }
            val cards = parseDynamicArticleCards(nonVideoItems)
            val next = data.optString("offset", "").takeIf { it.isNotBlank() }
            DynamicArticlePage(cards, if (hasMore) next else null)
        }
    }

    private fun parseDynamicForward(orig: JSONObject?): DynamicForwardDetail? {
        if (orig == null) return null
        val modules = orig.opt("modules")
        val author = dynamicModule(modules, "module_author") ?: JSONObject()
        val dynamic = dynamicModule(modules, "module_dynamic") ?: JSONObject()
        val desc = dynamic.optJSONObject("desc") ?: JSONObject()
        val major = dynamic.optJSONObject("major") ?: JSONObject()
        val opus = major.optJSONObject("opus") ?: JSONObject()
        val draw = major.optJSONObject("draw") ?: JSONObject()
        val article = major.optJSONObject("article") ?: JSONObject()
        val archive = major.optJSONObject("archive") ?: JSONObject()
        val descText =
            desc.optString("text", "").trim().takeIf { it.isNotBlank() }
                ?: richTextNodesText(desc.optJSONArray("rich_text_nodes"))
                ?: opus.optJSONObject("summary")?.optString("text", "")?.trim()?.takeIf { it.isNotBlank() }
        val title =
            opus.optString("title", "").trim().takeIf { it.isNotBlank() }
                ?: article.optString("title", "").trim().takeIf { it.isNotBlank() }
                ?: archive.optString("title", "").trim().takeIf { it.isNotBlank() }
        val blocks = buildDynamicContentBlocks(dynamicModule(modules, "module_content") ?: JSONObject())
        val images =
            buildList {
                opus.optJSONArray("pics")?.let { arr ->
                    for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("url", "")?.takeIf { it.isNotBlank() }?.let(::add)
                }
                draw.optJSONArray("items")?.let { arr ->
                    for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("src", "")?.takeIf { it.isNotBlank() }?.let(::add)
                }
                archive.optString("cover", "").trim().takeIf { it.isNotBlank() }?.let(::add)
            }.distinct()
        val user = author.optJSONObject("user") ?: JSONObject()
        val name = user.optString("name", "").trim().ifBlank { author.optString("name", "").trim() }
        if (name.isBlank() && descText.isNullOrBlank() && blocks.isEmpty() && images.isEmpty()) return null
        val fwdBvid =
            archive.optString("bvid", "").trim().takeIf { it.isNotBlank() }
                ?: major.optJSONObject("dyn_archive")?.optString("bvid", "")?.trim()?.takeIf { it.isNotBlank() }
        val fwdStat = archive.optJSONObject("stat")
        return DynamicForwardDetail(
            authorName = name.ifBlank { "原动态" },
            authorFace = user.optString("face", "").trim().takeIf { it.isNotBlank() }
                ?: author.optString("face", "").trim().takeIf { it.isNotBlank() },
            title = title,
            text = descText,
            imageUrls = images,
            contentBlocks = blocks,
            bvid = fwdBvid,
            aid = archive.optLong("aid", 0L).takeIf { it > 0L },
            coverUrl = archive.optString("cover", "").trim().takeIf { it.isNotBlank() } ?: images.firstOrNull(),
            durationSec =
                archive.optInt("duration", 0).takeIf { it > 0 }
                    ?: parseDurationText(archive.optString("duration_text", "")),
            viewCount = fwdStat?.optString("play", "")?.toLongOrNull(),
        )
    }

    private fun buildDynamicContentBlocks(contentModule: JSONObject): List<DynamicContentBlock> {
        val paragraphs = contentModule.optJSONArray("paragraphs") ?: return emptyList()
        val out = ArrayList<DynamicContentBlock>()
        for (i in 0 until paragraphs.length()) {
            val p = paragraphs.optJSONObject(i) ?: continue
            val paraType = p.optInt("para_type", 1)
            val picObj = p.optJSONObject("pic")
            val pics = picObj?.optJSONArray("pics") ?: JSONArray()
            val imageUrls = buildList {
                for (j in 0 until pics.length()) {
                    pics.optJSONObject(j)?.optString("url", "")?.trim()
                        ?.takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            val textObj = p.optJSONObject("text")
            val nodes = textObj?.optJSONArray("nodes")
            val text = buildString {
                if (nodes != null) {
                    for (j in 0 until nodes.length()) {
                        val node = nodes.optJSONObject(j) ?: continue
                        val word = node.optJSONObject("word")
                        val rich = node.optJSONObject("rich")
                        val formula = node.optJSONObject("formula")
                        val user = node.optJSONObject("user")
                        append(
                            word?.optString("words", "")
                                ?: rich?.optString("text", "")
                                ?: formula?.optString("latex", "")
                                ?: user?.optString("name", "")
                                ?: node.optString("text", ""),
                        )
                    }
                }
                if (isBlank()) {
                    append(
                        p.optJSONObject("heading")?.optString("text", "")
                            ?: p.optJSONObject("blockquote")?.optString("text", "")
                            ?: p.optJSONObject("code")?.optString("content", "")
                            ?: p.optJSONObject("link_card")?.optString("title", "")
                            ?: "",
                    )
                }
            }.trim()
            if (imageUrls.isNotEmpty()) {
                out.add(DynamicContentBlock(kind = "image", imageUrls = imageUrls))
            }
            if (text.isNotBlank()) {
                val bold =
                    nodes?.optJSONObject(0)
                        ?.optJSONObject("word")
                        ?.optJSONObject("style")
                        ?.optBoolean("bold", false)
                        ?: false
                val kind =
                    when (paraType) {
                        6, 9 -> "heading"
                        5 -> "code"
                        7 -> "quote"
                        else -> "text"
                    }
                out.add(
                    DynamicContentBlock(
                        kind = kind,
                        text = text,
                        bold = bold || kind == "heading",
                        align = p.optJSONObject("format")?.optInt("align", p.optInt("align", 0))
                            ?: p.optInt("align", 0),
                    ),
                )
            }
        }
        return out
    }

    private suspend fun fetchArticleBlocks(cvid: Long): List<DynamicContentBlock> {
        if (cvid <= 0L) return emptyList()
        return runSuspendCatching {
            val url = "https://api.bilibili.com/x/article/view?id=$cvid"
            val json =
                BiliClient.getJson(
                    url,
                    headers = mapOf("Referer" to "https://www.bilibili.com/read/cv$cvid"),
                )
            if (json.optInt("code", 0) != 0) return@runSuspendCatching emptyList()
            val data = json.optJSONObject("data") ?: return@runSuspendCatching emptyList()
            val opusContent = data.optJSONObject("opus")?.optJSONObject("content")
            val opusBlocks = buildDynamicContentBlocks(opusContent ?: JSONObject())
            if (opusBlocks.isNotEmpty()) return@runSuspendCatching opusBlocks
            val content = data.optString("content", "").takeIf { it.isNotBlank() } ?: return@runSuspendCatching emptyList()
            fun parseImageArray(key: String): List<String> =
                data.optJSONArray(key)?.let { arr ->
                    buildList {
                        for (i in 0 until arr.length()) {
                            arr.optString(i, "").trim().takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }.orEmpty()
            val images = parseImageArray("image_urls").ifEmpty { parseImageArray("origin_image_urls") }
            val blocks = buildArticleContentBlocks(content).toMutableList()
            // 文章正文常用 [图片] 标记图片位置；按标记顺序插入 image_urls。
            val textIndex = blocks.indexOfFirst { it.kind == "text" }
            var insertedImages = 0
            if (textIndex >= 0 && images.isNotEmpty()) {
                val text = blocks[textIndex].text.orEmpty()
                val parts = text.split(Regex("\\[图片\\]"))
                if (parts.size > 1) {
                    blocks.removeAt(textIndex)
                    parts.forEachIndexed { index, part ->
                        if (part.isNotBlank()) blocks.add(textIndex + index * 2, DynamicContentBlock(kind = "text", text = part.trim()))
                        images.getOrNull(index)?.let {
                            blocks.add(textIndex + index * 2 + 1, DynamicContentBlock(kind = "image", imageUrls = listOf(it)))
                            insertedImages++
                        }
                    }
                }
            }
            if (insertedImages == 0 && images.isNotEmpty()) {
                images.forEach { blocks.add(DynamicContentBlock(kind = "image", imageUrls = listOf(it))) }
            }
            blocks
        }.getOrElse { emptyList() }
    }

    private fun buildArticleContentBlocks(raw: String): List<DynamicContentBlock> {
        if (raw.isBlank()) return emptyList()
        val normalized = raw
            .replace("\r\n", "\n")
            .replace("\\n", "\n")
            .replace("\r", "\n")
        val imgRegex = Regex("<img[^>]+src=[\"']([^\"']+)[\"'][^>]*>", RegexOption.IGNORE_CASE)
        val out = ArrayList<DynamicContentBlock>()
        var cursor = 0
        fun appendText(html: String) {
            val plain =
                html
                    .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                    .replace(Regex("</p\\s*>", RegexOption.IGNORE_CASE), "\n\n")
                    .replace(Regex("</h[1-6]\\s*>", RegexOption.IGNORE_CASE), "\n\n")
                    .replace(Regex("<[^>]+>"), "")
                    .replace("&nbsp;", " ")
                    .replace("&amp;", "&")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .trim()
            if (plain.isEmpty()) return
            val chunks = plain.split(Regex("\n{2,}")).map { it.trim() }.filter { it.isNotBlank() }
            chunks.forEach { text ->
                out.add(DynamicContentBlock(kind = "text", text = text))
            }
        }
        imgRegex.findAll(normalized).forEach { match ->
            appendText(normalized.substring(cursor, match.range.first))
            match.groupValues.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let {
                out.add(DynamicContentBlock(kind = "image", imageUrls = listOf(it)))
            }
            cursor = match.range.last + 1
        }
        appendText(normalized.substring(cursor))
        if (out.isEmpty()) {
            normalized.trim().takeIf { it.isNotBlank() }?.let {
                out.add(DynamicContentBlock(kind = "text", text = it))
            }
        }
        return out
    }

    private fun richTextNodesText(nodes: JSONArray?): String? {
        if (nodes == null) return null
        val text =
            buildString {
                for (index in 0 until nodes.length()) {
                    val node = nodes.optJSONObject(index) ?: continue
                    append(node.optString("text", ""))
                }
            }.trim()
        return text.takeIf { it.isNotBlank() }
    }

    private fun requireCsrfForDynamic(): String {
        val csrf = BiliClient.cookies.getCookieValue("bili_jct").orEmpty().trim()
        if (csrf.isBlank()) throw BiliApiException(apiCode = -111, apiMessage = "missing_csrf")
        return csrf
    }

    private suspend fun postDynamicAction(path: String, form: Map<String, String>) {
        val json = BiliClient.postFormJson("https://api.bilibili.com$path", form)
        val code = json.optInt("code", 0)
        if (code != 0) {
            throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
        }
    }

    suspend fun dynamicLike(dynamicId: Long, liked: Boolean = true) {
        if (dynamicId <= 0L) return
        val csrf = requireCsrfForDynamic()
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/x/dynamic/feed/dyn/thumb",
                mapOf("csrf" to csrf, "platform" to "web"),
            )
        val json =
            BiliClient.postJson(
                url,
                JSONObject()
                    .put("dyn_id_str", dynamicId.toString())
                    .put("up", if (liked) 1 else 2)
                    .put("spmid", "333.999.0.0")
                    .put("from_spmid", "333.999.0.0"),
                headers = mapOf(
                    "Referer" to "https://t.bilibili.com/$dynamicId",
                    "Origin" to "https://t.bilibili.com",
                ),
            )
        val code = json.optInt("code", 0)
        if (code != 0) {
            throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
        }
    }

    suspend fun dynamicComment(
        dynamicId: Long,
        message: String,
        commentType: Int = 17,
        oid: Long = dynamicId,
    ) {
        val text = message.trim()
        if (dynamicId <= 0L || text.isBlank()) return
        postDynamicAction(
            path = "/x/v2/reply/add",
            form = mapOf(
                "oid" to oid.toString(),
                "type" to commentType.toString(),
                "message" to text,
                "plat" to "1",
                "csrf" to requireCsrfForDynamic(),
            ),
        )
    }

    suspend fun dynamicCommentReaction(
        commentType: Int,
        oid: Long,
        rpid: Long,
        like: Boolean,
    ) {
        if (commentType <= 0 || oid <= 0L || rpid <= 0L) return
        val url = "https://api.bilibili.com/x/v2/reply/action"
        val json =
            BiliClient.postFormJson(
                url,
                mapOf(
                    "type" to commentType.toString(),
                    "oid" to oid.toString(),
                    "rpid" to rpid.toString(),
                    "action" to if (like) "1" else "2",
                    "csrf" to requireCsrfForDynamic(),
                ),
            )
        val code = json.optInt("code", 0)
        if (code != 0) throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
    }

    suspend fun dynamicCommentReply(
        commentType: Int,
        oid: Long,
        message: String,
        root: Long,
        parent: Long,
    ) {
        val text = message.trim()
        if (commentType <= 0 || oid <= 0L || text.isBlank()) return
        val url = "https://api.bilibili.com/x/v2/reply/add"
        val json =
            BiliClient.postFormJson(
                url,
                mapOf(
                    "type" to commentType.toString(),
                    "oid" to oid.toString(),
                    "message" to text,
                    "root" to root.toString(),
                    "parent" to parent.toString(),
                    "plat" to "1",
                    "csrf" to requireCsrfForDynamic(),
                ),
            )
        val code = json.optInt("code", 0)
        if (code != 0) throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
    }

    suspend fun dynamicRepost(dynamicId: Long, message: String = "") {
        if (dynamicId <= 0L) return
        val form =
            buildMap {
                put("dynamic_id", dynamicId.toString())
                put("csrf", requireCsrfForDynamic())
                message.trim().takeIf { it.isNotBlank() }?.let { put("content", it) }
            }
        postDynamicAction(path = "/x/dynamic/feed/dyn/repost", form = form)
    }

    suspend fun publishTextDynamic(message: String) {
        val text = message.trim()
        if (text.isBlank()) return
        val content =
            JSONObject()
                .put("type", 1)
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("type", 1)
                            .put("raw_text", text)
                            .put("biz_id", ""),
                    ),
                )
                .put("scene", 1)
        postDynamicAction(
            path = "/x/dynamic/feed/create/dyn",
            form = mapOf("content" to content.toString(), "csrf" to requireCsrfForDynamic()),
        )
    }

    suspend fun dynamicDelete(dynamicId: Long) {
        if (dynamicId <= 0L) return
        postDynamicAction(
            path = "/x/dynamic/feed/dyn/delete",
            form = mapOf("dyn_id_str" to dynamicId.toString(), "csrf" to requireCsrfForDynamic()),
        )
    }

    suspend fun dynamicDetail(id: Long): DynamicDetail {
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/x/polymer/web-dynamic/v1/detail",
                mapOf(
                    "timezone_offset" to "-480",
                    "id" to id.toString(),
                ),
            )
        val json =
            BiliClient.getJson(
                url,
                headers = mapOf("Referer" to "https://t.bilibili.com/$id"),
            )
        val code = json.optInt("code", 0)
        if (code != 0) {
            throw BiliApiException(apiCode = code, apiMessage = json.optString("message", json.optString("msg", "")))
        }
        val item = json.optJSONObject("data")?.optJSONObject("item") ?: error("动态详情为空")
        val modules = item.opt("modules")
        val basic = item.optJSONObject("basic") ?: JSONObject()
        val author = dynamicModule(modules, "module_author") ?: JSONObject()
        val dynamic = dynamicModule(modules, "module_dynamic") ?: JSONObject()
        val titleModule = dynamicModule(modules, "module_title") ?: JSONObject()
        val contentModule = dynamicModule(modules, "module_content") ?: JSONObject()
        val descModule = dynamicModule(modules, "module_desc") ?: JSONObject()
        val dynamicDesc = dynamic.optJSONObject("desc") ?: JSONObject()
        val major = dynamic.optJSONObject("major") ?: JSONObject()
        val archive = major.optJSONObject("archive") ?: JSONObject()
        val opus = major.optJSONObject("opus") ?: JSONObject()
        val article = major.optJSONObject("article") ?: JSONObject()
        val draw = major.optJSONObject("draw") ?: JSONObject()
        val opusSummary = opus.optJSONObject("summary") ?: JSONObject()
        val text =
            descModule.optString("text", "").trim().takeIf { it.isNotBlank() }
                ?: richTextNodesText(descModule.optJSONArray("rich_text_nodes"))
                ?: dynamicDesc.optString("text", "").trim().takeIf { it.isNotBlank() }
                ?: richTextNodesText(dynamicDesc.optJSONArray("rich_text_nodes"))
                ?: opusSummary.optString("text", "").trim().takeIf { it.isNotBlank() }
                ?: richTextNodesText(opusSummary.optJSONArray("rich_text_nodes"))
                ?: article.optString("desc", "").trim().takeIf { it.isNotBlank() }
        val title =
            titleModule.optString("text", "").trim().takeIf { it.isNotBlank() }
                ?: archive.optString("title", "").trim().takeIf { it.isNotBlank() }
                ?: opus.optString("title", "").trim().takeIf { it.isNotBlank() }
                ?: article.optString("title", "").trim().takeIf { it.isNotBlank() }
                ?: text?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
                ?: "动态"
        val imageUrls =
            buildList {
                archive.optString("cover", "").trim().takeIf { it.isNotBlank() }?.let(::add)
                opus.optJSONArray("pics")?.let { pics ->
                    for (index in 0 until pics.length()) {
                        pics.optJSONObject(index)?.optString("url", "")?.trim()?.takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
                draw.optJSONArray("items")?.let { items ->
                    for (index in 0 until items.length()) {
                        items.optJSONObject(index)?.optString("src", "")?.trim()?.takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
                article.optJSONArray("covers")?.let { covers ->
                    for (index in 0 until covers.length()) {
                        covers.optString(index, "").trim().takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }.distinct()
        val stat = dynamicModule(modules, "module_stat") ?: JSONObject()
        var contentBlocks = buildDynamicContentBlocks(contentModule)
        val forward = parseDynamicForward(item.optJSONObject("orig") ?: dynamic.optJSONObject("orig"))
        AppLog.d("Dynamic", "detail id=$id blocks=${contentBlocks.size} forward=${forward != null} contentKeys=${contentModule.length()} title=${title.take(36)}")
        val commentOid = basic.optString("comment_id_str", "").trim().toLongOrNull()
            ?: basic.optLong("comment_id", 0L).takeIf { it > 0L }
        val commentType = basic.optInt("comment_type", 0).takeIf { it > 0 }
        val articleCvid =
            basic.optString("rid_str", "").trim().toLongOrNull()
                ?: article.optLong("id", 0L).takeIf { it > 0L }
                ?: opus.optLong("id", 0L).takeIf { it > 0L }
        if (contentBlocks.isEmpty()) {
            val articleBlocks = if (articleCvid != null) fetchArticleBlocks(articleCvid) else emptyList()
            if (articleBlocks.isNotEmpty()) {
                contentBlocks = articleBlocks
                AppLog.d("Dynamic", "article fallback cvid=$articleCvid blocks=${contentBlocks.size}")
            }
        }
        val blockImageUrls = contentBlocks.flatMap { it.imageUrls }
        val allImageUrls = (imageUrls + blockImageUrls).distinct()
        return DynamicDetail(
            id = id,
            type = item.optString("type"),
            title = title,
            text = text,
            authorName = author.optString("name").trim(),
            authorFace = author.optString("face").trim().takeIf { it.isNotBlank() },
            pubTime = author.optString("pub_time").trim().takeIf { it.isNotBlank() },
            imageUrls = allImageUrls,
            contentBlocks = contentBlocks,
            forward = forward,
            commentOid = commentOid,
            commentType = commentType,
            bvid = archive.optString("bvid", "").trim().takeIf { it.isNotBlank() },
            videoTitle = archive.optString("title", "").trim().takeIf { it.isNotBlank() },
            videoDuration = archive.optString("duration_text", "").trim().takeIf { it.isNotBlank() },
            videoPlay = archive.optJSONObject("stat")?.optString("play", "")?.trim()?.takeIf { it.isNotBlank() },
            videoDanmaku = archive.optJSONObject("stat")?.optString("danmaku", "")?.trim()?.takeIf { it.isNotBlank() },
            likeCount = stat.optJSONObject("like")?.optLong("count", 0L)?.takeIf { it > 0L },
            commentCount = stat.optJSONObject("comment")?.optLong("count", 0L)?.takeIf { it > 0L },
        )
    }

    private fun dynamicModule(modules: Any?, key: String): JSONObject? {
        if (modules is JSONObject) return modules.optJSONObject(key)
        if (modules is JSONArray) {
            for (index in 0 until modules.length()) {
                val module = modules.optJSONObject(index) ?: continue
                module.optJSONObject(key)?.let { return it }
            }
        }
        return null
    }

    private fun parseDynamicArticleCards(items: JSONArray): List<DynamicArticleCard> {
        val out = ArrayList<DynamicArticleCard>(items.length())
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val basic = item.optJSONObject("basic") ?: JSONObject()
            val commentOid =
                basic.optString("comment_id_str", "").trim().toLongOrNull()
                    ?: basic.optLong("comment_id", 0L).takeIf { it > 0L }
            val commentType = basic.optInt("comment_type", 0).takeIf { it > 0 }
            val id =
                item.optString("id_str", "").trim().toLongOrNull()
                    ?: item.optLong("id", 0L).takeIf { it > 0L }
                    ?: continue
            // 直播推荐卡不是图文动态，进了图文流只会渲染成空白卡片。
            if (item.optString("type") == "DYNAMIC_TYPE_LIVE_RCMD") continue
            val modulesRaw: Any? = item.opt("modules")
            val author = dynamicModule(modulesRaw, "module_author") ?: JSONObject()
            val dynamic = dynamicModule(modulesRaw, "module_dynamic") ?: JSONObject()
            val descModule = dynamicModule(modulesRaw, "module_desc") ?: JSONObject()
            val dynArchive = dynamic.optJSONObject("dyn_archive") ?: JSONObject()
            val dynDraw = dynamic.optJSONObject("dyn_draw") ?: JSONObject()
            val dynLive = dynamic.optJSONObject("dyn_live_rcmd") ?: JSONObject()
            val dynamicDesc = dynamic.optJSONObject("desc") ?: JSONObject()
            val descText =
                descModule.optString("text", "").trim().takeIf { it.isNotBlank() }
                    ?: richTextNodesText(descModule.optJSONArray("rich_text_nodes"))
                    ?: dynamicDesc.optString("text", "").trim().takeIf { it.isNotBlank() }
                    ?: richTextNodesText(dynamicDesc.optJSONArray("rich_text_nodes"))
            val major = dynamic.optJSONObject("major") ?: JSONObject()
            val opus = major.optJSONObject("opus") ?: JSONObject()
            val article = major.optJSONObject("article") ?: JSONObject()
            val draw = major.optJSONObject("draw") ?: JSONObject()
            val archive = major.optJSONObject("archive") ?: JSONObject()
            val opusSummary = opus.optJSONObject("summary") ?: JSONObject()
            val summary =
                descText
                    ?: dynArchive.optString("desc", "").trim().takeIf { it.isNotBlank() }
                    ?: opusSummary.optString("text", "").trim().takeIf { it.isNotBlank() }
                    ?: richTextNodesText(opusSummary.optJSONArray("rich_text_nodes"))
                    ?: article.optString("desc", "").trim().takeIf { it.isNotBlank() }
            val safeSummary = summary?.takeIf { it.isNotBlank() && it.lowercase() != "null" }
            val rawTitle =
                dynArchive.optString("title", "").trim().takeIf { it.isNotBlank() }
                    ?: dynLive.optJSONObject("card_info")?.optString("title", "").orEmpty().trim().takeIf { it.isNotBlank() }
                    ?: article.optString("title", "").trim().takeIf { it.isNotBlank() }
                    ?: opus.optString("title", "").trim().takeIf { it.isNotBlank() }
                    ?: safeSummary?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
                    ?: "动态"
            val cover =
                dynArchive.optString("cover", "").trim().takeIf { it.isNotBlank() }
                    ?: dynDraw.optJSONArray("items")?.optJSONObject(0)?.optString("src", "")?.trim()?.takeIf { it.isNotBlank() }
                    ?: dynLive.optJSONObject("card_info")?.optString("cover", "").orEmpty().trim().takeIf { it.isNotBlank() }
                    ?: opus.optJSONArray("pics")?.optJSONObject(0)?.optString("url", "")?.trim()?.takeIf { it.isNotBlank() }
                    ?: draw.optJSONArray("items")?.optJSONObject(0)?.optString("src", "")?.trim()?.takeIf { it.isNotBlank() }
                    ?: article.optJSONArray("covers")?.optString(0, "")?.trim()?.takeIf { it.isNotBlank() }
                    ?: archive.optString("cover", "").trim().takeIf { it.isNotBlank() }
            val safeCover = cover?.takeIf { it.isNotBlank() && it.lowercase() != "null" }
            // 视频类动态的播放量与时长：archive.stat.play 为字符串，duration 为秒或 duration_text。
            val playCount =
                dynArchive.optJSONObject("stat")?.optString("play", "")?.toLongOrNull()
                    ?: archive.optJSONObject("stat")?.optString("play", "")?.toLongOrNull()
                    ?: dynArchive.optLong("play", 0L).takeIf { it > 0L }
                    ?: archive.optLong("play", 0L).takeIf { it > 0L }
            val durationSec =
                dynArchive.optInt("duration", 0).takeIf { it > 0 }
                    ?: archive.optInt("duration", 0).takeIf { it > 0 }
                    ?: parseDurationText(
                        dynArchive.optString("duration_text", "")
                            .ifBlank { archive.optString("duration_text", "") },
                    )
            // 多图：官方图文动态按张数铺九宫格，这里收集全部图片地址。
            val imageUrls =
                buildList {
                    dynDraw.optJSONArray("items")?.let { arr ->
                        for (k in 0 until arr.length()) {
                            arr.optJSONObject(k)?.optString("src", "")?.trim()?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    opus.optJSONArray("pics")?.let { arr ->
                        for (k in 0 until arr.length()) {
                            arr.optJSONObject(k)?.optString("url", "")?.trim()?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    draw.optJSONArray("items")?.let { arr ->
                        for (k in 0 until arr.length()) {
                            arr.optJSONObject(k)?.optString("src", "")?.trim()?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    article.optJSONArray("covers")?.let { arr ->
                        for (k in 0 until arr.length()) {
                            arr.optString(k, "").trim().takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }.distinct()
            if (safeSummary == null && safeCover == null && rawTitle == "动态") {
                // 没有正文、没有封面、标题也只能落到兜底值时，产出的是一张不可读的空卡片，
                // 直接跳过而不是塞进列表（常见于 DYNAMIC_TYPE_AV / DYNAMIC_TYPE_LIVE_RCMD 的残缺条目）。
                AppLog.w("DynamicArticle", "skip empty card id=$id type=${item.optString("type")}")
                continue
            }
            val stat = dynamicModule(modulesRaw, "module_stat") ?: JSONObject()
            val user = author.optJSONObject("user") ?: JSONObject()
            // 转发动态：原内容在 orig 里，官方会以引用块展示，否则卡片只剩转发者昵称。
            val forwardDetail = parseDynamicForward(item.optJSONObject("orig") ?: dynamic.optJSONObject("orig"))
            out.add(
                DynamicArticleCard(
                    id = id,
                    title = rawTitle,
                    summary = safeSummary,
                    coverUrl = safeCover,
                    authorName = user.optString("name", "").trim().ifBlank { author.optString("name", "").trim() },
                    authorFace = user.optString("face", "").trim().takeIf { it.isNotBlank() }
                        ?: author.optString("face", "").trim().takeIf { it.isNotBlank() },
                    authorMid = user.optLong("mid", 0L).takeIf { it > 0L }
                        ?: author.optLong("mid", 0L).takeIf { it > 0L },
                    publishTime = author.optLong("pub_ts", 0L).takeIf { it > 0L },
                    likeCount = stat.optJSONObject("like")?.optLong("count", 0L)?.takeIf { it > 0L },
                    commentCount = stat.optJSONObject("comment")?.optLong("count", 0L)?.takeIf { it > 0L },
                    jumpUrl = "https://t.bilibili.com/$id",
                    bvid =
                        archive.optString("bvid", "").trim().takeIf { it.isNotBlank() }
                            ?: dynArchive.optString("bvid", "").trim().takeIf { it.isNotBlank() },
                    aid =
                        archive.optLong("aid", 0L).takeIf { it > 0L }
                            ?: dynArchive.optLong("aid", 0L).takeIf { it > 0L }
                            ?: dynArchive.optLong("avid", 0L).takeIf { it > 0L },
                    commentOid = commentOid,
                    commentType = commentType,
                    imageUrls = imageUrls,
                    forwardCount = stat.optJSONObject("forward")?.optLong("count", 0L)?.takeIf { it > 0L },
                    isForward = item.optString("type") == "DYNAMIC_TYPE_FORWARD",
                    forwardAuthor = forwardDetail?.authorName,
                    forwardText = forwardDetail?.text ?: forwardDetail?.title,
                    forwardImages = forwardDetail?.imageUrls.orEmpty(),
                    forwardBvid = forwardDetail?.bvid,
                    forwardAid = forwardDetail?.aid,
                    forwardCoverUrl = forwardDetail?.coverUrl,
                    forwardDurationSec = forwardDetail?.durationSec,
                    forwardViewCount = forwardDetail?.viewCount,
                    viewCount = playCount,
                    durationSec = durationSec,
                ),
            )
        }
        return out
    }

    suspend fun dynamicRecentUpdateUpMids(): List<Long> {
        val json =
            BiliClient.getJson(
                "https://api.bilibili.com/x/polymer/web-dynamic/v1/portal",
                headers = mapOf("Referer" to "https://www.bilibili.com/"),
            )
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        val upList =
            data.optJSONObject("up_list")?.optJSONArray("items")
                ?: data.optJSONArray("up_list")
                ?: JSONArray()
        return withContext(Dispatchers.Default) {
            val mids = LinkedHashSet<Long>(upList.length())
            for (i in 0 until upList.length()) {
                val obj = upList.optJSONObject(i) ?: continue
                if (!obj.optBoolean("has_update", false)) continue
                val mid = obj.optLong("mid", 0L)
                if (mid > 0L) mids.add(mid)
            }
            AppLog.d(TAG, "dynamicRecentUpdateUpMids upList=${upList.length()} updated=${mids.size}")
            mids.toList()
        }
    }

    suspend fun consumeDynamicRecentUpdate(hostMid: Long) {
        val safeHostMid = hostMid.takeIf { it > 0L } ?: error("hostMid required")
        val url =
            BiliClient.withQuery(
                "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/all",
                linkedMapOf(
                    "host_mid" to safeHostMid.toString(),
                    "offset" to "",
                    "page" to "1",
                    "platform" to "web",
                    "features" to DYNAMIC_HOST_FEED_CONSUME_FEATURES,
                ),
            )
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        AppLog.d(TAG, "consumeDynamicRecentUpdate hostMid=$safeHostMid ok")
    }

    private suspend fun dynamicSpaceVideoPage(hostMid: Long, offset: String?): DynamicFeedPage {
        val params = mutableMapOf(
            "host_mid" to hostMid.toString(),
            "platform" to "web",
            "features" to "itemOpusStyle,listOnlyfans,opusBigCover",
        )
        if (!offset.isNullOrBlank()) params["offset"] = offset
        val url = BiliClient.withQuery("https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/space", params)
        val json = BiliClient.getJson(url)
        // 之前不校验 code：接口返回风控/参数错误时 data 为空，页面会静默显示空白且不打日志。
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            AppLog.w(TAG, "dynamicSpace code=$code msg=$msg mid=$hostMid")
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        val items = data.optJSONArray("items") ?: JSONArray()
        AppLog.d(TAG, "dynamicSpace mid=$hostMid items=${items.length()}")
        val hasMore = data.optBoolean("has_more", false)
        return withContext(Dispatchers.Default) {
            val cards = parseDynamicVideoCards(items)
            // 只把图文/文章/转发/纯文字类条目交给文章解析器：
            // 之前直接把全部 items 传进去，会让 AV / LIVE_RCMD 等视频类动态走图文分支并产出空卡片。
            val articleItems =
                JSONArray().also { arr ->
                    for (index in 0 until items.length()) {
                        val item = items.optJSONObject(index) ?: continue
                        val type = item.optString("type")
                        if (type in ARTICLE_DYNAMIC_TYPES || type in DRAW_DYNAMIC_TYPES || type in FORWARD_DYNAMIC_TYPES) {
                            arr.put(item)
                        }
                    }
                }
            val articles = parseDynamicArticleCards(articleItems)
            val next = data.optString("offset", "").takeIf { it.isNotBlank() }
            val nextOffset = if (hasMore) next else null
            DynamicFeedPage(
                cards = cards,
                articles = articles,
                nextOffset = nextOffset,
                hasMore = hasMore,
                rawItemCount = items.length(),
            )
        }
    }

    suspend fun dynamicSpaceVideo(
        hostMid: Long,
        offset: String? = null,
        minCardCount: Int = 0,
        maxPages: Int = 3,
    ): DynamicPage {
        var currentOffset = offset
        val cards = ArrayList<VideoCard>()
        var pages = 0
        var rawItems = 0

        val firstPage = dynamicSpaceVideoPage(hostMid = hostMid, offset = currentOffset)
        pages++
        rawItems += firstPage.rawItemCount
        cards.addAll(firstPage.cards)
        var nextOffset = firstPage.nextOffset
        var hasMore = firstPage.hasMore && nextOffset != null
        currentOffset = nextOffset

        while (true) {
            val reachedTarget = minCardCount <= 0 || cards.size >= minCardCount
            val reachedPageLimit = pages >= maxPages.coerceAtLeast(1)
            if (reachedTarget || !hasMore || reachedPageLimit) break

            val page = dynamicSpaceVideoPage(hostMid = hostMid, offset = currentOffset)
            pages++
            rawItems += page.rawItemCount
            cards.addAll(page.cards)
            nextOffset = page.nextOffset
            hasMore = page.hasMore && nextOffset != null
            currentOffset = nextOffset
        }

        AppLog.d(
            TAG,
            "dynamicSpaceVideo hostMid=$hostMid pages=$pages rawItems=$rawItems cards=${cards.size} min=$minCardCount hasMore=$hasMore nextOffset=${nextOffset?.take(8)}",
        )
        return DynamicPage(cards, nextOffset)
    }

    suspend fun dynamicSpaceAll(
        hostMid: Long,
        offset: String? = null,
        maxPages: Int = 1,
    ): DynamicArticlePage {
        val safeMid = hostMid.takeIf { it > 0L } ?: throw BiliApiException(apiCode = -1, apiMessage = "invalid_up_mid")
        var currentOffset = offset
        val items = ArrayList<DynamicArticleCard>()
        var nextOffset: String? = null
        var pages = 0
        while (pages < maxPages.coerceAtLeast(1)) {
            val page = dynamicSpaceVideoPage(hostMid = safeMid, offset = currentOffset)
            // 这里原本只取 page.articles：视频投稿类动态被整体丢弃，
            // 导致只发视频的 UP 在「个人空间 → 动态」永远显示空白。
            items.addAll(page.cards.mapNotNull { it.toDynamicArticleCard() })
            items.addAll(page.articles)
            nextOffset = page.nextOffset
            currentOffset = nextOffset
            pages++
            if (!page.hasMore || nextOffset == null) break
        }
        // 两类动态合流后按发布时间倒序，保持与 B 站动态流一致的顺序。
        return DynamicArticlePage(
            items = items.sortedByDescending { it.publishTime ?: 0L },
            nextOffset = nextOffset,
        )
    }

    suspend fun spaceArcSearchPage(
        mid: Long,
        pn: Int = 1,
        ps: Int = 30,
        order: String = "pubdate",
        tid: Int = 0,
        keyword: String? = null,
    ): HasMorePage<VideoCard> {
        val safeMid = mid.takeIf { it > 0 } ?: error("mid required")
        val page = pn.coerceAtLeast(1)
        val pageSize = ps.coerceIn(1, 50)
        val safeOrder = order.trim().takeIf { it.isNotBlank() } ?: "pubdate"
        val safeTid = tid.coerceAtLeast(0)
        val safeKeyword = keyword?.trim().orEmpty()

        val params =
            buildMap {
                put("mid", safeMid.toString())
                put("pn", page.toString())
                put("ps", pageSize.toString())
                put("order", safeOrder)
                if (safeTid > 0) put("tid", safeTid.toString())
                if (safeKeyword.isNotBlank()) put("keyword", safeKeyword)
            }
        val keys = BiliClient.ensureWbiKeys()
        val url = BiliClient.signedWbiUrl(path = "/x/space/wbi/arc/search", params = params, keys = keys)
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }

        val data = json.optJSONObject("data") ?: JSONObject()
        val list = data.optJSONObject("list") ?: JSONObject()
        val vlist = list.optJSONArray("vlist") ?: JSONArray()
        val total = data.optJSONObject("page")?.optInt("count", 0) ?: 0
        return withContext(Dispatchers.Default) {
            val out = parseSpaceArcSearchVideoCards(vlist)
            val hasMore = out.isNotEmpty() && page * pageSize < total
            AppLog.d(TAG, "spaceArcSearch mid=$safeMid page=$page size=${out.size} total=$total hasMore=$hasMore")
            HasMorePage(items = out, page = page, hasMore = hasMore, total = total)
        }
    }

    suspend fun spaceAccInfo(mid: Long): SpaceAccInfo {
        val keys = BiliClient.ensureWbiKeys()
        val url = BiliClient.signedWbiUrl(
            path = "/x/space/wbi/acc/info",
            params = mapOf("mid" to mid.toString()),
            keys = keys,
        )
        val json = BiliClient.getJson(url)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        return SpaceAccInfo(
            mid = data.optLong("mid").takeIf { it > 0 } ?: mid,
            name = data.optString("name", ""),
            faceUrl = data.optString("face").trim().takeIf { it.isNotBlank() },
            sign = data.optString("sign").trim().takeIf { it.isNotBlank() },
            isFollowed = data.optBoolean("is_followed", false),
        )
    }

    suspend fun modifyRelation(
        fid: Long,
        act: Int,
        reSrc: Int = 11,
    ) {
        val csrf = BiliClient.cookies.getCookieValue("bili_jct").orEmpty()
        if (csrf.isBlank()) throw BiliApiException(apiCode = -111, apiMessage = "missing_csrf")
        val url = "https://api.bilibili.com/x/relation/modify"
        val form =
            buildMap {
                put("fid", fid.toString())
                put("act", act.toString())
                if (reSrc > 0) put("re_src", reSrc.toString())
                put("csrf", csrf)
            }
        val json = BiliClient.postFormJson(url, form)
        val code = json.optInt("code", 0)
        if (code != 0) {
            val msg = json.optString("message", json.optString("msg", ""))
            throw BiliApiException(apiCode = code, apiMessage = msg)
        }
    }

    private fun genPlayUrlSession(nowMs: Long = System.currentTimeMillis()): String? {
        val buvid3 = BiliClient.cookies.getCookieValue("buvid3")?.takeIf { it.isNotBlank() } ?: return null
        return md5Hex(buvid3 + nowMs.toString())
    }

    private fun md5Hex(s: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(s.toByteArray())
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) sb.append(String.format(Locale.US, "%02x", b))
        return sb.toString()
    }

    suspend fun videoShot(
        aid: Long? = null,
        bvid: String? = null,
        cid: Long? = null,
        needJsonArrayIndex: Boolean = false,
    ): VideoShotInfo =
        VideoApiGateway.videoShot(
            VideoShotRequest(
                aid = aid,
                bvid = bvid,
                cid = cid,
                needJsonArrayIndex = needJsonArrayIndex,
            ),
        )
}
