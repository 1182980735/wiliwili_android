# wiliwili Android 0.43

## 版本

- versionName: `0.43`
- versionCode: `43`
- package: `com.anhuihl.wiliwili.android`
- 应用名: `wiliwili_A`
- 启动图标: 粉色全幅自适应图标 + 白色 wiliWili 标志
- 构建类型：debug（固定 debug 签名，可覆盖安装 0.42）
- APK 大小：约 33.0 MB（34,649,080 字节）

## 0.43 版本

### A1 弹幕等级过滤

- `DanmakuShield` 新增 `minLevel`，判定顺序为「类型 → 颜色 → 等级 → AI 权重 → 屏蔽用户 → 关键词 → 正则」
- `minLevel = 0` 表示不过滤，`1..10` 表示只保留发送者等级不低于该值的弹幕
- `AppPrefs` 新增 `danmakuMinLevel`（0..10，默认 0）
- 播放器内「弹幕设置」新增「弹幕等级过滤」，选中后立即重建弹幕数据
- App 设置「弹幕设置」分组新增同名条目，与播放器内共用同一全局配置
- 直播播放器复用同一全局配置：直播消息不携带发送者等级，按最高等级处理，等级过滤不会误杀直播弹幕

### A2 本地自定义屏蔽词 / 正则 / 屏蔽用户

- `AppPrefs` 新增 `danmakuLocalKeywords`、`danmakuLocalRegexes`（JSON 字符串列表）与 `danmakuBlockedMidHashes`（字符串集合，统一小写）
- 新增 `DanmakuShieldLocalRules`：本地与服务端规则合并去重、非法正则跳过、mid → 弹幕 midHash 换算
- 播放器构造弹幕盾时把 `dmFilterUser()` 结果与本地规则合并，关键词/正则/屏蔽用户三个维度都去重
- 新增「弹幕屏蔽词管理」设置子页（独立 Activity）：增删关键词、增删正则（保存前校验，非法表达式 toast 且不入库）、查看与移除屏蔽用户
- 评论区长按头像新增「屏蔽此人弹幕」：由评论作者 mid 计算弹幕 midHash（CRC32 十六进制小写）写入本地屏蔽用户；mid 缺失时提示暂不支持
- 播放器内评论面板屏蔽成功后立即重建弹幕盾，当前弹幕马上生效
- 视频详情页内嵌播放器补齐同一套屏蔽规则（此前内嵌播放器不过滤任何屏蔽规则）：
  加载分片时按「类型 / 颜色 / 等级 / AI / 屏蔽用户 / 关键词 / 正则」过滤，评论面板屏蔽成功后重新拉取并过滤当前内嵌弹幕

## 验证

- `./gradlew :app:testDebugUnitTest --offline`：通过
- `./gradlew :app:checkThemeTokens --offline`：通过
- `./gradlew :app:assembleDebug --offline`：通过
- 新增单测：`DanmakuShieldTest.allow_should_block_by_minLevel`、`DanmakuShieldLocalRulesTest`（合并去重 / 非法正则跳过 / midHash 换算）
- APK: `app/build/outputs/apk/debug/app-debug.apk`，约 33.0 MB

## 遗留问题

- 直播弹幕没有等级信息，直播消息按最高等级处理，等级过滤对直播实际不生效（关键词 / 正则 / 屏蔽用户生效）
- App 设置页修改全局弹幕规则后，已打开的全屏播放器要重新进入才生效（会话级配置在进入播放器时快照）；
  详情页内嵌播放器在下次加载弹幕时即生效
- 屏蔽用户列表按 midHash 展示，暂不支持从历史列表反查用户名
- `LivePlayerActivity.reloadLiveDanmakuShield()` 目前无调用点，直播侧靠 `onResume` 置空缓存生效
- 构建在 `--offline` 下完成，未触发联网拉依赖

APK SHA-256:

```text
4813d8dfadfeae540885a2fb28c1367742e0f2e2d9ff61b77480a20d01e1374e
```
