# wiliwili Android 0.51

## 版本

- versionName：**0.51**
- versionCode：**51**
- 基线：0.50（`520fa61`）

---

## 一、新增「纯黑」主题

配色对齐桌面端黑色皮肤，提供接近 OLED 黑的一档：

| 用途 | 色值 |
|---|---|
| 背景 | `#0F0F10` |
| 卡片 / 表面 | `#1C1C1E` |
| 主文字 | `#F2F2F2` |
| 次文字 | `#8F9298` |
| 强调色 | `#FB7299`（bilibili 粉） |

设置 → 通用设置 → 主题，现在共三档：**wiliwili / 经典 / 纯黑**。

> 「小电视粉」主题已移除。经典主题以 PinkLight 为父样式，样式本身保留。
> 旧配置若存的是 tv_pink，会自动回落为 wiliwili。

---

## 二、纯黑主题下的描边处理

深色底上的浅色描边会显得脏，本轮在纯黑主题里逐层去掉：

- **主题属性层**：`blblFocusStrokeFocusOnlyColor`、`blblAccentWeak` 置为透明
- **焦点框**：`blbl_focus_bg_round_black` / `blbl_focus_list_selector_round_black`，
  用半透明填充（`#26FFFFFF`）代替原来的 3dp + 2dp 双层描边
- **评论卡片**：新增 `blblCommentCardStroke`，纯黑主题下为 transparent
- **分集 / 推荐 / 投稿条目**：`item_player_info_recommend` 改用同一属性

其他主题不受影响。

---

## 三、经典主题的侧栏与底栏

侧栏背景原本硬编码 `@color/blbl_surface_variant_wiliwili_light`（`#F1F2F3` 浅灰），
底栏是 `@drawable/bg_wiliwili_footer_light`，在经典主题下仍是白色，与深紫主色调不协调。

两处均改为 `?attr/colorBackground`，跟随主题。

消息面板的背景 `?attr/colorSurface` 在经典主题下是 `#22FFFFFF`（13% 白），
面板会透出后面的动态；改用 `?attr/blblDialogSurface`（`#5A2D49`，不透明）。

---

## 四、消息会话内视频卡片高度

封面 `112×63` → `168×95`（1.5 倍），占位图标 `28dp` → `42dp`，时长字号 `9sp` → `11sp`，
卡片整体高度随之提高。

---

## 验证

- `:app:testDebugUnitTest`、`:app:checkThemeTokens`、`:app:assembleDebug`、`:app:assembleRelease` 全部通过
- MuMu 模拟器实测：纯黑主题切换与持久化、经典主题侧栏/底栏/消息面板、聊天卡片高度、三档主题列表

## 产物

| 类型 | 路径 | 体积 | SHA-256 |
|---|---|---|---|
| debug | `app/build/outputs/apk/debug/app-debug.apk` | 34,051,893 B | d80b0b8faa3ee27fd33b290445f8c3e6fec5c9f6176ab2d91083002863383e26 |
| release | `app/build/outputs/apk/release/app-release.apk` | 22,904,050 B | 0a9e3ae5fec96420584d4d69c71b71a441a61f794d92e19a6884b438ed2c82de |
