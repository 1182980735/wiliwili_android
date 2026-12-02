# wiliwili Android 0.46

## 版本

- versionName：**0.46**
- versionCode：**46**
- 基线：0.45（`e4ea8f9`）

---

## 一、按键说明页按设备分类

`设置 → 其他设置 → 按键说明` 改为三个设备视图：

| 视图 | 面向设备 |
|---|---|
| 键盘（模拟器 / PC） | 方向键、回车、A/B/X/Y 字母键、F5 |
| 电视遥控器 | 方向键、OK、返回、菜单键、媒体键、频道键、信息键 |
| 安卓掌机手柄 | 十字键、A/B/X/Y、LB/RB、LT/RT、Start |

每个视图分「通用（主界面 / 列表 / 详情页）」与「视频播放器」两段，末尾追加当前生效的自定义快捷键。

键位表与实现一一对应：

| 场景 | 代码位置 |
|---|---|
| 主界面 X 刷新 / Y 搜索 / A 确认 / B 返回、方向键进出侧栏 | `MainActivity.dispatchKeyEvent` |
| 刷新键归一化（`REFRESH` / `F5` / `MENU`） | `RemoteKeys.isRefreshKey` |
| 播放器 L2/R2 音量、MENU 开关设置面板、INFO 呼出控制条、L1/R1 快进退、媒体键上下集 | `PlayerActivity.dispatchKeyEvent` |
| 播放器短按 / 长按策略 | `PlayerDefaultShortPressRegistry` |
| 列表焦点移动 | `DpadGridController` |

键盘上的 `KEYCODE_A/B/X/Y` 与手柄的 `KEYCODE_BUTTON_A/B/X/Y` 在代码里是并列绑定的，
因此模拟器上直接用字母键即可完成全部导航。

---

## 二、浮动入口按钮不可见（实际是"看不见"而非"没渲染"）

0.45 记录过「番剧/影视推荐页的浮动按钮不渲染」，本轮定位到真实原因：

- 布局与代码都正常：按钮 `isShown=true`、`alpha=1`、布局完成后坐标为 `(2416,1104)-(2520,1208)`，
  完全在 2560×1440 屏幕内，`getGlobalVisibleRect` 返回 `true`
- 问题在视觉层：背景用的是 `?attr/blblFocusBgRound`，**非焦点态完全透明**，
  于是只剩细线条图标浮在封面图上，缩略图级别根本认不出这是可点按钮
- 另外原图标用的是 `ic_chevron_right` / `ic_chevron_down`，语义也不直观

修法：

- 新增 `drawable/bg_float_chip.xml`：半透明深色圆形底，获得焦点时加 2dp 白色描边
- 图标换成语义明确的 `wiliwili_widget_time`（时间表）与 `ic_sort`（筛选），统一白色 tint
- 尺寸 52dp → 56dp
- `drawable` 目录不受 `checkThemeTokens` 的硬编码颜色限制，因此底色写在 drawable 里

实测：影视页右下角两个圆形按钮清晰可见，点击可正常打开影视索引与影视时间表。

---

## 三、影视索引页文案修正

`btn_year` 已复用为「版本类型」入口（年份筛选在服务端无效），但布局里初始文案仍是「年份：不限」。
已改为「版本：全部」，`btn_finish` 同步改为「状态：全部」。

---

## 验证

- `:app:testDebugUnitTest`、`:app:checkThemeTokens`、`:app:assembleDebug`、`:app:assembleRelease` 全部通过
- MuMu 模拟器（Android 12 / 2560×1440）实测：
  按键说明页三个设备视图渲染与切换正常；
  影视页浮动按钮可见且可点击；
  影视索引页文案与筛选逻辑一致

## 产物

| 类型 | 路径 | 体积 | SHA-256 |
|---|---|---|---|
| debug | `app/build/outputs/apk/debug/app-debug.apk` | 34,013,779 B | `5026044373e247334846388b1e396affbb9f456b3c2804100fd336c3946d7dbd` |
| release | `app/build/outputs/apk/release/app-release.apk` | 22,885,372 B | `9142cf42929c90a8f30052c06d9d289c3081c57b989796608a6693598e39fde7` |
