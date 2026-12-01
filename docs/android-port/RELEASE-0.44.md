# wiliwili Android 0.44

## 版本

- versionName: `0.44`
- versionCode: `44`
- package: `com.anhuihl.wiliwili.android`
- 构建类型：debug（固定 debug 签名）+ release（本地 release keystore，见下文）
- 上一版：0.43

## 一、构建与发布链路

### release 签名

- 新增 `scripts/gen_release_keystore.sh`：生成 `keystore/release.keystore` 与 `keystore/release.env`（权限 600）
- 签名配置读取顺序：Gradle `-P` 参数 → 环境变量 → `keystore/release.env`
- `keystore/` 已加入 `.gitignore`，私钥与密码不入库
- **keystore 缺失时 release 构建自动回退 debug 签名并打印警告**，保证新机器与 CI 上 `assembleRelease` 不会直接失败
- 已验证：`app-release.apk` 使用 V2 签名，证书 `CN=wiliwili`

### GitHub Actions

新增 `.github/workflows/android.yml`：JDK 17 + Android SDK，依次执行
`checkThemeTokens` → `testDebugUnitTest` → `assembleDebug`，上传单测报告与 debug APK。

### gRPC 存根改为随源码提交

`protoc-gen-grpc-java:1.72.0` 的 `osx-aarch_64` 产物在 Maven Central 上实际是 **x86_64 二进制**，
在未安装 Rosetta 的 Apple Silicon 上无法执行，会让 release 构建失败。
处理方式：把 3 个生成存根（`PlayerGrpc` / `DMGrpc` / `PlayURLGrpc`）放入 `app/src/main/java/bilibili/`，
并从 `build.gradle.kts` 的 protobuf 配置中移除 grpc 插件。
**proto 的 service 定义变更时，需要在可执行该插件的环境重新生成并覆盖这三个文件。**

## 二、新增功能

### A4 图片浏览页

- 新增 `ImageGalleryActivity`：黑底全屏、左右切换、双指缩放、缩放下不误切图
- 复用评论区 `VideoCommentImageView` 的缩放/导航实现
- 动态详情页所有图片改为可点击，同一条动态内图片共用一组数据源，点击任意一张可左右浏览
- 入口：动态详情 → 点击配图

### A7 按键说明页

- 新增 `ShortcutGuideActivity`：设置 → 其他设置 → 按键说明
- 上半部分为播放器固定按键（退出、快进快退、LB/RB、LT/RT 音量、菜单键、音量键等）
- 下半部分读取当前生效的自定义快捷键，展示「按键 + 短按/长按 → 动作」，
  动作名复用 `PlayerCustomShortcutCatalog.actionLabel`，与播放器实际执行逻辑同源

### A6 番剧/影视评分

- 番剧详情页的头部信息行（meta）可点击，弹出 1..10 分选择框
- 新增 `BiliApi.seasonScoreSubmit(seasonId, score)`，走 web 写接口约定（表单 + csrf）
- 未登录、缺 seasonId、接口失败都有明确提示；提交成功后刷新详情

### A5 PGC 索引页

- 新增 `PgcFilterActivity`：排序（默认/最近更新/评分最高/开播时间）、年份（2015-2026/不限）、
  完结状态（不限/完结/连载），网格分页加载，点击进入番剧详情
- 新增 `BiliApi.pgcSeasonIndex(seasonType, order, year, isFinish, page)`，宽松解析以兼容字段差异
- 入口：首页番剧/影视推荐页右上角筛选按钮（复用 `fragment_video_grid` 布局，其他页面保持隐藏）

## 三、验证

- `./gradlew :app:testDebugUnitTest`：通过
- `./gradlew :app:checkThemeTokens`：通过
- `./gradlew :app:assembleDebug`：通过
- `./gradlew :app:assembleRelease`：通过（R8 + 资源压缩）
- 新增布局全部使用主题属性（`?attr/blblPageBackdrop` / `?attr/blblDialogSurface` / `?attr/blblFocusBgRound`）

产物：

| 类型 | 路径 | 体积 | SHA-256 |
|---|---|---|---|
| debug | `app/build/outputs/apk/debug/app-debug.apk` | 33,947,616 B | `98e7cc9ea6f08b54c387af15241b758b306c79db89d151ae77ea47023e473172` |
| release | `app/build/outputs/apk/release/app-release.apk` | 22,853,883 B | `357a1f5c3d01dc248cc7eba48265cf09d123331408129f900cc5422de770d3a8` |

## 四、遗留与风险

- **`pgc/season/index/result` 与 `pgc/web/season/score` 两个端点无法离线复核**
  （bilibili-API-collect 上游仓库已清空），参数与字段按 web 端惯例实现并做了宽松解析与错误兜底。
  若线上返回结构不同，只需调整 `BiliApi` 中对应方法，UI 层无需改动。
- 评分目前只做提交，未回显「我的历史评分」（缺可靠的查询端点）。
- PGC 索引页的年份选项写死在 2015-2026，跨年后需要更新。
- 图片浏览页暂时只接了动态详情；专栏、评论图片仍走原有查看器。
