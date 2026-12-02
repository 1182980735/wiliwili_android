# wiliwili Android 0.47

## 版本

- versionName：**0.47**
- versionCode：**47**
- 基线：0.46（`e121b8c`）

---

## 一、番剧详情页重构

### 右侧面板只保留评论

之前右侧有「评论 / 分集 / 推荐 / 投稿」四个标签，但评论区是空的。现在：

- 隐藏整行标签与「写评论」按钮，右侧只展示评论列表（保留热评 / 最新排序）
- 接入真实评论数据：复用 `VideoCommentsPanelController`，
  番剧评论为 `/x/v2/reply?type=1&oid=<season_id>`（实测 `oid=33378` 返回 37 条）

### 新增番剧评分展示

- 与「继续观看 / 追番」同一行、靠右显示
- 样式为分数在上、五星在下，使用 accent 色（如 `9.4` + ★★★★★）
- 新增 `ic_star_filled` / `ic_star_empty` 矢量图，按 `round(score / 2)` 点亮
- 评分从 meta 行移除，避免重复

### 头图改为整行铺底 + 居中海报

接口侧结论：`/pgc/view/web/season` 的 `bkg_cover`（宽屏主视觉）在多个番剧上实测均为空，
App 端 `/pgc/view/app/season` 需要 appkey 签名（返回 -400），没有可用的横版主视觉原图。

改为视觉等价方案：

- 头图容器铺满整行，新增 `iv_cover_backdrop` 用同图横版变体 `centerCrop` + `alpha 0.35` 铺底
- 竖版海报由 `iv_cover_poster` 承担，9:16 居中
- `iv_cover` 在海报模式下隐藏（它铺满容器且带黑底，否则会盖住铺底层）

头图高度：240dp → **400dp**（约占 1440p 横屏六成屏高，首屏可同时看到头图、标题、简介、
播放/追番按钮、评分与剧集列表首行）。视频详情页不受影响，它按 `availableHeight * 0.62` 动态计算。

---

## 二、字号与配色

### 详情页正文放大

| dimen | 原值 | 现值 |
|---|---|---|
| `wiliwili_detail_meta_text_size` | 10sp | **12sp** |
| `wiliwili_detail_desc_text_size` | 9sp | **12sp** |

两者保持相等（简介与 UP 主名字上方那行同大小）。视频与番剧详情页共用同一 header 布局，同时生效。

### 黑色按钮统一为浅灰绿

把纯黑底（`#FF000000`）的按钮统一成详情页操作按钮使用的 `#1F4DB6AC`：

| 资源 | 用在哪 |
|---|---|
| `bg_player_sort_chip` | 评论「热门 / 最新 / 写评论」（详情页、播放器共用） |
| `bg_player_list_tab_chip` | 播放器播放列表 Tab |
| `bg_float_chip` | 番剧/影视页浮动入口 |

选中态 `#4D4DB6AC` 加深一档，焦点态保留蓝边。配套修正可读性：
排序 chip 字色由 `blbl_text`(#EDEDED) 改为 `blbl_text_tv_pink`(#121212)，未选中态用该色 60% 透明度。

> 注意：`VideoCommentsPanelController.updateSortUi()` 会在代码里 `setTextColor`，
> 只改布局无效，必须同时改这里。

---

## 三、其它

- 移除「其他设置」中的「番剧时间表」「番剧索引」入口（番剧 Tab 已有四个子页，影视页有浮动按钮）
- 发布脚本改为上传 **release 签名包**（22.9MB）而非 debug 包（34MB），
  缺失时才回退并打印警告；已用 `apksigner` 验证签名有效

---

## 验证

- `:app:testDebugUnitTest`、`:app:checkThemeTokens`、`:app:assembleDebug`、`:app:assembleRelease` 全部通过
- MuMu 模拟器（Android 12 / 2560×1440）实测：番剧详情页评论正常加载、评分靠右显示、
  头图铺底与 400dp 高度布局正确；chip 在浅灰绿底上文字清晰可读

## 产物

| 类型 | 路径 | 体积 | SHA-256 |
|---|---|---|---|
| debug | `app/build/outputs/apk/debug/app-debug.apk` | 34,018,355 B | c2ef1ec4b539625f0f9bd3e5c9813d212bd36d53be829070365d111c59d44b97 |
| release | `app/build/outputs/apk/release/app-release.apk` | 22,887,643 B | 0d06a91149b9b46a7235f01028b0516ec3ba34deb7ad55ca9c65856878df3c3c |
