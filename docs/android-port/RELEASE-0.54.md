# wiliwili Android 0.54

## 版本

- versionName：**0.54**
- versionCode：**54**
- 基线：0.53（`33499ca`）

---

## 一、我的收藏拆分为 5 个二级子页

「我的收藏」原先是一个平铺的收藏夹列表，现在内部按官方客户端分页：

```
历史记录  我的投稿  [我的收藏]  离线缓存  稍后再看  最近点赞
        默认收藏夹 | 我创建的收藏夹 | 我的收藏与订阅 | 我的追番 | 我的追剧
```

「我的追番 / 我的追剧」原本是一级 Tab，移到这里承载，一级 Tab 相应减少到 6 个。

| 页签 | 内容 |
|---|---|
| 默认收藏夹 | 默认收藏夹内的**视频列表**（不是收藏夹列表） |
| 我创建的收藏夹 | 除默认外的自建收藏夹 |
| 我的收藏与订阅 | 我收藏/订阅的收藏夹，支持滚动翻页 |
| 我的追番 / 我的追剧 | 复用原番剧追更组件 |

实现要点：

- 新增 `MyFavHostFragment`（TabLayout + ViewPager2 容器）
- 新增 `MyDefaultFavFragment`：先解析默认收藏夹 id（`attr == 1`），
  再嵌入 `MyFavFolderDetailFragment` 展示视频；嵌入时隐藏该页自带的标题栏与内层下拉刷新
- `FavFolder` 增加 `attr` 字段区分默认/自建
- 新增 `BiliApi.favFoldersCollected`（`/x/v3/fav/folder/collected/list`）。
  该接口必须带 `rid` / `pn` / `ps` 参数，缺省会返回 `code=-400 请求错误`
- 订阅列表补了触摸触底加载：`DpadGridController.canLoadMore` 只在遥控器焦点到达边缘时
  调用，触摸滑动完全不经过它
- 子页签紧凑排列并整体居中（`scrollable` 在这个自定义 TabLayout 上会被拉平，
  改用外层容器 + `wrap_content`）

---

## 二、个人页「收藏」复用同一套结构

自己的空间里点开「收藏」，直接嵌入上面那套 5 个子页；他人空间保持原有的
「按收藏夹分 Tab」形态——「我的订阅/我的追番」对他人没有意义。

```
投稿  合集和系列  动态  [收藏]
默认收藏夹 | 我创建的收藏夹 | 我的收藏与订阅 | 我的追番 | 我的追剧
```

---

## 三、修复收藏列表翻页时被顶回开头

现象：往下滑触发分页的那一刻，列表跳回最顶部。

根因是焦点而非滚动：

```kotlin
if (isRefresh) adapter.submit(items) else adapter.append(items)
maybeFocusFirstItem()   // 追加也走这里
```

`maybeFocusFirstItem()` 依赖 `pendingFocusFirstItem` 标志，而该标志靠
`requestFocusFirstItemOrSelfAfterRefresh` 的 `onDone` 回调清除。首次加载时
若回调未执行（列表为空、`isAlive` 判定失败等），标志会一直是 `true`，
于是每次翻页都聚焦第一项，RecyclerView 被焦点拖着滚回顶部。

修复：追加分支不再触碰焦点，只有刷新/首次加载才重置。
同时 `onResume` 里的 `spanCount` 改为仅在真正变化时赋值（重复赋值会触发
`requestLayout`，ViewPager2 包裹下 `onResume` 会被反复调用）。

---

## 四、动态页调整

- 去掉 Tab 行末尾的「发布」按钮（它紧挨 Tab，视觉上像第五个页签）
- 右侧「关注直播」栏只在「全部」Tab 显示；其余 Tab 隐藏该栏，中间区域
  的 end 约束改回父容器，不留空白
- 「其他」Tab 恢复两列卡片

---

## 五、直播播放器设置新增弹幕字号与透明度

```
清晰度            原画
线路选择          线路 1
提高直播码率       关
音频平衡           关
播放器内核        ExoPlayer
弹幕字号          18sp
弹幕透明度        100%
调试信息           关
```

- 字号：12 / 14 / 16 / 18 / 20 / 22 / 24 / 28 / 32 sp
- 透明度：20% / 40% / 60% / 80% / 100%
- 选择后立即重绘并持久化
- 使用**直播专用** prefs（`liveDanmakuTextSizeSp` / `liveDanmakuOpacity`），
  与点播弹幕设置互不影响

---

## 验证

- `:app:testDebugUnitTest`、`:app:checkThemeTokens`、`:app:assembleDebug`、`:app:assembleRelease` 全部通过
- MuMu 模拟器实测：
  - 5 个子页均可加载；默认收藏夹显示视频、收藏与订阅可翻页到第 2 页
  - 收藏列表连续下滑至 page 8 不回顶
  - 个人页收藏结构与「我的收藏」一致
  - 直播设置面板两项生效

## 产物

| 类型 | 路径 | 体积 | SHA-256 |
|---|---|---|---|
| debug | `app/build/outputs/apk/debug/app-debug.apk` | 34,073,040 B | 43dc5cfe22d0d87b8b0f202045a7dff51d63d05f7d3ed77a0d759cee7711a010 |
| release | `app/build/outputs/apk/release/app-release.apk` | 22,914,972 B | 22860aacf79157cac71335d50bee5a8300dd27da88138c4c9021dd222faebe10 |
