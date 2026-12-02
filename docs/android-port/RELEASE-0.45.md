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

### 找番页筛选项（与官方客户端一致，选项由服务端下发）

筛选项**不在客户端硬编码**，而是启动时请求
`GET /pgc/season/index/condition?season_type=1&type=1&st=1`，
返回的 `data.filter` 即官方索引页的 9 组筛选定义（field / name / values），
客户端据此动态生成按钮，服务端调整选项时无需改代码。

实测全部生效：

| 维度 | field | 取值示例（取自 condition 接口） |
|---|---|---|
| 排序 | `order` | 0 综合、1 最多追番、3 最多播放、4 最近更新、5 最高评分（客户端固定） |
| 类型 | `season_version` | -1 全部、1 正片、2 电影、3 其他 |
| 配音 | `spoken_language_type` | -1 全部、1 原声、2 中文配音 |
| 地区 | `area` | -1 全部、2 日本、3 美国、逗号串表示「其他」 |
| 状态 | `is_finish` | -1 全部、1 完结、0 连载 |
| 版权 | `copyright` | -1 全部、3 独家、逗号串表示「其他」 |
| 付费 | `season_status` | -1 全部、1 免费、逗号串表示付费 / 大会员 |
| 季度 | `season_month` | -1 全部、1/4/7/10 |
| 年份 | `year` | -1 全部、**区间格式** `[2024,2025)` |
| 风格 | `style_id` | -1 全部、10010 原创、10011 漫画改、10012 小说改、10013 游戏改、10102 特摄… |

**两个关键坑（此前导致筛选无效）**：

1. `year` 必须传区间字符串（如 `[2024,2025)`），直接传 `2024` 会被服务端忽略
2. `style_id` 的 id 从 **10010** 起，不是页面上看到的序号

由于取值可能是区间或逗号串，`BiliApi.pgcSeasonIndex` 的筛选参数统一改为 `String` 透传，
不按数值处理。

刷新：支持下拉刷新与手柄 X 键刷新（`RefreshKeyHandler`）。

榜单的 `st`（分类榜）参数无效，始终返回综合榜，因此热门页只有单榜。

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
| debug | `app/build/outputs/apk/debug/app-debug.apk` | 34,485,984 B | `91283fe65444f7b191fc780348f874306426c9d59844331029a0189e50bbc9c7` |
| release | `app/build/outputs/apk/release/app-release.apk` | 22,882,429 B | `9b140928dd73fe9fc649f95889b55de6cabd69271d2ff0b78c4ae8d4a36329a3` |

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
- ~~内嵌播放器弹幕不显示~~ **已修复**：`DanmakuView` 的渲染循环只在 onDraw 里由
  `isPlaying` 触发启动，而 `setDanmakus` 之后的首次 invalidate 发生在视频尚未播放时，
  引擎因此不会被拉起，播放开始后又没有任何代码再触发重绘，弹幕永远不出现。
  修法是新增 `DanmakuView.requestRender()`，在内嵌播放器的 `onIsPlayingChanged(true)` 时补一次重绘。
  实测修复后 `act=48~68 / hit=48/48 / fps≈117`，画面正常滚屏。
- 弹幕长按点赞的命中容差从 1.25 倍行高调整到 1.6 倍（快照 yTop 是布局顶部，存在基线偏移），
  仍建议在实机上用真实长按手势复核命中手感。

### 按键说明页按设备分类

`设置 → 其他设置 → 按键说明` 改为三个设备视图：**键盘（模拟器 / PC）/ 电视遥控器 / 安卓掌机手柄**，
每个视图分「通用（主界面 / 列表 / 详情页）」与「视频播放器」两段，末尾追加当前生效的自定义快捷键。

键位表与实现一一对应，来源：

| 场景 | 代码位置 |
|---|---|
| 主界面 X/Y/A/B、方向键进出侧栏 | `MainActivity.dispatchKeyEvent` |
| 刷新键归一化（REFRESH / F5 / MENU） | `RemoteKeys.isRefreshKey` |
| 播放器 L2/R2 音量、MENU 设置面板、INFO 呼出控制条、L1/R1 快进退 | `PlayerActivity.dispatchKeyEvent` |
| 播放器短按/长按策略 | `PlayerDefaultShortPressRegistry` |
| 列表焦点移动 | `DpadGridController` |

说明：键盘上的 A/B/X/Y 字母键与手柄的 BUTTON_A/B/X/Y 在代码里是并列绑定的
（`KEYCODE_A` 与 `KEYCODE_BUTTON_A` 同时匹配），所以模拟器用键盘即可完成全部导航操作。
