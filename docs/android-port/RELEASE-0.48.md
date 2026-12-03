# wiliwili Android 0.48

## 版本

- versionName：**0.48**
- versionCode：**48**
- 基线：0.47（`cfc6dbf`）

---

## 一、个人空间动态栏

### 修复动态栏空白

`dynamicSpaceAll()` 原本只把 `page.articles`（图文/文章类）放进结果，
`page.cards`（视频投稿类动态）被整体丢弃，因此**只发视频的 UP 在「个人空间 → 动态」永远空白**，
且没有异常路径，日志里也看不到报错。

- 合并 `cards` 与 `articles`，新增 `VideoCard.toDynamicArticleCard()` 映射
- 合并后按 `publishTime` 倒序，保持与 B 站动态流顺序一致
- `dynamicSpaceVideoPage` 补充 `code` 校验与日志（原先不校验，风控时静默空列表）

### 动态卡片改为居中半宽

个人空间动态卡片不再铺满：左右各留 25% 屏宽内边距，卡片占屏宽一半居中。
其余 Tab（投稿 / 合集和系列 / 收藏）保持铺满。

---

## 二、动态页新增「直播」栏

动态页 Tab 变为 **全部 / 视频 / 其他 / 直播 / 发布**。

| 项 | 实现 |
|---|---|
| 数据源 | `LiveApi.liveFollowing()` → `/xlive/web-ucenter/user/following`（关注主播的直播） |
| 展示 | 复用 `LiveRoomAdapter`，固定一行 3 个卡片 |
| 分页 | 滚动到倒数第 8 个自动加载下一页（pageSize=10） |
| 点击 | 进入 `LivePlayerActivity`（带 roomId / title / uname） |
| 未登录 | 提示「登录后可查看关注的主播直播」并停止加载 |

顺带修正 `onScrolled` 的加载分流：原先无论哪个 Tab 都调用 `loadMoreFeed`，
现在按 Tab 分别走 feed / articles / live。

---

## 三、我的页

### 新增「离线缓存」栏

位置在「我的收藏」之后，展示 `DownloadTask.Status.COMPLETED` 的下载任务：

- 点击直接播放本地文件；长按可移除记录（不删除已保存的视频文件）
- 空态提示；`onResume` 与 X 键刷新
- 抽出 `DownloadPlayback`（原 `DownloadsActivity` 的 openTask/resolveTaskUri），
  下载记录页与离线缓存页共用 FileProvider 转换逻辑

### 头部改为账号信息卡

```
test up name                       2112    1258    1754
[等级 Lv6] [年度大会员]          动态    关注    粉丝    空间 ›
这个人很神秘，什么都没有写
B币：0.2　硬币：1091
```

- 展示账号等级、大会员（`vip.status=1`，`type=2` 显示「年度大会员」）
- B 币与硬币余额行；右侧统计保留 动态 / 关注 / 粉丝，新增「空间 ›」入口
- **修正字段取值错误**：nav 接口实测 `money` 是硬币数、B 币在 `wallet.bcoin_balance`，
  原代码把 `money` 当成 B 币并回退到不存在的 `coins` 字段
- 统计项由等分宽度改为按内容宽度 + 32dp 间距，避免被撑散

---

## 验证

- `:app:testDebugUnitTest`、`:app:checkThemeTokens`、`:app:assembleDebug`、`:app:assembleRelease` 全部通过
- MuMu 模拟器实测：个人空间动态正常加载；动态页直播栏 3 列展示关注主播；
  我的页离线缓存栏与账号信息卡显示正确

## 产物

| 类型 | 路径 | 体积 | SHA-256 |
|---|---|---|---|
| debug | `app/build/outputs/apk/debug/app-debug.apk` | 34,029,432 B | f6ace69de527da38ed018eb65474ab95cc915ea3fbe12f5fc68f20b28d23ea37 |
| release | `app/build/outputs/apk/release/app-release.apk` | 22,892,176 B | 98fff13cad30bb86cbf22519374d3a5cdba0a595ebe703d6819e13e1082d133a |
