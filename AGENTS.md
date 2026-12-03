# AGENTS.md — Android 子工程协作约定

本目录是 wiliwili 的 Android 原生版本（Kotlin + AndroidX，非 C++ 主工程）。
主工程的说明见仓库根目录的 `AGENTS.md`。

---

## Git 工作流

| 动作 | 约定 |
|---|---|
| `git commit` | 完成后**直接 push** 到 gitee 与 GitHub 两个远端，不需要询问 |
| 发 Release | **必须先征求用户确认**，确认后才构建产物、打 tag、发布 |

推送命令（shell 无代理环境变量，需显式带代理）：

```bash
export https_proxy=http://127.0.0.1:7897 http_proxy=http://127.0.0.1:7897
git push gitee main
git -c http.proxy=http://127.0.0.1:7897 push https://github.com/1182980735/wiliwili_android.git main
```

推送后校验两端一致：

```bash
git ls-remote --heads https://gitee.com/anhuihl/wiliwili_android.git main
git ls-remote --heads https://github.com/1182980735/wiliwili_android.git main
```

发布 Release：

```bash
PY=/Users/mac/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/bin/python3
$PY tools/publish_release.py <version>   # 会打 tag、推远端、建 Release、上传 APK
```

> 该脚本上传的是 **release 签名包**（约 22.9MB），release 包缺失时才回退 debug 包并打印警告。

---

## 构建环境

```bash
export JAVA_HOME="/Users/mac/Library/Java/JavaVirtualMachines/jbr-17.0.14/Contents/Home"
export ANDROID_HOME=/Users/mac/Library/Android/sdk
./gradlew :app:assembleDebug --offline
```

- 必须用 Android Studio 自带的 JBR；`/usr/local/bin/python3` 是 x86 版本，直接调用会报 `Bad CPU type`
- 常用校验任务：`:app:testDebugUnitTest`、`:app:checkThemeTokens`
- `checkThemeTokens` 只扫描 `res/layout*/`，禁止 `@color/blbl_bg` 等固定色；`drawable/` 不受限制

---

## 模拟器联调

```bash
ADB=~/Library/Android/sdk/platform-tools/adb
$ADB connect 127.0.0.1:16384        # MuMu，Android 12 / 2560x1440
$ADB -s 127.0.0.1:16384 install -r -d app/build/outputs/apk/debug/app-debug.apk
```

- 设备可能同时连着真机，**务必用 `-s 127.0.0.1:16384`** 指定模拟器
- `adb input tap` 用旋转后的分辨率（2560×1440），预览图是 1708×961，换算系数约 1.4988
- `uiautomator dump` 在有动画的页面常报 `could not get idle state`，改用日志或代码内打点定位
- 模拟器不走代理，接口可能报 `Failed to connect to api.bilibili.com`，属网络环境问题而非代码缺陷

---

## 代码约定

- UI 颜色一律用主题属性（`?attr/blblPageBackdrop`、`?attr/blblOnPageBackdrop`、`?attr/blblAccent` 等），
  不要硬编码；`?attr/blblSurface` 不存在，用 `?attr/blblDialogSurface`
- 焦点导航依赖 `DpadGridController`，新增列表页需接入，否则遥控器/手柄无法操作
- 列表页刷新实现 `RefreshKeyHandler`，同时接 `SwipeRefreshLayout`
- 注释用中文，说明「为什么」而不是「做了什么」
