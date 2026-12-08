# wiliwili Android 0.53

## 版本

- versionName：**0.53**
- versionCode：**53**
- 基线：0.52（`87f05b4`）

---

## 一、全部动态页改为三栏结构

对齐官方客户端的布局：中间单列展示动态，右侧单列展示正在直播的关注主播。

```
[左：全部动态 / UP 列表] [中：全部·视频·其他·发布 + 单列动态] [右：关注直播]
```

- 中间动态由双列改为**单列瀑布流**
- 去掉「直播」Tab，直播内容移到右侧独立栏
- 右侧栏宽 260dp，与中间区域同高

### 右侧「关注直播」

只用紧凑行样式，不再展示直播间封面卡片：

```
关注直播 · 20            更多 ›
──────────────────────────
(头像)弥月Mizuki
     【歌回】⭐让我唱几句？
(头像)星汐Seki
     午后大爽·GTA6！！！！！
```

- 圆形头像 + 粉色「直播中」角标 + UP 名称（粗体）+ 直播间标题
- **只展示正在直播的主播**：接口返回的是关注的全部直播 UP（含未开播），
  提交前按 `isLive` 过滤；角标也只在开播时显示
- 标题行显示实时条数
- 「更多 ›」跳转到首页的直播栏，侧栏高亮同步切换到首页

---

## 二、动态卡片底部操作栏

```
改前：  ⤴ 转发        💬 评论 7       👍 点赞 23
改后：  ⤳   💬 7    👍 23
```

- 去掉「转发 / 评论 / 点赞」文字，只留图标与计数（计数为 0 时仅显示图标）
- 三组按钮由平分宽度改为紧凑排列并整体居中，图标与数字紧贴
- 转发图标换成弯箭头（新建 fill 型 vector，规避 stroke 型 vector 在
  AppCompat 下解析失败的问题）

---

## 三、二级 Tab 间距收紧

直播页与精选页的 TabLayout 只声明了 `scrollable`，没覆盖 Material 默认的
`tabMinWidth`（72dp），Tab 数量一多就被撑开溢出。

补 `tabMinWidth="0dp"` + `tabPadding 10dp` 后：直播页 13 个分类、精选页 15 个分区均能一屏展示。

---

## 四、鼠标右键绑定为返回

`BaseActivity` 同时拦截 `dispatchGenericMotionEvent` 与 `dispatchTouchEvent`，
命中 `BUTTON_SECONDARY` 即触发返回。兼容 `ACTION_BUTTON_PRESS` 与 `ACTION_DOWN` 两种上报形态。

> 注：部分模拟器把鼠标映射为触摸设备，右键可能不会产生 `MotionEvent`，
> 需在真机或标准输入栈下使用。

---

## 验证

- `:app:testDebugUnitTest`、`:app:checkThemeTokens`、`:app:assembleDebug`、`:app:assembleRelease` 全部通过
- MuMu 模拟器实测：三栏布局、右侧直播列表（20 条，全部已开播）、「更多」跳转与侧栏高亮、
  操作栏图标化、二级 Tab 紧凑排列

## 产物

| 类型 | 路径 | 体积 | SHA-256 |
|---|---|---|---|
| debug | `app/build/outputs/apk/debug/app-debug.apk` | 34,061,546 B | 145250f0951608436b0237bbe37712291525327daf93bec8f479ae2b4a8a2a44 |
| release | `app/build/outputs/apk/release/app-release.apk` | 22,909,542 B | b34aaa42889197b7ea5a49e54e0be2b6189c644d2028e25ee05791177d63ed0a |
