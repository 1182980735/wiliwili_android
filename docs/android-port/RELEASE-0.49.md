# wiliwili Android 0.49

## 版本

- versionName：**0.49**
- versionCode：**49**
- 基线：0.48（`4664aef`）

---

## 一、动态页图文卡片改为官方样式

「全部 / 其他」两栏原本是把图文动态塞进大封面卡片，信息层级与官方差别很大。本轮按官方客户端重做：

```
○ 昵称（粉）  时间                ⋯
正文（超长折叠，「展开全部」）
┌ 转发引用块（转发动态才显示） ┐
[图1] [图2] [图3]
🔗 转发 N    💬 评论 N    👍 点赞 N
```

- **数据层**：`DynamicArticleCard` 新增 `imageUrls` / `forwardCount` / `isForward` /
  `forwardAuthor` / `forwardText` / `forwardImages`；
  多图收集自 `dyn_draw.items`、`opus.pics`、`draw.items`、`article.covers`，
  转发数取 `module_stat.forward.count`，转发原内容从 `orig` 解析
- **渲染**：正文超过 120 字折叠为 6 行，展开状态按动态 id 记住；
  多图最多 3 张等宽横排；无正文时不再显示「动态」占位
- **列数**：全部 / 其他为双列；视频按宽度分列、直播固定 3 列保持不变
- **单图 16:9**：单图（视频投稿类动态）按封面比例铺满卡片宽度，不再被压成扁条

同时把列数逻辑抽成 `desiredSpanForTab()`，初始布局、Tab 切换、`onResume` 三处共用 ——
此前 `onResume` 会用宽度分列把单列设置覆盖掉。

---

## 二、消息会话内聊天记录改为官方样式

- 视频消息卡片由固定 300dp 改为铺满可用宽度
- 副信息改为两行：时间（今天 / 昨天 / M月d日 HH:mm）+ 互动数（评论数，缺省用播放数）
- 新增时间分隔：相邻消息间隔超过 5 分钟插入居中灰色时间，首条消息总是显示；
  分隔作为消息项内的头部视图，不改变列表数据结构

---

## 三、其它

- 新增 `android/AGENTS.md`：记录协作约定（commit 后直接 push、发 Release 需确认）、
  构建环境（JBR / 代理 / 离线构建）、模拟器联调要点与 UI 代码规范

---

## 验证

- `:app:testDebugUnitTest`、`:app:checkThemeTokens`、`:app:assembleDebug`、`:app:assembleRelease` 全部通过
- MuMu 模拟器实测：动态「全部」栏双列卡片、多图横排、展开全部、操作栏渲染正常

## 产物

| 类型 | 路径 | 体积 | SHA-256 |
|---|---|---|---|
| debug | `app/build/outputs/apk/debug/app-debug.apk` | 34,039,088 B | 7775b9ccca80c438d99686490a42661e0738170119b59168fa0f970f20ddfc9a |
| release | `app/build/outputs/apk/release/app-release.apk` | 22,896,773 B | 11f48ce60785c00f6a4e1bd37ce7194dc482c909e8d8bc89ae1e3b98bc06b5a8 |
