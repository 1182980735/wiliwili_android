# wiliwili Android 0.45

## 版本

- versionName: `0.45`
- versionCode: `45`
- package: `com.anhuihl.wiliwili.android`
- 上一版：0.44

本轮按「接口能力对照」排期实现四组功能，接口依据
[1182980735/bilibili-API-collect](https://github.com/1182980735/bilibili-API-collect)。

## 一、弹幕互动

### 弹幕点赞

- 新增 `BiliApi.danmakuThumbup(cid, dmid, like)`，对应 `POST /x/v2/dm/thumbup/add`
- `DanmakuView.hitTestDmid(x, y)`：用渲染快照的 x / yTop / textWidth 做矩形命中
- 播放器**中间区域长按**可点赞命中的弹幕（左右 18% 边缘仍是亮度与长按加速手势，互不冲突）
- 业务错误码做了中文提示：36106 弹幕已删除、36805 禁止点赞、65006 已赞过、-101 未登录、-111 csrf 失效

### 历史弹幕

- 新增 `BiliApi.danmakuHistoryDates(cid, month)` 与 `VideoApi.danmakuHistorySeg(cid, date)`
- 播放器弹幕设置新增「历史弹幕」：列出近 3 个月有弹幕的日期，选中后替换当前弹幕
- 新增 `danmakuHistoryMode` 开关，处于历史模式时停止实时分段预取，避免与历史数据混流；选择「实时弹幕」即可恢复

### 弹幕设置同步到账号

- 新增 `BiliApi.danmakuWebConfigSync(...)`，对应 `POST /x/v2/dm/web/config`
- 设置 → 弹幕设置 → 「同步弹幕设置到账号」：把开关、各类型屏蔽、智能云屏蔽、透明度、显示区域写入 B 站账号
- 速度与字号不参与同步：客户端是自定义档位，与 web 端 0.4~1.6 倍率语义不同

## 二、番剧 Tab 重构为四个子页

首页「追番」Tab 改为容器 `BangumiTabFragment`，内含四个子标签：

| 子页 | 实现 | 接口 |
|---|---|---|
| 热门 | `BangumiRankFragment`，网格展示名次 / 集数 / 播放量 | `/pgc/season/rank/list` |
| 找番 | `BangumiIndexFragment`，七档筛选 + 分页 + 下拉/X 键刷新 | `/pgc/season/index/result` |
| 追番 | 复用 `MyBangumiFollowFragment`（我的收藏 → 追番 → 在看） | `/x/space/bangumi/follow/list` |
| 时间表 | `BangumiTimelineFragment`，按天分组 | `/pgc/web/timeline` |

**顺带修复一个既有 bug**：`/pgc/season/index/result` 缺少 `type=1` 与 `st=1` 两个必需参数时服务端一律返回
`code=-400`，意味着 0.44 交付的「番剧索引」页实际上打不开数据。已补上并在模拟器实测通过。

### 找番页筛选项（均逐个实测确认生效）

| 维度 | 参数 | 生效取值 |
|---|---|---|
| 排序 | `order` | 0 综合、1 最多追番、3 最多播放、4 最近更新、5 最高评分 |
| 地区 | `area` | -1 全部、2 日本、3 美国 |
| 版本类型 | `season_version` | -1 全部、1 正片、2 剧场版、3 OVA/其他 |
| 完结状态 | `season_status` | -1 全部、1 完结 |
| 配音类型 | `spoken_language_type` | -1 全部、1 原声、2 中文配音 |
| 版权类型 | `copyright` | -1 全部、3 独家 |
| 季度 | `season_month` | -1 全部、1/4/7/10 月 |

刷新：支持下拉刷新与手柄 X 键刷新（`RefreshKeyHandler`）。

### 两个维度在该端点无法实现

对照官方客户端索引页，还差「风格」（原创/漫画改/小说改/游戏改/特摄）与「年份」两组。逐个探测结论：

- `style_id` 传 1~8、10078~10083 等取值，总数恒为 4280（无效）
- `year` 传具体年份、`start_date/end_date`、`season_month=YYYY-MM` 均无效
- `is_finish`、`st`（分类榜）同样无效

推测官方 App 走的是另一套索引接口（非 web 的 `pgc/season/index/result`）。这两组暂不提供，
避免出现"点了没反应"的无效控件；如后续定位到正确端点可再补。

榜单的 `st`（分类榜）参数同样无效，始终返回综合榜，因此热门页只有单榜。

## 三、番剧时间表

- 新增 `BiliApi.bangumiTimeline(types, before, after)`，对应 `GET /pgc/web/timeline`
- 新增 `BangumiTimelineActivity`：按天分组、横向卡片，今天会标注「今天」，支持番剧 / 国创 / 电影三种类型
- 入口：**设置 → 其他设置 → 番剧时间表 / 番剧索引**（主入口）
- 备用入口：番剧、影视推荐页的内容区浮动按钮（见"遗留与风险"中的渲染问题）

## 四、UP 主认证

- `VideoOwner` 新增 `officialType` / `officialDesc`，由 `WebVideoMapper.parseOwner` 从 `owner.official` 解析
- 新增 `officialBadgeText`：优先用接口的 title，缺省按类型回落（知名UP主 / 大V达人 / 企业 / 组织 / 媒体 / 政府 / 高能主播 / 社会知名人士）
- 视频详情头部 UP 卡的角色行改为显示认证说明（如「知名UP主 · UP 主」），未认证保持原文案

## 五、AI 摘要与封面大图

- 新增 `BiliApi.videoAiSummary(bvid/aid, cid, upMid)`，对应 `GET /x/web-interface/view/conclusion/get`
- 详情页头部新增 AI 摘要块：展示 summary 与分段提纲；接口对老视频、无字幕视频返回空时整块隐藏
- 详情页封面支持**长按查看大图**，复用 0.44 的 `ImageGalleryActivity`

> 说明：原计划的「相册」改为封面大图。`album/info` 文档未能取到（上游文档仓库已清空该分支内容），
> 且 UP 相册需要新增独立 Tab，成本远高于收益，因此本轮先交付可复用的图库入口。

## 验证

- `./gradlew :app:testDebugUnitTest`：通过
- `./gradlew :app:checkThemeTokens`：通过
- `./gradlew :app:assembleDebug` / `:app:assembleRelease`：通过
- 新增布局仅使用主题属性（`?attr/blblPageBackdrop` / `?attr/blblFocusBgRound` / `?attr/blblOnPageBackdrop`）

产物：

| 类型 | 路径 | 体积 | SHA-256 |
|---|---|---|---|
| debug | `app/build/outputs/apk/debug/app-debug.apk` | 33,982,968 B | `a2ea0251eead33545dc5018b0202d3cc7f75722aa527689c7ae177615efda5a5` |
| release | `app/build/outputs/apk/release/app-release.apk` | 22,871,593 B | `54527925cc68b1fcde030ba529d470532d2236b250726298601ed6a035f45b14` |

## 遗留与风险

- **新接口均未实机验证**：`dm/thumbup/add`、`dm/history/*`、`dm/web/config`、`pgc/web/timeline`、
  `view/conclusion/get` 的字段与参数按文档实现并做了宽松解析与错误兜底，若线上结构变化只需改 `BiliApi` 对应方法。
- 历史弹幕、弹幕点赞、设置同步都需要登录（SESSDATA + bili_jct），未登录时给明确提示。
- 粉丝勋章（`user/medals`）本轮未接入：需要新增 UP 空间页的勋章墙，改动面大于本轮其他项。
- AI 摘要只在视频详情加载成功且 cid 有效时请求，失败静默降级，不阻塞页面。
- **已知问题（模拟器实测）**：首页番剧/影视推荐页的浮动入口按钮（筛选 / 时间表）在 MuMu 模拟器
  （Android 12 / 2560×1440）上没有绘制出来。已确认包内布局正确、代码里 visibility 已置为 VISIBLE
  （logcat 实测 `btnFilterVis=0`），但界面上不可见、点击穿透到卡片。
  为保证功能可达，已在设置页补了「番剧时间表 / 番剧索引」入口；浮动按钮的渲染问题待进一步定位。
- **既有问题（与本轮无关）**：模拟器上内嵌播放器弹幕不显示（`DanmakuPerf act=0`），
  弹幕分片能正常拉取（dmSeg 83 条），因此长按点赞在无弹幕时无法触发。
